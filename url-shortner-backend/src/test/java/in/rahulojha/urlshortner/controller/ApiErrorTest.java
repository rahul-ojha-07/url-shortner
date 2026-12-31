package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.exception.AliasConflictException;
import in.rahulojha.urlshortner.exception.ApiExceptionHandler;
import in.rahulojha.urlshortner.service.AuthenticationService;
import in.rahulojha.urlshortner.service.UrlShorteningService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiErrorTest {
    private final UrlShorteningService links = mock(UrlShorteningService.class);
    private final AuthenticationService auth = mock(AuthenticationService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
            new UrlController(links), new AuthenticationController(auth))
            .setControllerAdvice(new ApiExceptionHandler()).build();
    private static final String LINK = """
            {"url":"https://example.com","customAlias":"taken"}
            """;

    @Test
    void reportsAllInvalidFieldsBeforeWriting() throws Exception {
        mvc.perform(post("/api/shorten").contentType("application/json")
                        .content("""
                                {"url":"invalid","customAlias":"api"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.fields.url").isNotEmpty())
                .andExpect(jsonPath("$.fields.customAlias").isNotEmpty());
        verifyNoInteractions(links);
    }

    @Test
    void malformedJsonHasSafeMessage() throws Exception {
        mvc.perform(post("/api/shorten").contentType("application/json").content("{secret"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void duplicateAliasIsAConflict() throws Exception {
        when(links.shortenUrl(any(), isNull())).thenThrow(new AliasConflictException());
        mvc.perform(post("/api/shorten").contentType("application/json").content(LINK))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.fields.customAlias").isNotEmpty());
    }

    @Test
    void hidesUnexpectedFailureDetails() throws Exception {
        when(links.shortenUrl(any(), isNull())).thenThrow(new IllegalStateException("secret"));
        mvc.perform(post("/api/shorten").contentType("application/json").content(LINK))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void missingRedirectStillHasAnEmptyBody() throws Exception {
        mvc.perform(get("/absent")).andExpect(status().isNotFound()).andExpect(content().string(""));
    }

    @Test
    void validatesRegistrationFields() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.username").isNotEmpty())
                .andExpect(jsonPath("$.fields.email").isNotEmpty())
                .andExpect(jsonPath("$.fields.password").isNotEmpty());
        verifyNoInteractions(auth);
    }

    @Test
    void badCredentialsDoNotIdentifyAnAccount() throws Exception {
        when(auth.authenticate(any())).thenThrow(new BadCredentialsException("secret"));
        mvc.perform(post("/api/auth/authenticate").contentType("application/json")
                        .content("""
                                {"email":"test@example.org","password":"invalid"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void preservesRetryAfter() throws Exception {
        var limit = new ResponseStatusException(TOO_MANY_REQUESTS) {
            @Override public org.springframework.http.HttpHeaders getHeaders() {
                var headers = new org.springframework.http.HttpHeaders();
                headers.set("Retry-After", "15");
                return headers;
            }
        };
        when(links.shortenUrl(any(), isNull())).thenThrow(limit);
        mvc.perform(post("/api/shorten").contentType("application/json").content(LINK))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "15"))
                .andExpect(jsonPath("$.status").value(429));
    }
}
