package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.repository.UrlRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.TestTransaction;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false)
@Import({UrlShorteningService.class, RedirectCache.class})
class RedisFallbackTest {
    private static final String URL = "https://example.org";
    @Autowired UrlShorteningService service;
    @Autowired UrlRepository urls;
    @MockitoBean StringRedisTemplate redis;
    @MockitoBean java.time.Clock clock;
    @MockitoBean ClickDispatcher clicks;
    @MockitoBean ValueOperations<String, String> values;

    @Test
    void outageAllowsCreationAndRedirectThenCacheWarmsOnRecovery() {
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("offline"));
        String key = service.shortenUrl(ShortenRequest.builder().url(URL).build(), null);
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            assertTimeout(Duration.ofSeconds(2), () -> assertEquals(Optional.of(URL), service.getOriginalUrl(key, DeviceType.UNKNOWN)));
            assertTrue(service.getOriginalUrl("missing", DeviceType.UNKNOWN).isEmpty());
            verify(clicks).submit(key, DeviceType.UNKNOWN);
            verifyNoMoreInteractions(clicks);

            doReturn(values).when(redis).opsForValue();
            assertEquals(Optional.of(URL), service.getOriginalUrl(key, DeviceType.UNKNOWN));
            verify(values).set(eq("redirect:v2:" + key), eq(URL), any(Duration.class));
        } finally {
            urls.delete(urls.findByShortKey(key).orElseThrow());
        }
    }

    @Test
    void rollbackNeverPublishesAnUncommittedLink() {
        when(redis.opsForValue()).thenReturn(values);
        String key = service.shortenUrl(ShortenRequest.builder().url(URL).build(), null);
        verifyNoInteractions(values);
        TestTransaction.end();
        assertFalse(urls.existsByShortKey(key));
        verifyNoInteractions(values);
    }
}
