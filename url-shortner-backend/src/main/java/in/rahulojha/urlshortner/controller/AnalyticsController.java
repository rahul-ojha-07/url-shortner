package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.dto.AnalyticsResponse;
import in.rahulojha.urlshortner.entity.ClickEvent;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final UrlRepository urlRepository;

    @GetMapping("/{shortKey}")
    @Transactional(readOnly = true)
    public ResponseEntity<AnalyticsResponse> getAnalytics(@PathVariable String shortKey) {
        return urlRepository.findByShortKey(shortKey)
                .map(mapping -> {
                    List<java.time.Instant> recentClicks = mapping.getClickEvents().stream()
                            .sorted((a, b) -> b.getClickedAt().compareTo(a.getClickedAt())) // Descending
                            .limit(20) // Last 20 clicks
                            .map(ClickEvent::getClickedAt)
                            .collect(Collectors.toList());

                    AnalyticsResponse response = AnalyticsResponse.builder()
                            .shortKey(mapping.getShortKey())
                            .destinationUrl(mapping.getDestinationUrl())
                            .createdAt(mapping.getCreatedAt())
                            .clickCount(mapping.getClickCount())
                            .recentClicks(recentClicks)
                            .build();

                    return ResponseEntity.ok(response);
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
