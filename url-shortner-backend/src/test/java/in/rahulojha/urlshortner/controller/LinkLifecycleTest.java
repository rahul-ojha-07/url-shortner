package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.entity.*;
import in.rahulojha.urlshortner.repository.*;
import in.rahulojha.urlshortner.service.ClickDispatcher;
import in.rahulojha.urlshortner.service.JwtService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.*;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LinkLifecycleTest {
    @Autowired MockMvc mvc;
    @Autowired UrlRepository urls;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;
    @MockitoBean StringRedisTemplate redis;
    @MockitoBean ValueOperations<String,String> values;
    @MockitoBean ClickDispatcher clicks;
    @MockitoBean Clock clock;
    private final Instant now = Instant.parse("2030-01-01T00:00:00Z");
    private final Map<String,String> cache = new HashMap<>();
    private User owner;
    private String token;

    @BeforeEach
    void prepare() {
        when(clock.instant()).thenReturn(now);
        owner = users.save(User.builder().email("owner@links.test").role(Role.USER).build());
        token = "Bearer " + jwt.generateToken(owner);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> cache.get(call.getArgument(0)));
        doAnswer(call -> {
            cache.put(call.getArgument(0), call.getArgument(1));
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
        when(redis.delete(anyString())).thenAnswer(call -> cache.remove(call.getArgument(0)) != null);
    }

    @AfterEach
    void clean() {
        urls.findByShortKey("life").ifPresent(urls::delete);
        users.delete(owner);
    }

    private void createLink(String extra) throws Exception {
        mvc.perform(post("/api/shorten").header("Authorization", token).contentType("application/json")
                .content("{\"url\":\"https://old.test\",\"customAlias\":\"life\"" + extra + "}"))
                .andExpect(status().isOk());
    }

    private void change(String json, int expected) throws Exception {
        mvc.perform(patch("/api/my-urls/life").header("Authorization", token)
                .contentType("application/json").content(json)).andExpect(status().is(expected));
    }

    private void redirect(String url) throws Exception {
        mvc.perform(get("/life")).andExpect(status().isFound()).andExpect(redirectedUrl(url));
    }

    @Test
    void expirationBoundsCacheAndBlocksWarmColdRedirects() throws Exception {
        createLink(",\"expiresAt\":\"2030-01-01T01:00:05+01:00\"");
        redirect("https://old.test");
        verify(values, atLeastOnce()).set(anyString(), anyString(), eq(Duration.ofSeconds(5)));
        when(clock.instant()).thenReturn(now.plusSeconds(5));
        mvc.perform(get("/life")).andExpect(status().isGone());
        cache.clear();
        mvc.perform(get("/life")).andExpect(status().isGone());
        mvc.perform(get("/life")).andExpect(status().isGone());
        verify(clicks, times(1)).submit("life");
    }

    @Test
    void rejectsNonFutureExpiry() throws Exception {
        mvc.perform(post("/api/shorten").header("Authorization", token).contentType("application/json")
                .content("{\"url\":\"https://old.test\",\"expiresAt\":\"2030-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.expiresAt").exists());
    }

}
