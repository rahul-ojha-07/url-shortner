package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.service.UrlShorteningService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static in.rahulojha.urlshortner.controller.CreationQuotaTest.shorten;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.data.redis.port=${QUOTA_TEST_REDIS_PORT}",
        "app.quota.limit=2", "app.quota.seconds=2"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "QUOTA_TEST_REDIS_PORT", matches = "[0-9]+")
class RedisQuotaTest {
    @Autowired private MockMvc mvc;
    @MockitoBean private UrlShorteningService service;

    @Test
    void allowsBurstThenRejectsOnlyThatClientUntilTheWindowExpires() throws Exception {
        when(service.shortenUrl(any(), isNull())).thenReturn("link");
        String client = "192.0.2.1";
        mvc.perform(shorten(client)).andExpect(status().isOk());
        mvc.perform(shorten(client)).andExpect(status().isOk());
        mvc.perform(shorten(client)).andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        mvc.perform(shorten("192.0.2.2")).andExpect(status().isOk());
        verify(service, times(3)).shortenUrl(any(), isNull());
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                mvc.perform(shorten(client)).andExpect(status().isOk()));
    }
}
