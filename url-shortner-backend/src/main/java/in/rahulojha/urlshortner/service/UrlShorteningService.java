package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.exception.AliasConflictException;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

@Service
@Slf4j
@RequiredArgsConstructor
public class UrlShorteningService {

    private final UrlRepository urlRepository;
    private final StringRedisTemplate redisTemplate;
    private final ClickDispatcher clicks;

    private static final String BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int SHORT_KEY_LENGTH = 7;
    private static final int MAX_KEY_ATTEMPTS = 5;
    private static final Duration CACHE_TTL = Duration.ofHours(24);

    public String shortenUrl(ShortenRequest request, User user) {
        String alias = request.getCustomAlias();
        boolean custom = alias != null && !alias.isEmpty();
        for (int attempt = 0; attempt < MAX_KEY_ATTEMPTS; attempt++) {
            String key = custom ? alias.toLowerCase(Locale.ROOT) : generateShortKey();
            if (!custom && ShortenRequest.isReserved(key)) {
                continue;
            }
            UrlMapping mapping = UrlMapping.builder()
                    .shortKey(key).destinationUrl(request.getUrl()).user(user).build();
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
            cacheAfterCommit(key, mapping.getDestinationUrl());
            return key;
        }
        throw new IllegalStateException("Could not allocate a unique short key");
    }

    private static boolean isDuplicateKey(DataIntegrityViolationException failure) {
        // MySQL shares SQLState 23000 with other integrity errors. H2 uses 23505 for duplicates.
        return failure.getMostSpecificCause() instanceof SQLException sql
                && (sql.getErrorCode() == 1062 || "23505".equals(sql.getSQLState()));
    }

    public Optional<String> getOriginalUrl(String shortKey) {
        Optional<String> destination = readCache(shortKey);
        if (destination.isEmpty()) {
            destination = urlRepository.findByShortKey(shortKey).map(UrlMapping::getDestinationUrl);
            destination.ifPresent(url -> cacheAfterCommit(shortKey, url));
        }
        destination.ifPresent(url -> clicks.submit(shortKey));
        return destination;
    }

    public List<UrlMapping> getUserUrls(User user) {
        return urlRepository.findByUser(user);
    }

    private Optional<String> readCache(String key) {
        try {
            return Optional.ofNullable(redisTemplate.opsForValue().get(key));
        } catch (DataAccessException failure) {
            log.warn("Redis read failed, using database ({})", failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private void cacheAfterCommit(String key, String value) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            cacheUrl(key, value);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cacheUrl(key, value);
            }
        });
    }

    private void cacheUrl(String key, String value) {
        try {
            redisTemplate.opsForValue().set(key, value, CACHE_TTL);
        } catch (DataAccessException failure) {
            log.warn("Redis cache population failed ({})", failure.getClass().getSimpleName());
        }
    }

    private String generateShortKey() {
        StringBuilder key = new StringBuilder(SHORT_KEY_LENGTH);
        for (int i = 0; i < SHORT_KEY_LENGTH; i++) {
            key.append(BASE62.charAt(ThreadLocalRandom.current().nextInt(BASE62.length())));
        }
        return key.toString();
    }
}
