package in.rahulojha.urlshortner.dto;

import lombok.Builder;
import lombok.Data;
import java.time.Instant;
import java.util.List;

@Data
@Builder
public class AnalyticsResponse {
    private String shortKey;
    private String destinationUrl;
    private Instant createdAt;
    private Long clickCount;
    public record DeviceCount(String device, long total) {}
    private List<DeviceCount> deviceCounts;
    private List<Instant> recentClicks;
}
