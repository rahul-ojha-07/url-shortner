package in.rahulojha.urlshortner.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClickDispatcherTest {
    private final ClickRecorder recorder = mock(ClickRecorder.class);
    private final ClickStream stream = mock(ClickStream.class);
    private final ClickDispatcher dispatcher = new ClickDispatcher(stream, recorder, 1, 100);

    @Test
    void timedOutAppendFallsBackWithSameIdAndBothStoresFailClosed() {
        var sent = new AtomicReference<PendingClick>();
        doAnswer(call -> {
            sent.set(call.getArgument(0));
            throw new RedisConnectionFailureException("offline");
        }).when(stream).append(any());
        dispatcher.submit("first", DeviceType.UNKNOWN);
        verify(recorder).record(List.of(sent.get()));
        doThrow(new IllegalStateException("offline")).when(recorder).record(anyList());
        var failure = assertThrows(ResponseStatusException.class, () -> dispatcher.submit("second", DeviceType.UNKNOWN));
        assertEquals(503, failure.getStatusCode().value());
    }

    @Test
    void stalledWorkerDoesNotBlockSubmissionOrAcknowledgeBeforeCommit() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var batch = List.of(new ClickStream.Delivery("1-0", PendingClick.create("first", DeviceType.UNKNOWN)));
        when(stream.read(100)).thenReturn(batch).thenReturn(List.of());
        doAnswer(call -> {
            started.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return null;
        }).when(recorder).record(anyList());
        dispatcher.start();
        try {
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertTimeoutPreemptively(Duration.ofSeconds(1), () -> dispatcher.submit("second", DeviceType.UNKNOWN));
            verify(stream).append(any());
            verify(stream, never()).acknowledge(anyList());
            release.countDown();
            verify(stream, timeout(2000)).acknowledge(batch);
        } finally {
            release.countDown();
            dispatcher.close();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "CLICK_TEST_REDIS_PORT", matches = "[0-9]+")
    void abandonedBatchIsReclaimedAndRemovedOnlyAfterSuccessfulRetry() {
        var factory = new LettuceConnectionFactory("localhost", Integer.parseInt(System.getenv("CLICK_TEST_REDIS_PORT")));
        factory.afterPropertiesSet();
        try {
            var redis = new StringRedisTemplate(factory);
            assertFalse(redis.hasKey(ClickStream.KEY), "Use a fresh disposable Redis instance");
            var queue = new ClickStream(redis);
            var worker = new ClickDispatcher(queue, recorder, 1, 20);
            worker.submit("first", DeviceType.UNKNOWN);
            worker.submit("second", DeviceType.UNKNOWN);
            doThrow(new IllegalStateException("temporary")).doNothing().when(recorder).record(anyList());
            worker.consume();
            assertEquals(2L, queue.backlog());
            var successor = new ClickDispatcher(queue, recorder, 1, 20);
            await().atMost(Duration.ofSeconds(8)).until(() -> {
                successor.consume();
                return queue.backlog() == 0;
            });
            verify(recorder,times(2)).record(anyList());
            redis.delete(ClickStream.KEY);
        } finally {
            factory.destroy();
        }
    }
}
