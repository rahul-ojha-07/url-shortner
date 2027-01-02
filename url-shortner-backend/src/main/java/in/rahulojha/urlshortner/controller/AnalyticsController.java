package in.rahulojha.urlshortner.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import in.rahulojha.urlshortner.dto.AnalyticsResponse;
import in.rahulojha.urlshortner.repository.ClickEventRepository;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@SecurityRequirement(name = "bearer")
@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final UrlRepository urlRepository;
    private final ClickEventRepository events;

    @GetMapping("/{shortKey}")
    @Transactional(readOnly = true)
    public ResponseEntity<AnalyticsResponse> getAnalytics(@PathVariable String shortKey,
                                                          @AuthenticationPrincipal User viewer) {
        // Anonymous links have no owner. Hide inaccessible links behind the same 404 as missing keys.
        return urlRepository.findByShortKey(shortKey)
                .filter(mapping -> viewer != null && viewer.getId() != null && mapping.getUser() != null
                        && viewer.getId().equals(mapping.getUser().getId()))
                .map(mapping -> {
                    AnalyticsResponse response = AnalyticsResponse.builder()
                            .shortKey(mapping.getShortKey())
                            .destinationUrl(mapping.getDestinationUrl())
                            .createdAt(mapping.getCreatedAt())
                            .clickCount(mapping.getClickCount())
                            .deviceCounts(events.deviceCounts(mapping.getId()))
                            .recentClicks(events.latestClicks(mapping.getId()))
                            .build();

                    return ResponseEntity.ok(response);
                })
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
