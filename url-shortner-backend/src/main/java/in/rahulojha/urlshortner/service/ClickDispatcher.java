package in.rahulojha.urlshortner.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.CustomizableThreadFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

@Component
@Slf4j
public class ClickDispatcher {
    private final ClickStream stream;
    private final ClickRecorder recorder;
    private final int workers;
    private final int batchSize;
    private final AtomicLong fallbacks = new AtomicLong();
    private ScheduledExecutorService executor;

    ClickDispatcher(ClickStream stream, ClickRecorder recorder,
                    @Value("${app.clicks.workers:2}") int workers,
                    @Value("${app.clicks.batch-size:200}") int batchSize) {
        if (workers < 0 || batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("Invalid click worker or batch size");
        }
        this.stream = stream;
        this.recorder = recorder;
        this.workers = workers;
        this.batchSize = batchSize;
    }

    public void submit(String shortKey, DeviceType device) {
        var click = PendingClick.create(shortKey, device);
        try {
            stream.append(click);
        } catch (RuntimeException unavailable) {
            // A timed-out XADD may still complete. Reuse its delivery ID in MySQL.
            fallbacks.incrementAndGet();
            try {
                recorder.record(List.of(click));
            } catch (RuntimeException failed) {
                log.error("Could not confirm click storage", failed);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, null, failed);
            }
        }
    }

    @PostConstruct
    void start() {
        if (workers == 0) return;
        executor = Executors.newScheduledThreadPool(workers, new CustomizableThreadFactory("click-worker-"));
        for (int i = 0; i < workers; i++) {
            executor.scheduleWithFixedDelay(this::consume, i * 10L, 20, TimeUnit.MILLISECONDS);
        }
        executor.scheduleWithFixedDelay(this::monitor, 10, 10, TimeUnit.SECONDS);
    }

    void consume() {
        try {
            var deliveries = stream.read(batchSize);
            if (deliveries.isEmpty()) return;
            recorder.record(deliveries.stream().map(ClickStream.Delivery::click).toList());
            stream.acknowledge(deliveries);
        } catch (RuntimeException failure) {
            log.warn("Click batch pending retry ({})", failure.getClass().getSimpleName());
            try {
                Thread.sleep(500);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void monitor() {
        long count = fallbacks.getAndSet(0);
        if (count > 0) log.warn("{} click writes fell back to MySQL", count);
        try {
            long backlog = stream.backlog();
            if (backlog >= 1000) log.warn("Click stream backlog: {}", backlog);
        } catch (RuntimeException failure) {
            log.warn("Click stream unavailable ({})", failure.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void close() {
        if (executor == null) return;
        executor.shutdown();
        try {
            if (executor.awaitTermination(5, TimeUnit.SECONDS)) return;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        executor.shutdownNow();
    }
}
