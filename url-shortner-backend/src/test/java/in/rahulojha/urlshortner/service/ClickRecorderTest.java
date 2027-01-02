package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.repository.UrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// For MySQL use a disposable schema only. Hibernate recreates the tables.
@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=${CLICK_TEST_MYSQL_URL:jdbc:h2:mem:clicks}",
        "spring.datasource.username=${CLICK_TEST_MYSQL_USERNAME:sa}",
        "spring.datasource.password=${CLICK_TEST_MYSQL_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ClickRecorder.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ClickRecorderTest {
    @DynamicPropertySource
    static void mysqlSettings(DynamicPropertyRegistry properties) {
        String url = System.getenv("CLICK_TEST_MYSQL_URL");
        if (url != null) {
            if (!url.matches("jdbc:mysql://[^/]+/[a-zA-Z0-9_]*test[a-zA-Z0-9_]*(\\?.*)?")) {
                throw new IllegalArgumentException("Use a disposable MySQL schema with 'test' in its name");
            }
            properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
            properties.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.MySQLDialect");
        }
    }

    @Autowired private ClickRecorder recorder;
    @Autowired private UrlRepository urls;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("delete from click_event");
        jdbc.update("delete from url_mapping");
        urls.save(UrlMapping.builder().shortKey("example").destinationUrl("https://example.org").build());
    }

    @Test
    void replayAndDuplicatesWithinABatchAreCountedOnce() {
        var first = PendingClick.create("example", DeviceType.MOBILE);
        var second = PendingClick.create("example", DeviceType.UNKNOWN);
        recorder.record(List.of(first, first, second));
        recorder.record(List.of(first, second));
        assertTotals(2);
        assertEquals(1L, jdbc.queryForObject("select count(*) from click_event where device = 'MOBILE'", Long.class));
    }

    @Test
    void concurrentClicksIncrementBothTotals() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        var start = new CountDownLatch(1);
        var writes = new ArrayList<Future<?>>();
        try {
            for (int i = 0; i < 100; i++) {
                writes.add(pool.submit(() -> {
                    start.await();
                    recorder.record(List.of(PendingClick.create("example", DeviceType.UNKNOWN)));
                    return null;
                }));
            }
            start.countDown();
            for (var write : writes) {
                write.get(30, TimeUnit.SECONDS);
            }
            assertTotals(100);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void failedEventInsertRollsBackIncrement() {
        jdbc.execute("alter table click_event add column required_field int not null");
        try {
            var batch = List.of(PendingClick.create("example", DeviceType.UNKNOWN), PendingClick.create("example", DeviceType.UNKNOWN));
            assertThrows(DataAccessException.class, () -> recorder.record(batch));
            assertTotals(0);
        } finally {
            jdbc.execute("alter table click_event drop column required_field");
        }
    }

    private void assertTotals(long expected) {
        var mapping = urls.findByShortKey("example").orElseThrow();
        assertEquals(expected, mapping.getClickCount());
        assertEquals(expected, jdbc.queryForObject(
                "select count(*) from click_event where url_mapping_id = ?", Long.class, mapping.getId()));
    }
}
