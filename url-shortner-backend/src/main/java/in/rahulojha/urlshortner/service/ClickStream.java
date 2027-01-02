package in.rahulojha.urlshortner.service;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
class ClickStream {
    static final String KEY = "linksnap:clicks:v1";
    private final StringRedisTemplate redis;
    private static final RedisScript<List> READ =
            RedisScript.of(new ClassPathResource("click-read.lua"), List.class);
    private static final DefaultRedisScript<Long> ACK = new DefaultRedisScript<>("""
            redis.call('XACK', KEYS[1], 'recorders', unpack(ARGV))
            return redis.call('XDEL', KEYS[1], unpack(ARGV))
            """, Long.class);

    record Delivery(String streamId, PendingClick click) {}

    void append(PendingClick click) {
        // Stored keys are generated or validated ASCII aliases, with no whitespace.
        var value = click.eventId() + " " + click.time() + " " + click.shortKey() + " " + click.device();
        if (redis.opsForStream().add(KEY, Map.of("click", value)) == null) {
            throw new IllegalStateException("No stream acknowledgement");
        }
    }

    List<Delivery> read(int size) {
        List<?> values = redis.execute(READ, List.of(KEY), Integer.toString(size));
        var deliveries = new ArrayList<Delivery>();
        for (int i = 0; i < values.size(); i += 2) {
            var parts = values.get(i + 1).toString().split(" ", 4);
            deliveries.add(new Delivery(values.get(i).toString(),
                    new PendingClick(parts[0], parts[2], Instant.parse(parts[1]),
                            parts.length == 3 ? DeviceType.UNKNOWN : DeviceType.valueOf(parts[3]))));
        }
        return deliveries;
    }

    void acknowledge(List<Delivery> batch) {
        redis.execute(ACK, List.of(KEY), batch.stream().map(Delivery::streamId).toArray());
    }

    Long backlog() {
        return redis.opsForStream().size(KEY);
    }
}
