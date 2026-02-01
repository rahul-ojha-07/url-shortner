package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import static java.util.Objects.requireNonNull;

@Service
@RequiredArgsConstructor
@Slf4j
public class UrlShorteningService {

    private final UrlRepository urlRepository;
    private final StringRedisTemplate redisTemplate;

    private static final String BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int SHORT_KEY_LENGTH = 7;
    private static final Duration CACHE_TTL = Duration.ofHours(24);

    @Transactional
    public String shortenUrl(ShortenRequest request, User user) {
        String shortKey;

        if (request.getCustomAlias() != null && !request.getCustomAlias().trim().isEmpty()) {
            shortKey = request.getCustomAlias().trim();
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

        // Cache in Redis
        cacheUrl(shortKey, request.getUrl());

        return shortKey;
    }

    public Optional<String> getOriginalUrl(String shortKey) {
        // 1. Check Redis Cache
        String cachedUrl = redisTemplate.opsForValue().get(requireNonNull(shortKey));
        if (cachedUrl != null) {
            log.info("Cache Hit for key: {}", shortKey);
            recordClick(shortKey); // Async tracking
            return Optional.of(cachedUrl);
        }

        // 2. Fallback to DB
        log.info("Cache Miss for key: {}", shortKey);
        Optional<UrlMapping> mapping = urlRepository.findByShortKey(shortKey);

        // 3. Populate Cache if found
        mapping.ifPresent(m -> {
            cacheUrl(shortKey, m.getDestinationUrl());
            recordClick(shortKey);
        });

        return mapping.map(UrlMapping::getDestinationUrl);
    }

    public List<UrlMapping> getUserUrls(User user) {
        return urlRepository.findByUser(user);
    }

    private void cacheUrl(String key, String value) {
        redisTemplate.opsForValue().set(requireNonNull(key), requireNonNull(value), requireNonNull(CACHE_TTL));
    }

    private void recordClick(String shortKey) {
        try {
            urlRepository.findByShortKey(shortKey).ifPresent(mapping -> {
                mapping.setClickCount(mapping.getClickCount() + 1);

                in.rahulojha.urlshortner.entity.ClickEvent event = in.rahulojha.urlshortner.entity.ClickEvent.builder()
                        .urlMapping(mapping)
                        .build();

                if (mapping.getClickEvents() == null) {
                    mapping.setClickEvents(new java.util.ArrayList<>());
                }
                mapping.getClickEvents().add(event);

                urlRepository.save(mapping);
            });
        } catch (Exception e) {
            log.error("Failed to record click for key: {}", shortKey, e);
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
        } while (urlRepository.existsByShortKey(key)); // Ensure uniqueness
        return key;
    }
}
