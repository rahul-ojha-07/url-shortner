package in.rahulojha.urlshortner.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles({"prod", "docs"})
@SpringBootTest(properties = {
        "app.transport.public-origin=https://links.example.org",
        "app.transport.trusted-proxies=192.0.2.1",
        "app.cors.allowed-origins=https://app.example.org, https://admin.example.org"
})
@AutoConfigureMockMvc
class ProductionTransportTest {
    @Autowired private MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/swagger-ui/index.html", "/swagger-ui.html", "/v3/api-docs", "/v3/api-docs.yaml"})
    void blocksDocumentationEvenWithDocsProfile(String path) throws Exception {
        mvc.perform(get(path).secure(true)).andExpect(status().isUnauthorized());
    }

    @Test
    void redirectsToConfiguredOriginEvenWithSpoofedHeaders() throws Exception {
        mvc.perform(post(java.net.URI.create("/api/shorten?q=one%20two")).header("Host", "evil.example")
                        .header("Forwarded", "proto=https;host=evil.example")
                        .header("X-Forwarded-For", "192.0.2.1")
                        .header("X-Forwarded-Proto", "https"))
                .andExpect(status().isPermanentRedirect())
                .andExpect(redirectedUrl("https://links.example.org/api/shorten?q=one%20two"));
    }

    @Test
    void ignoresAmbiguousProxyScheme() throws Exception {
        mvc.perform(get("/abc").with(request -> {
                    request.setRemoteAddr("192.0.2.1");
                    return request;
                }).header("X-Forwarded-Proto", "https", "http"))
                .andExpect(status().isPermanentRedirect())
                .andExpect(redirectedUrl("https://links.example.org/abc"));
    }

    @Test
    void trustedProxyCanReportTls() throws Exception {
        mvc.perform(options("/api/shorten").with(request -> {
                    request.setRemoteAddr("192.0.2.1");
                    return request;
                }).header("X-Forwarded-Proto", "https")
                .header("Origin", "https://admin.example.org")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Expose-Headers", "Retry-After"))
                .andExpect(header().string("Access-Control-Allow-Origin", "https://admin.example.org"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:4200", "https://app.example.org.evil", "null"})
    void deniesUnlistedOrigins(String origin) throws Exception {
        mvc.perform(options("/api/shorten").secure(true).header("Origin", origin)
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void directTlsAllowsListedOrigin() throws Exception {
        mvc.perform(options("/api/shorten").secure(true).header("Origin", "https://app.example.org")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://app.example.org"));
    }
}
