package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.service.DeviceType;
import in.rahulojha.urlshortner.entity.ClickEvent;
import in.rahulojha.urlshortner.entity.Role;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UrlRepository;
import in.rahulojha.urlshortner.repository.UserRepository;
import in.rahulojha.urlshortner.service.JwtService;
import in.rahulojha.urlshortner.service.UrlShorteningService;
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnalyticsControllerTest {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private UrlRepository urls;
    @Autowired private EntityManager em;
    @Autowired private JwtService jwt;
    @MockitoBean private UrlShorteningService shortening;

    private User account(String email) {
        return users.save(User.builder().email(email).role(Role.USER).build());
    }

    private void createLink(User owner) {
        UrlMapping link = urls.save(UrlMapping.builder().user(owner).shortKey("abc")
                .destinationUrl("https://example.com").clickCount(1L).build());
        em.persist(ClickEvent.builder().urlMapping(link).build());
        em.flush();
        em.clear();
    }

    @Test
    void ownerCanSeePrivateAnalytics() throws Exception {
        User owner = account("owner@example.org");
        createLink(owner);
        mvc.perform(get("/api/analytics/abc").header("Authorization", "Bearer " + jwt.generateToken(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortKey").value("abc"))
                .andExpect(jsonPath("$.clickCount").value(1))
                .andExpect(jsonPath("$.deviceCounts[0].device").value("UNKNOWN"))
                .andExpect(jsonPath("$.deviceCounts[0].total").value(1))
                .andExpect(jsonPath("$.recentClicks.length()").value(1));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 47})
    void recentClicksLeaveHistoryUninitialized(int count) throws Exception {
        User owner = account("history@example.org");
        UrlMapping link = urls.save(UrlMapping.builder().user(owner).shortKey("history")
                .destinationUrl("https://example.org").clickCount((long) count).build());
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        for (int i = 0; i < count; i++) {
            em.createNativeQuery("insert into click_event(url_mapping_id, clicked_at) values (?, ?)")
                    .setParameter(1, link.getId()).setParameter(2, start.plusSeconds(i / 2)).executeUpdate();
        }
        em.clear();
        UrlMapping fetched = urls.findByShortKey("history").orElseThrow();
        var result = mvc.perform(get("/api/analytics/history")
                        .header("Authorization", "Bearer " + jwt.generateToken(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clickCount").value(count))
                .andExpect(jsonPath("$.recentClicks.length()").value(Math.min(count, 20)));
        for (int i = 0; i < Math.min(count, 20); i++) {
            result.andExpect(jsonPath("$.recentClicks[" + i + "]")
                    .value(start.plusSeconds((count - i - 1) / 2).toString()));
        }
        assertFalse(Hibernate.isInitialized(fetched.getClickEvents()));
    }

    @Test
    void otherAccountsCannotDistinguishPrivateAndMissingLinks() throws Exception {
        createLink(account("owner@example.org"));
        String auth = "Bearer " + jwt.generateToken(account("viewer@example.org"));
        for (String key : new String[]{"abc", "missing"}) {
            mvc.perform(get("/api/analytics/{key}", key).header("Authorization", auth))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").value("Resource not found."));
        }
    }

    @Test
    void anonymousLinksHaveNoAnalyticsViewer() throws Exception {
        createLink(null);
        String auth = "Bearer " + jwt.generateToken(account("viewer@example.org"));
        mvc.perform(get("/api/analytics/abc").header("Authorization", auth))
                .andExpect(status().isNotFound());
    }

    @Test
    void signedOutVisitorsCanRedirectButCannotReadAnalytics() throws Exception {
        createLink(account("owner@example.org"));
        when(shortening.getOriginalUrl("abc", DeviceType.UNKNOWN)).thenReturn(Optional.of("https://example.com"));
        mvc.perform(get("/abc")).andExpect(status().isFound()).andExpect(redirectedUrl("https://example.com"));
        mvc.perform(get("/api/analytics/abc")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void invalidTokenRequiresSignIn() throws Exception {
        mvc.perform(get("/api/analytics/abc").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }
}
