package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import static java.util.Objects.requireNonNull;

@Service
@Slf4j
@RequiredArgsConstructor
public class UrlShorteningService {

    private final UrlRepository urlRepository;
    private final StringRedisTemplate redisTemplate;
    private final ClickDispatcher clicks;

    private static final String BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int SHORT_KEY_LENGTH = 7;
    private static final Duration CACHE_TTL = Duration.ofHours(24);

    @Transactional
    public String shortenUrl(ShortenRequest request, User user) {
        String shortKey;

        if (request.getCustomAlias() != null && !request.getCustomAlias().isEmpty()) {
            shortKey = request.getCustomAlias().toLowerCase(Locale.ROOT);
            if (urlRepository.existsByShortKey(shortKey)) {
                throw new IllegalArgumentException("Custom alias is already taken");
            }
        } else {
            shortKey = generateShortKey();
        }

        // Save to DB
        UrlMapping mapping = UrlMapping.builder()
                .shortKey(shortKey)
                .destinationUrl(request.getUrl())
                .user(user)
                .build();
        urlRepository.save(requireNonNull(mapping));

        cacheAfterCommit(shortKey, mapping.getDestinationUrl());

        return shortKey;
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
        String key;
        do {
            StringBuilder sb = new StringBuilder(SHORT_KEY_LENGTH);
            for (int i = 0; i < SHORT_KEY_LENGTH; i++) {
                sb.append(BASE62.charAt(ThreadLocalRandom.current().nextInt(BASE62.length())));
            }
            key = sb.toString();
        } while (ShortenRequest.isReserved(key) || urlRepository.existsByShortKey(key));
        return key;
    }
}
