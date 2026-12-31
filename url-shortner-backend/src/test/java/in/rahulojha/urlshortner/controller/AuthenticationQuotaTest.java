package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.entity.Role;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UserRepository;
import in.rahulojha.urlshortner.service.AuthenticationService;
import in.rahulojha.urlshortner.service.JwtService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationQuotaTest {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private JwtService jwt;
    @MockitoBean private AuthenticationService auth;
    @MockitoBean private StringRedisTemplate redis;

    static MockHttpServletRequestBuilder attempt(String endpoint, String client, String email) {
        return post("/api/auth/{endpoint}", endpoint).with(request -> {
            request.setRemoteAddr(client);
            return request;
        }).contentType("application/json").content("""
                {"email":"%s","username":"example","password":"test-password"}
                """.formatted(email));
    }

    @ParameterizedTest
    @CsvSource({"authenticate,login,10,60", "register,register,5,600"})
    @Transactional
    void throttlesBeforeAccountLookupEvenWithBearerToken(String endpoint, String scope,
                                                         String limit, String seconds) throws Exception {
        User owner = users.save(User.builder().email("known@example.org").role(Role.USER).build());
        String client = "192.0.2.10";
        when(redis.execute(ArgumentMatchers.<RedisScript<Long>>any(),
                eq(List.of("quota:" + scope + ":" + client)), eq(limit), eq(seconds))).thenReturn(8L);
        var known = mvc.perform(attempt(endpoint, client, owner.getEmail()))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "8"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message").value("Too many attempts. Please try again later."))
                .andExpect(jsonPath("$.fields").isEmpty())
                .andReturn().getResponse();
        var unknown = mvc.perform(attempt(endpoint, client, "unknown@example.org")
                        .header("Authorization", "Bearer " + jwt.generateToken(owner)))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "8"))
                .andReturn().getResponse();
        assertEquals(known.getContentAsString(), unknown.getContentAsString());
        verifyNoInteractions(auth);
    }
}
