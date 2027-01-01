package in.rahulojha.urlshortner.dto;

import java.time.Instant;

public record DashboardLink(Long id, String shortKey, String destinationUrl, Instant createdAt,
                            Long clickCount, boolean active, boolean deleted, Instant expiresAt) {}
