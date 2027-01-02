package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.service.DeviceType;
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
    void ownerEditsWarmAndColdWithoutChangingIdentityOrHistory() throws Exception {
        createLink("");
        var link = urls.findByShortKey("life").orElseThrow();
        link.setClickCount(12L);
        urls.save(link);
        redirect("https://old.test");
        assertFalse(cache.isEmpty());
        change("{\"url\":\"javascript:bad\"}", 400);
        change("{\"url\":\"https://new.test/a%20b\"}", 204);
        redirect("https://new.test/a%20b");
        redirect("https://new.test/a%20b");
        var updated = urls.findByShortKey("life").orElseThrow();
        assertEquals(link.getId(), updated.getId());
        assertEquals(12, updated.getClickCount());
    }

    @Test
    void rejectsOtherAccountsAndVisitors() throws Exception {
        createLink("");
        var other = users.save(User.builder().email("other@links.test").role(Role.USER).build());
        try {
            token = "Bearer " + jwt.generateToken(other);
            change("{\"url\":\"https://other.test\"}", 404);
            change("{\"deleted\":true}", 404);
            change("{\"active\":false}", 404);
            mvc.perform(patch("/api/my-urls/life").contentType("application/json")
                    .content("{\"deleted\":true}")).andExpect(status().isUnauthorized());
            redirect("https://old.test");
        } finally {
            users.delete(other);
        }
    }

    @Test
    void softDeleteReservesKeyAndRestoresHistory() throws Exception {
        createLink("");
        var link = urls.findByShortKey("life").orElseThrow();
        link.setClickCount(9L);
        urls.save(link);
        redirect("https://old.test");
        change("{\"deleted\":true}", 204);
        mvc.perform(get("/life")).andExpect(status().isNotFound());
        verify(clicks, times(1)).submit("life", DeviceType.UNKNOWN);
        mvc.perform(post("/api/shorten").header("Authorization", token).contentType("application/json")
                .content("{\"url\":\"https://other.test\",\"customAlias\":\"life\"}"))
                .andExpect(status().isConflict());
        change("{\"deleted\":false}", 204);
        redirect("https://old.test");
        assertEquals(9, urls.findByShortKey("life").orElseThrow().getClickCount());
    }

    @Test
    void pauseBlocksCacheAndClicksEvenAcrossRestore() throws Exception {
        createLink("");
        redirect("https://old.test");
        change("{\"active\":false}", 204);
        mvc.perform(get("/life")).andExpect(status().isNotFound());
        change("{\"deleted\":true}", 204);
        change("{\"deleted\":false}", 204);
        mvc.perform(get("/life")).andExpect(status().isNotFound());
        verify(clicks, times(1)).submit("life", DeviceType.UNKNOWN);
        change("{\"active\":true}", 204);
        redirect("https://old.test");
    }

    @Test
    void expirationBoundsCacheAndBlocksWarmColdAndResumedRedirects() throws Exception {
        createLink(",\"expiresAt\":\"2030-01-01T01:00:05+01:00\"");
        redirect("https://old.test");
        verify(values, atLeastOnce()).set(anyString(), anyString(), eq(Duration.ofSeconds(5)));
        when(clock.instant()).thenReturn(now.plusSeconds(5));
        mvc.perform(get("/life")).andExpect(status().isGone());
        cache.clear();
        mvc.perform(get("/life")).andExpect(status().isGone());
        change("{\"active\":false}", 204);
        change("{\"active\":true}", 204);
        mvc.perform(get("/life")).andExpect(status().isGone());
        verify(clicks, times(1)).submit("life", DeviceType.UNKNOWN);
    }

    @Test
    void rejectsNonFutureExpiry() throws Exception {
        mvc.perform(post("/api/shorten").header("Authorization", token).contentType("application/json")
                .content("{\"url\":\"https://old.test\",\"expiresAt\":\"2030-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.expiresAt").exists());
    }

    @Test
    void concurrentColdReadCannotRepopulateAfterPause() throws Exception {
        createLink("");
        var publishing = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            publishing.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            cache.put(call.getArgument(0), call.getArgument(1));
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var read = pool.submit(() -> {
                redirect("https://old.test");
                return null;
            });
            assertTrue(publishing.await(5, TimeUnit.SECONDS));
            var pause = pool.submit(() -> {
                change("{\"active\":false}", 204);
                return null;
            });
            try {
                assertThrows(java.util.concurrent.TimeoutException.class, () -> pause.get(150, TimeUnit.MILLISECONDS));
            } finally {
                release.countDown();
            }
            read.get(5, TimeUnit.SECONDS);
            pause.get(5, TimeUnit.SECONDS);
        }
        assertTrue(cache.isEmpty());
        mvc.perform(get("/life")).andExpect(status().isNotFound());
        verify(clicks, times(1)).submit("life", DeviceType.UNKNOWN);
    }

    @Test
    void malformedChangesCannotDeleteOrPauseALink() throws Exception {
        createLink("");
        change("{}", 400);
        change("{\"deleted\":true,\"active\":false}", 400);
        change("{\"deleted\":1}", 400);
        change("{\"active\":\"false\"}", 400);
        change("{\"url\":\"https://other.test\",\"unexpected\":true}", 400);
        redirect("https://old.test");
    }

    @Test
    void guestExpirationIsCheckedOnWarmHitsAndCannotBeClaimed() throws Exception {
        mvc.perform(post("/api/shorten").contentType("application/json")
                .content("""
                        {"url":"https://old.test","customAlias":"life","expiresAt":"2030-01-01T00:00:05Z"}
                        """))
                .andExpect(status().isOk());
        change("{\"deleted\":true}", 404);
        redirect("https://old.test");
        when(clock.instant()).thenReturn(now.plusSeconds(5));
        mvc.perform(get("/life")).andExpect(status().isGone());
        verify(clicks, times(1)).submit("life", DeviceType.UNKNOWN);
    }

    @Test
    void restoredCacheSnapshotCannotResurrectChangedLinks() throws Exception {
        createLink("");
        redirect("https://old.test");
        var snapshot = Map.copyOf(cache);
        assertFalse(snapshot.isEmpty());
        change("{\"url\":\"https://new.test\"}", 204);
        cache.putAll(snapshot);
        redirect("https://new.test");
        change("{\"active\":false}", 204);
        cache.putAll(snapshot);
        mvc.perform(get("/life")).andExpect(status().isNotFound());
        change("{\"active\":true}", 204);
        change("{\"deleted\":true}", 204);
        cache.putAll(snapshot);
        mvc.perform(get("/life")).andExpect(status().isNotFound());
        verify(clicks, times(2)).submit("life", DeviceType.UNKNOWN);
    }

    @Test
    void failedEvictionRollsBackMutation() throws Exception {
        createLink("");
        redirect("https://old.test");
        when(redis.delete(anyString())).thenThrow(new RedisConnectionFailureException("offline"));
        change("{\"deleted\":true}", 503);
        cache.clear();
        redirect("https://old.test");
    }
}
