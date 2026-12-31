package in.rahulojha.urlshortner.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.exception.ApiExceptionHandler;
import in.rahulojha.urlshortner.service.UrlShorteningService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UrlValidationTest {
    private final UrlShorteningService service = mock(UrlShorteningService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new UrlController(service))
            .setControllerAdvice(new ApiExceptionHandler()).build();
    private final ObjectMapper mapper = new ObjectMapper();

    @ParameterizedTest
    @ValueSource(strings = {" ", " a", "a ", "ab cd", "12345678901", "a/b", "a?b", "a#b", "a.b",
            "API", "Analytics", "login", "REGISTER", "Dashboard", "error", "actuator", "assets"})
    void rejectsInvalidOrReservedAliases(String alias) throws Exception {
        when(service.shortenUrl(any(), isNull())).thenReturn("unused");
        mvc.perform(post("/api/shorten").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(new ShortenRequest("https://example.org", alias))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.customAlias").isNotEmpty());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a", "AB-c_d1234"})
    void acceptsEmptyOrInRangeAliases(String alias) throws Exception {
        var request = new ShortenRequest("https://example.org", alias);
        when(service.shortenUrl(request, null)).thenReturn("key");
        mvc.perform(post("/api/shorten").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(request)))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "/relative", "//example.org", "https:/path", "http://",
            "https://bad host", "https://example.org/%xy", "https://example.org:abc",
            "ftp://example.org", "javascript:alert(1)", "data:text/plain,hello"})
    void rejectsInvalidUrlsBeforeCallingService(String url) throws Exception {
        when(service.shortenUrl(any(), isNull())).thenReturn("unused");
        mvc.perform(post("/api/shorten").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(new ShortenRequest(url, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.url", containsString("HTTP")));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://example.org", "HTTPS://example.org:8443/a%2Fb?q=a%20b&n=2#part%201"})
    void passesValidUrlsUnchanged(String url) throws Exception {
        ShortenRequest request = new ShortenRequest(url, "alias");
        when(service.shortenUrl(request, null)).thenReturn("alias");
        mvc.perform(post("/api/shorten").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortKey").value("alias"));
    }
}
