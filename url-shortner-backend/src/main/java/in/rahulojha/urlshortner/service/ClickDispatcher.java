package in.rahulojha.urlshortner.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.CustomizableThreadFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Hands redirect events to a bounded, process-local queue. Overload or a failed
 * write can lose a click. Neither condition should prevent a redirect.
 */
@Slf4j
@Component
public class ClickDispatcher {
    private final ClickRecorder recorder;
    private final ThreadPoolExecutor executor;

    public ClickDispatcher(ClickRecorder recorder,
                           @Value("${app.clicks.workers:2}") int workers,
                           @Value("${app.clicks.queue-capacity:1000}") int capacity) {
        this.recorder = recorder;
        this.executor = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(capacity), new CustomizableThreadFactory("click-worker-"));
    }

    public void submit(String shortKey) {
        try {
            executor.execute(() -> {
                try {
                    recorder.record(shortKey);
                } catch (RuntimeException failure) {
                    log.error("Dropped click after recording failed", failure);
                }
            });
        } catch (RejectedExecutionException rejected) {
            log.warn("Dropped click because the tracking queue is full or shutting down");
        }
    }

    @PreDestroy
    void close() {
        executor.shutdown();
        try {
            if (executor.awaitTermination(5, TimeUnit.SECONDS)) {
                return;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        log.warn("Stopped tracking with {} queued clicks discarded", executor.shutdownNow().size());
    }
}
