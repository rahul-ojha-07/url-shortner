package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.entity.Role;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UrlRepository;
import in.rahulojha.urlshortner.repository.UserRepository;
import in.rahulojha.urlshortner.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardControllerTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired UrlRepository urls;
    @Autowired JwtService jwt;
    private String bearer;

    @BeforeEach
    void links() {
        User owner = account("owner@example.org");
        bearer = "Bearer " + jwt.generateToken(owner);
        link(owner, "one", "https://z.example/News%20Items");
        link(owner, "two", "https://a.example/News");
        link(owner, "a_b", "https://b.example/");
        link(account("other@example.org"), "other", "https://a.example/News");
        link(null, "anon", "https://a.example/News");
    }

    private User account(String email) {
        return users.save(User.builder().email(email).role(Role.USER).build());
    }

    private void link(User user, String key, String url) {
        urls.save(UrlMapping.builder().user(user).shortKey(key).destinationUrl(url).build());
    }

    private MockHttpServletRequestBuilder dashboard() {
        return get("/api/my-urls").header("Authorization", bearer);
    }

    @Test
    void dashboardRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/my-urls")).andExpect(status().isUnauthorized());
    }

    @Test
    void equalCountsArePagedStablyAndScopedToTheOwner() throws Exception {
        mvc.perform(page(0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[*].shortKey", contains("one", "two")))
                .andExpect(jsonPath("$.content[0].active").value(true))
                .andExpect(jsonPath("$.content[0].user").doesNotExist())
                .andExpect(jsonPath("$.content[0].redirectRevision").doesNotExist())
                .andExpect(jsonPath("$.content[0].clickEvents").doesNotExist());
        mvc.perform(page(1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].shortKey", contains("a_b")));
        mvc.perform(page(2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    private MockHttpServletRequestBuilder page(int page) {
        return dashboard().param("sort", "clickCount").param("direction", "asc")
                .param("size", "2").param("page", Integer.toString(page));
    }

    @Test
    void preservesLifecycleStateOnDashboardForRestoreAndResume() throws Exception {
        var deleted = urls.findByShortKey("two").orElseThrow();
        deleted.setDeleted(true);
        deleted.setActive(false);
        deleted.setExpiresAt(Instant.parse("2028-12-01T12:00:00Z"));
        mvc.perform(dashboard().param("sort", "shortKey").param("direction", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].shortKey").value("two"))
                .andExpect(jsonPath("$.content[0].active").value(false))
                .andExpect(jsonPath("$.content[0].deleted").value(true))
                .andExpect(jsonPath("$.content[0].expiresAt").value("2028-12-01T12:00:00Z"));
    }

    @Test
    void filtersDestinationsBeforeSortingAndCounting() throws Exception {
        mvc.perform(dashboard().param("search", " NEWS ").param("sort", "destinationUrl")
                        .param("direction", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].shortKey", contains("two", "one")))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @ParameterizedTest
    @CsvSource({"ON,one", "_,a_b", "%,one"})
    void searchesLiteralKeysAndUrls(String term, String expected) throws Exception {
        mvc.perform(dashboard().param("search", term))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].shortKey", contains(expected)));
    }

    @Test
    void otherOwnersKeyIsNotDiscoverable() throws Exception {
        mvc.perform(dashboard().param("search", "other"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @ParameterizedTest
    @CsvSource({"size,0", "size,101", "page,-1", "page,2147483647", "sort,user.password", "direction,invalid"})
    void rejectsInvalidPageOrSort(String field, String value) throws Exception {
        mvc.perform(dashboard().param(field, value)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields." + field).isNotEmpty());
    }
}
