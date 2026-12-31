package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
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
        String cachedUrl = redisTemplate.opsForValue().get(requireNonNull(shortKey));
        Optional<String> destination = Optional.ofNullable(cachedUrl);
        if (destination.isEmpty()) {
            destination = urlRepository.findByShortKey(shortKey).map(UrlMapping::getDestinationUrl);
            destination.ifPresent(url -> cacheUrl(shortKey, url));
        }
        destination.ifPresent(url -> clicks.submit(shortKey));
        return destination;
    }

    public List<UrlMapping> getUserUrls(User user) {
        return urlRepository.findByUser(user);
    }

    private void cacheUrl(String key, String value) {
        redisTemplate.opsForValue().set(requireNonNull(key), requireNonNull(value), requireNonNull(CACHE_TTL));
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
