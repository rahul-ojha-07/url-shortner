package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.service.DeviceType;
import in.rahulojha.urlshortner.entity.Role;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UserRepository;
import in.rahulojha.urlshortner.service.JwtService;
import in.rahulojha.urlshortner.service.UrlShorteningService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CreationQuotaTest {
    @Autowired private MockMvc mvc;
    @MockitoBean private UrlShorteningService service;
    @MockitoBean private StringRedisTemplate redis;

    static MockHttpServletRequestBuilder shorten(String address) {
        return post("/api/shorten").with(request -> {
            request.setRemoteAddr(address);
            return request;
        }).contentType("application/json").content("{\"url\":\"https://example.org\"}");
    }

    @Test
    void rejectsOverQuotaBeforeCreationAndIgnoresForwardedAddresses() throws Exception {
        when(redis.execute(ArgumentMatchers.<RedisScript<Long>>any(),
                eq(List.of("quota:shorten:192.0.2.1")), eq("10"), eq("60"))).thenReturn(12L);
        when(service.shortenUrl(any(), isNull())).thenReturn("link");
        mvc.perform(shorten("192.0.2.1").header("X-Forwarded-For", "192.0.2.2"))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "12"));
        verifyNoInteractions(service);
    }

    @Test
    void allowsCreationDuringRedisOutage() throws Exception {
        when(redis.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), anyString(), anyString()))
                .thenThrow(new RedisConnectionFailureException("offline"));
        when(service.shortenUrl(any(), isNull())).thenReturn("link");
        mvc.perform(shorten("192.0.2.1")).andExpect(status().isOk());
        verify(redis).execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), anyString(), anyString());
    }

    @Test
    @Transactional
    void redirectsAndAuthenticatedCreationsSkipQuota(@Autowired UserRepository users,
                                                     @Autowired JwtService jwt) throws Exception {
        User owner = users.save(User.builder().email("owner@example.org").role(Role.USER).build());
        when(service.shortenUrl(any(), eq(owner))).thenReturn("link");
        when(service.getOriginalUrl("link", DeviceType.UNKNOWN)).thenReturn(Optional.of("https://example.org"));
        mvc.perform(shorten("192.0.2.1").header("Authorization", "Bearer " + jwt.generateToken(owner)))
                .andExpect(status().isOk());
        mvc.perform(get("/link")).andExpect(status().isFound()).andExpect(redirectedUrl("https://example.org"));
        verifyNoInteractions(redis);
    }
}
