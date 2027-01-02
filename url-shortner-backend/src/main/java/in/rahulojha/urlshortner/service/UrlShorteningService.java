package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.dto.LinkChange;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.exception.AliasConflictException;
import in.rahulojha.urlshortner.exception.InvalidFieldsException;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class UrlShorteningService {

    private final UrlRepository urlRepository;
    private final RedirectCache cache;
    private final Clock clock;
    private final ClickDispatcher clicks;

    private static final String BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int SHORT_KEY_LENGTH = 7;
    private static final int MAX_KEY_ATTEMPTS = 5;

    /**
     * Persists a validated request. The unique index decides concurrent claims.
     * Generated keys can be retried, but a custom alias must match the caller's choice.
     *
     * @param request destination and optional alias validated by the controller
     * @param user owner of the new mapping, or {@code null} for a guest
     * @return stored key, including the original case of a generated key
     * @throws AliasConflictException if the requested alias is already taken
     */
    public String shortenUrl(ShortenRequest request, User user) {
        if (request.getExpiresAt() != null && !request.getExpiresAt().isAfter(clock.instant())) {
            throw InvalidFieldsException.forField("expiresAt", "Choose a future expiration time.");
        }
        String alias = request.getCustomAlias();
        boolean custom = alias != null && !alias.isEmpty();
        for (int attempt = 0; attempt < MAX_KEY_ATTEMPTS; attempt++) {
            String key = custom ? alias.toLowerCase(Locale.ROOT) : generateShortKey();
            if (!custom && ShortenRequest.isReserved(key)) {
                continue;
            }
            UrlMapping mapping = UrlMapping.builder()
                    .shortKey(key).destinationUrl(request.getUrl()).user(user)
                    .expiresAt(request.getExpiresAt()).build();
            try {
                // Each repository save owns its transaction so a failed insert can roll back before retry.
                urlRepository.save(mapping);
            } catch (DataIntegrityViolationException failure) {
                if (!isDuplicateKey(failure) || !urlRepository.existsByShortKey(key)) {
                    throw failure;
                }
                if (custom) {
                    throw new AliasConflictException();
                }
                continue;
            }
            if (user == null) {
                cache.cacheGuestAfterCommit(mapping);
            }
            return key;
        }
        throw new IllegalStateException("Could not allocate a unique short key");
    }

    private static boolean isDuplicateKey(DataIntegrityViolationException failure) {
        // MySQL shares SQLState 23000 with other integrity errors. H2 uses 23505 for duplicates.
        return failure.getMostSpecificCause() instanceof SQLException sql
                && (sql.getErrorCode() == 1062 || "23505".equals(sql.getSQLState()));
    }

    /**
     * Resolves a public redirect and queues a click on every hit, including cache hits.
     * Use a repository lookup for reads that should leave analytics unchanged.
     */
    public Optional<String> getOriginalUrl(String shortKey, DeviceType device) {
        return cache.read(shortKey).map(url -> new RedirectCache.Destination(shortKey, url))
                .or(() -> cache.load(shortKey))
                .map(destination -> {
                    clicks.submit(destination.key(), device);
                    return destination.url();
                });
    }

    @Transactional
    public void update(String shortKey, User owner, LinkChange change) {
        UrlMapping link = urlRepository.findByShortKeyAndUserId(shortKey, owner.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (link.isDeleted() && !(change instanceof LinkChange.Deletion)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        switch (change) {
            case LinkChange.Deletion(boolean deleted) -> link.setDeleted(deleted);
            case LinkChange.Activity(boolean active) -> link.setActive(active);
            case LinkChange.Destination(String url) -> link.setDestinationUrl(url);
        }
        link.setRedirectRevision(link.getRedirectRevision() + 1);
        // Evict under the write lock. A failed eviction aborts the transaction.
        cache.evict(link.getShortKey());
    }

    private String generateShortKey() {
        StringBuilder key = new StringBuilder(SHORT_KEY_LENGTH);
        for (int i = 0; i < SHORT_KEY_LENGTH; i++) {
            key.append(BASE62.charAt(ThreadLocalRandom.current().nextInt(BASE62.length())));
        }
        return key.toString();
    }
}
