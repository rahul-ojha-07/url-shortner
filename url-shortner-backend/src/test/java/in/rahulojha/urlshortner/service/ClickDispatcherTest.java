package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.controller.UrlController;
import in.rahulojha.urlshortner.repository.UrlRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClickDispatcherTest {
    private final ClickRecorder recorder = mock(ClickRecorder.class);
    private final UrlRepository urls = mock(UrlRepository.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @Test
    void blockedWorkerAndFullQueueNeverDelayOrFailCachedRedirects() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var requestThread = Thread.currentThread();
        doAnswer(call -> {
            assertNotSame(requestThread, Thread.currentThread());
            started.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            throw new IllegalStateException("database unavailable");
        }).when(recorder).record("first");
        var dispatcher = new ClickDispatcher(recorder, 1, 1);
        try {
            @SuppressWarnings("unchecked")
            ValueOperations<String, String> values = mock(ValueOperations.class);
            when(redis.opsForValue()).thenReturn(values);
            when(values.get(anyString())).thenReturn("https://example.org/path");
            var clock = java.time.Clock.systemUTC();
            var cache = new RedirectCache(urls, redis, clock);
            var controller = new UrlController(new UrlShorteningService(urls, cache, clock, dispatcher));
            assertRedirect(controller, "first");
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertRedirect(controller, "queued");
            assertRedirect(controller, "rejected");
            verifyNoInteractions(urls);
        } finally {
            release.countDown();
            dispatcher.close();
        }
        verify(recorder).record("first");
        verify(recorder).record("queued");
        verifyNoMoreInteractions(recorder);
    }

    private void assertRedirect(UrlController controller, String key) {
        var response = controller.redirect(key);
        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        assertEquals(URI.create("https://example.org/path"), response.getHeaders().getLocation());
    }
}
