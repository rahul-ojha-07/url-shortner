package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.entity.UrlMapping;
import in.rahulojha.urlshortner.repository.UrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.sql.SQLException;
import java.time.Clock;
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

    private UrlShorteningService urlShorteningService;

    @BeforeEach
    void setUp() {
        var clock = Clock.systemUTC();
        var cache = new RedirectCache(urlRepository, redisTemplate, clock);
        urlShorteningService = new UrlShorteningService(urlRepository, cache, clock, clicks);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void customAliasIsCanonicalBeforeDatabaseAndCacheAccess() {
        var request = new ShortenRequest("https://example.org", "My-Link");
        assertEquals("my-link", urlShorteningService.shortenUrl(request, null));
        verify(urlRepository).save(argThat(mapping -> mapping.getShortKey().equals("my-link")));
        verify(valueOperations).set(eq("redirect:v2:my-link"), eq(request.getUrl()), any(Duration.class));
    }

    @Test
    void retriesDuplicateGeneratedKeyAndPublishesOnlyTheWinner() {
        when(urlRepository.save(any())).thenThrow(duplicate()).thenAnswer(call -> call.getArgument(0));
        when(urlRepository.existsByShortKey(anyString())).thenReturn(true);
        var request = new ShortenRequest("https://example.org", null);
        String key = urlShorteningService.shortenUrl(request, null);
        verify(urlRepository, times(2)).save(any());
        verify(valueOperations).set(eq("redirect:v2:" + key), eq(request.getUrl()), any(Duration.class));
        verifyNoMoreInteractions(valueOperations);
    }

    @Test
    void stopsAfterFiveGeneratedKeyCollisions() {
        when(urlRepository.save(any())).thenThrow(duplicate());
        when(urlRepository.existsByShortKey(anyString())).thenReturn(true);
        var request = new ShortenRequest("https://example.org", null);
        assertThrows(IllegalStateException.class, () -> urlShorteningService.shortenUrl(request, null));
        verify(urlRepository, times(5)).save(any());
        verifyNoInteractions(valueOperations);
    }

    @Test
    void propagatesForeignKeyFailuresWithoutRetry() {
        var failure = new DataIntegrityViolationException("foreign key", new SQLException("fk", "23000", 1452));
        when(urlRepository.save(any())).thenThrow(failure);
        var request = new ShortenRequest("https://example.org", null);
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> urlShorteningService.shortenUrl(request, null)));
        verify(urlRepository).save(any());
        verifyNoInteractions(valueOperations);
    }

    private DataIntegrityViolationException duplicate() {
        return new DataIntegrityViolationException("duplicate", new SQLException("duplicate", "23000", 1062));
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
        verify(valueOperations).set(eq("redirect:v2:" + shortKey), eq(originalUrl), any(Duration.class));
    }

    @Test
    void getOriginalUrl_shouldReturnCachedUrl_whenInRedis() {
        // Arrange
        String shortKey = "abcdefg";
        String originalUrl = "https://www.google.com";
        when(valueOperations.get("redirect:v2:" + shortKey)).thenReturn(originalUrl);

        // Act
        Optional<String> result = urlShorteningService.getOriginalUrl(shortKey, DeviceType.UNKNOWN);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(originalUrl, result.get());

        verifyNoInteractions(urlRepository);
        verify(clicks).submit(shortKey, DeviceType.UNKNOWN);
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

        when(valueOperations.get("redirect:v2:" + shortKey)).thenReturn(null);
        when(urlRepository.findForRedirectByShortKey(shortKey)).thenReturn(Optional.of(mapping));

        // Act
        Optional<String> result = urlShorteningService.getOriginalUrl(shortKey, DeviceType.UNKNOWN);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(originalUrl, result.get());

        verify(valueOperations).set(eq("redirect:v2:" + shortKey), eq(originalUrl), any(Duration.class));
        verify(urlRepository).findForRedirectByShortKey(shortKey);
        verify(clicks).submit(shortKey, DeviceType.UNKNOWN);
    }

    @Test
    void getOriginalUrl_shouldReturnEmpty_whenNotFound() {
        // Arrange
        String shortKey = "unknown";
        when(valueOperations.get("redirect:v2:" + shortKey)).thenReturn(null);
        when(urlRepository.findForRedirectByShortKey(shortKey)).thenReturn(Optional.empty());

        // Act
        Optional<String> result = urlShorteningService.getOriginalUrl(shortKey, DeviceType.UNKNOWN);

        // Assert
        assertFalse(result.isPresent());
        verifyNoInteractions(clicks);
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }
}
