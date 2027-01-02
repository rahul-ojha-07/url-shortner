package in.rahulojha.urlshortner.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ClickRecorder {
    private final JdbcTemplate jdbc;

    // Lock mappings before checking delivery IDs so concurrent replay and the Redis
    // timeout fallback see the first writer's commit. The unique index is a final guard.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void record(List<PendingClick> batch) {
        if (batch.isEmpty()) return;
        Map<String, PendingClick> fresh = new LinkedHashMap<>();
        for (var event : batch) fresh.putIfAbsent(event.eventId(), event);
        var keys = batch.stream().map(PendingClick::shortKey).distinct().sorted().toArray();
        var mappings = new TreeMap<String, Long>(String.CASE_INSENSITIVE_ORDER);
        jdbc.query("select short_key, id from url_mapping where short_key in (" +
                        placeholders(keys.length) + ") order by short_key for update",
                rs -> { mappings.put(rs.getString(1), rs.getLong(2)); }, keys);
        var ids = fresh.keySet().toArray();
        jdbc.query("select delivery_id from click_event where delivery_id in (" + placeholders(ids.length) + ")",
                rs -> { fresh.remove(rs.getString(1)); }, ids);
        if (fresh.isEmpty()) return;

        var counts = new TreeMap<Long, Integer>();
        var values = new ArrayList<Object>();
        for (var event : fresh.values()) {
            var mapping = Objects.requireNonNull(mappings.get(event.shortKey()), "Unknown click mapping");
            counts.merge(mapping, 1, Integer::sum);
            values.add(mapping);
            values.add(Timestamp.from(event.time()));
            values.add(event.eventId());
            values.add(event.device().name());
        }
        jdbc.update("insert into click_event (url_mapping_id, clicked_at, delivery_id, device) values " +
                String.join(",", Collections.nCopies(fresh.size(), "(?,?,?,?)")), values.toArray());

        var increments = new ArrayList<Object>();
        counts.forEach((id, count) -> {
            increments.add(id);
            increments.add(count);
        });
        increments.addAll(counts.keySet());
        String cases = " when ? then ?".repeat(counts.size());
        int changed = jdbc.update("update url_mapping set click_count = click_count + case id" +
                cases + " end where id in (" + placeholders(counts.size()) + ")", increments.toArray());
        if (changed != counts.size()) throw new IllegalStateException("Click counter update failed");
    }

    private static String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }
}
