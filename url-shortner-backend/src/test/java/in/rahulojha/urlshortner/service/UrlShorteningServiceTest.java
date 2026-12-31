package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.repository.UrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UrlShorteningServiceTest {

    @Mock
    private UrlRepository urlRepository;

    @Mock
    private ClickDispatcher clicks;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private UrlShorteningService urlShorteningService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void customAliasIsCanonicalBeforeDatabaseAndCacheAccess() {
        var request = new ShortenRequest("https://example.org", "My-Link");
        assertEquals("my-link", urlShorteningService.shortenUrl(request, null));
        verify(urlRepository).existsByShortKey("my-link");
        verify(valueOperations).set(eq("my-link"), eq(request.getUrl()), any(Duration.class));
    }

    @Test
    void shortenUrl_shouldGenerateKeyAndSave() {
        // Arrange
        String originalUrl = "https://www.google.com";
        ShortenRequest request = ShortenRequest.builder().url(originalUrl).build();

        // Act
        String shortKey = urlShorteningService.shortenUrl(request, null);

        // Assert
        assertNotNull(shortKey);
        assertEquals(7, shortKey.length());

        verify(urlRepository).save(any(UrlMapping.class));
        verify(valueOperations).set(eq(shortKey), eq(originalUrl), any(Duration.class));
    }

    @Test
    void getOriginalUrl_shouldReturnCachedUrl_whenInRedis() {
        // Arrange
        String shortKey = "abcdefg";
        String originalUrl = "https://www.google.com";
        when(valueOperations.get(shortKey)).thenReturn(originalUrl);

        // Act
        Optional<String> result = urlShorteningService.getOriginalUrl(shortKey);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(originalUrl, result.get());

        verifyNoInteractions(urlRepository);
        verify(clicks).submit(shortKey);
    }

    @Test
    void getOriginalUrl_shouldReturnDbUrlAndCache_whenNotInRedis() {
        // Arrange
        String shortKey = "abcdefg";
        String originalUrl = "https://www.google.com";
        UrlMapping mapping = UrlMapping.builder()
                .shortKey(shortKey)
                .destinationUrl(originalUrl)
                .build();

        when(valueOperations.get(shortKey)).thenReturn(null);
        when(urlRepository.findByShortKey(shortKey)).thenReturn(Optional.of(mapping));

        // Act
        Optional<String> result = urlShorteningService.getOriginalUrl(shortKey);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(originalUrl, result.get());

        verify(valueOperations).set(eq(shortKey), eq(originalUrl), any(Duration.class));
        verify(urlRepository).findByShortKey(shortKey);
        verify(clicks).submit(shortKey);
    }

    @Test
    void getOriginalUrl_shouldReturnEmpty_whenNotFound() {
        // Arrange
        String shortKey = "unknown";
        when(valueOperations.get(shortKey)).thenReturn(null);
        when(urlRepository.findByShortKey(shortKey)).thenReturn(Optional.empty());

        // Act
        Optional<String> result = urlShorteningService.getOriginalUrl(shortKey);

        // Assert
        assertFalse(result.isPresent());
        verifyNoInteractions(clicks);
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }
}
