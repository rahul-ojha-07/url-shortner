package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.dto.AnalyticsResponse;
import in.rahulojha.urlshortner.entity.ClickEvent;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Exposes a link's count and newest events to its owner. The read transaction
 * keeps the lazy event collection available while building the response.
 */
@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final UrlRepository urlRepository;

    @GetMapping("/{shortKey}")
    @Transactional(readOnly = true)
    public ResponseEntity<AnalyticsResponse> getAnalytics(@PathVariable String shortKey,
                                                          @AuthenticationPrincipal User viewer) {
        // Anonymous links have no owner. Hide inaccessible links behind the same 404 as missing keys.
        return urlRepository.findByShortKey(shortKey)
                .filter(mapping -> viewer != null && viewer.getId() != null && mapping.getUser() != null
                        && viewer.getId().equals(mapping.getUser().getId()))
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
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
