package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.entity.ClickEvent;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.repository.UrlRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

@WebMvcTest(AnalyticsController.class)
@AutoConfigureMockMvc(addFilters = false)
class AnalyticsControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockBean
        private UrlRepository urlRepository;

        @MockBean
        private in.rahulojha.urlshortner.service.JwtService jwtService;

        @MockBean
        private org.springframework.security.core.userdetails.UserDetailsService userDetailsService;

        @Test
        void getAnalytics_shouldReturnData_whenKeyExists() throws Exception {
                // Arrange
                String shortKey = "abcdefg";
                UrlMapping mapping = UrlMapping.builder()
                                .shortKey(shortKey)
                                .destinationUrl("https://example.com")
                                .clickCount(10L)
                                .createdAt(Instant.now())
                                .clickEvents(Collections.singletonList(
                                                ClickEvent.builder().clickedAt(Instant.now()).build()))
                                .build();

                when(urlRepository.findByShortKey(shortKey)).thenReturn(Optional.of(mapping));

                // Act & Assert
                mockMvc.perform(get("/api/analytics/{shortKey}", shortKey))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.shortKey").value(shortKey))
                                .andExpect(jsonPath("$.clickCount").value(10));
        }

        @Test
        void getAnalytics_shouldReturn404_whenKeyNotFound() throws Exception {
                // Arrange
                when(urlRepository.findByShortKey(anyString())).thenReturn(Optional.empty());

                // Act & Assert
                mockMvc.perform(get("/api/analytics/unknown"))
                                .andExpect(status().isNotFound());
        }
}
