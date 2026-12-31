package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.service.AuthenticationService;
import in.rahulojha.urlshortner.service.UrlShorteningService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

import static in.rahulojha.urlshortner.controller.AuthenticationQuotaTest.attempt;
import static in.rahulojha.urlshortner.controller.CreationQuotaTest.shorten;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.data.redis.port=${QUOTA_TEST_REDIS_PORT}",
        "app.quota.limit=2", "app.quota.seconds=2",
        "app.quota.login.limit=1", "app.quota.login.seconds=2",
        "app.quota.register.limit=2", "app.quota.register.seconds=4"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "QUOTA_TEST_REDIS_PORT", matches = "[0-9]+")
class RedisQuotaTest {
    @Autowired private MockMvc mvc;
    @MockitoBean private UrlShorteningService service;
    @MockitoBean private AuthenticationService auth;

    // Isolate simultaneous builds using the same test Redis instance.
    private static String clientAddress() {
        return "2001:db8::%x:%x".formatted(ThreadLocalRandom.current().nextInt(65536),
                ThreadLocalRandom.current().nextInt(65536));
    }

    @Test
    void independentAuthenticationWindowsAndClients() throws Exception {
        String client = clientAddress();
        String other = clientAddress();
        String email = "known@example.org";
        mvc.perform(attempt("authenticate", client, email)).andExpect(status().isOk());
        mvc.perform(attempt("authenticate", client, "other@example.org"))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "2"));
        mvc.perform(attempt("authenticate", other, email)).andExpect(status().isOk());
        mvc.perform(attempt("register", client, email)).andExpect(status().isOk());
        mvc.perform(attempt("register", client, email)).andExpect(status().isOk());
        mvc.perform(attempt("register", client, email))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "4"));
        mvc.perform(attempt("register", other, email)).andExpect(status().isOk());
        verify(auth, times(2)).authenticate(any());
        verify(auth, times(3)).register(any());
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                mvc.perform(attempt("authenticate", client, email)).andExpect(status().isOk()));
        mvc.perform(attempt("register", client, email)).andExpect(status().isTooManyRequests());
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                mvc.perform(attempt("register", client, email)).andExpect(status().isOk()));
    }

    @Test
    void allowsBurstThenRejectsOnlyThatClientUntilTheWindowExpires() throws Exception {
        when(service.shortenUrl(any(), isNull())).thenReturn("link");
        String client = clientAddress();
        mvc.perform(shorten(client)).andExpect(status().isOk());
        mvc.perform(shorten(client)).andExpect(status().isOk());
        mvc.perform(shorten(client)).andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        mvc.perform(shorten(clientAddress())).andExpect(status().isOk());
        verify(service, times(3)).shortenUrl(any(), isNull());
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                mvc.perform(shorten(client)).andExpect(status().isOk()));
    }
}
