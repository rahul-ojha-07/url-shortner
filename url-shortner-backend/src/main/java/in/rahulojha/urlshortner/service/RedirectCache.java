package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class RedirectCache {
    private static final Duration TTL = Duration.ofHours(24);
    private final UrlRepository urls;
    private final StringRedisTemplate redis;
    private final Clock clock;

    // Legacy entries do not distinguish immutable guest links from editable links.
    private static String key(String shortKey) {
        return "redirect:v2:" + shortKey;
    }

    Optional<String> read(String shortKey) {
        String value;
        try {
            value = redis.opsForValue().get(key(shortKey));
        } catch (DataAccessException failure) {
            log.warn("Redis read failed, using database ({})", failure.getClass().getSimpleName());
            return Optional.empty();
        }
        if (value == null) {
            return Optional.empty();
        }
        // Redis can recover an older snapshot even after a successful DEL.
        if (value.startsWith("owner:")) {
            int end = value.indexOf('\n');
            if (end < 0) {
                return Optional.empty();
            }
            String revision = value.substring("owner:".length(), end);
            if (urls.activeRedirectRevision(shortKey).map(Object::toString).filter(revision::equals).isEmpty()) {
                return Optional.empty();
            }
            value = value.substring(end + 1);
        }
        int separator = value.indexOf('\n');
        if (separator >= 0) {
            checkExpiration(Instant.parse(value.substring(0, separator)));
        }
        return Optional.of(value.substring(separator + 1));
    }

    // Hold the shared row lock through publication. A writer must acquire the exclusive
    // lock before evicting, so a concurrent miss cannot republish the previous destination.
    @Transactional
    public Optional<Destination> load(String shortKey) {
        return urls.findForRedirectByShortKey(shortKey)
                .filter(link -> link.isActive() && !link.isDeleted())
                .map(link -> {
                    checkExpiration(link.getExpiresAt());
                    publish(link);
                    return new Destination(link.getShortKey(), link.getDestinationUrl());
                });
    }

    record Destination(String key, String url) {}

    private void checkExpiration(Instant expiration) {
        if (expiration != null && !clock.instant().isBefore(expiration)) {
            throw new ResponseStatusException(HttpStatus.GONE);
        }
    }

    // Only immutable guest links can safely be published without re-locking after creation.
    void cacheGuestAfterCommit(UrlMapping link) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publish(link);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publish(link);
            }
        });
    }

    private void publish(UrlMapping link) {
        String value = link.getDestinationUrl();
        Duration ttl = TTL;
        if (link.getExpiresAt() != null) {
            Duration remaining = Duration.between(clock.instant(), link.getExpiresAt());
            if (remaining.compareTo(Duration.ofMillis(1)) < 0) {
                return;
            }
            if (remaining.compareTo(TTL) < 0) {
                ttl = remaining;
            }
            // Check the absolute deadline on hits too, independent of Redis clock drift.
            value = link.getExpiresAt() + "\n" + value;
        }
        if (link.getUser() != null) {
            value = "owner:" + link.getRedirectRevision() + "\n" + value;
        }
        try {
            redis.opsForValue().set(key(link.getShortKey()), value, ttl);
        } catch (DataAccessException failure) {
            log.warn("Redis cache population failed ({})", failure.getClass().getSimpleName());
        }
    }

    void evict(String shortKey) {
        try {
            if (redis.delete(key(shortKey)) == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
            }
        } catch (DataAccessException failure) {
            log.warn("Redis eviction failed, rolling back link update ({})", failure.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, null, failure);
        }
    }
}
