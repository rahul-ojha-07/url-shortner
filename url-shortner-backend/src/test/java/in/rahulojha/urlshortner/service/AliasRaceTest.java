package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.repository.UrlRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
class AliasRaceTest {
    @Autowired MockMvc mvc;
    @Autowired UrlRepository urls;
    @MockitoBean StringRedisTemplate redis;
    @MockitoBean ValueOperations<String, String> values;

    @Test
    void oneWinnerOwnsBothDatabaseAndCache() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var first = pool.submit(() -> create(start, "Race", "https://one.example"));
            var second = pool.submit(() -> create(start, "race", "https://two.example"));
            int a = first.get(10, TimeUnit.SECONDS);
            int b = second.get(10, TimeUnit.SECONDS);
            assertEquals(List.of(200, 409), List.of(a, b).stream().sorted().toList());
            String winner = a == 200 ? "https://one.example" : "https://two.example";
            assertEquals(winner, urls.findByShortKey("race").orElseThrow().getDestinationUrl());
            verify(values).set(eq("redirect:v2:race"), eq(winner), any(Duration.class));
            verifyNoMoreInteractions(values);
        } finally {
            pool.shutdownNow();
            urls.findByShortKey("race").ifPresent(urls::delete);
        }
    }

    private int create(CyclicBarrier start, String alias, String destination) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        return mvc.perform(post("/api/shorten").contentType("application/json").content("""
                {"customAlias":"%s","url":"%s"}
                """.formatted(alias, destination))).andReturn().getResponse().getStatus();
    }
}
