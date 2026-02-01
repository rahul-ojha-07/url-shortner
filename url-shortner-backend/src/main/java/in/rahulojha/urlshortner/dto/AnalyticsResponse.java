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
    private List<Instant> recentClicks;
}
