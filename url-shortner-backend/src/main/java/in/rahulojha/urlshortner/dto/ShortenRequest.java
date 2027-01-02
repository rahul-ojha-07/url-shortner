package in.rahulojha.urlshortner.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates destinations and the shared key namespace. Keep reserved names
 * in sync with application routes and apply them to generated keys as well.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ShortenRequest {
    public static final String INVALID_URL = "Enter an absolute HTTP or HTTPS URL with a host.";
    private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9_-]{1,10}");
    private static final Set<String> RESERVED = Set.of("api", "analytics", "dashboard", "login",
            "register", "assets", "error", "actuator", "auth", "shorten", "my-urls", "swagger-ui");

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private String url;
    @Schema(pattern = "[A-Za-z0-9_-]{0,10}", description = "Empty generates a key. Reserved names are rejected.")
    private String customAlias;
    private Instant expiresAt;

    public ShortenRequest(String url, String customAlias) {
        this(url, customAlias, null);
    }

    public boolean hasValidAlias() {
        return customAlias == null || customAlias.isEmpty()
                || (ALIAS.matcher(customAlias).matches() && !isReserved(customAlias));
    }

    public static boolean isReserved(String key) {
        return RESERVED.contains(key.toLowerCase(Locale.ROOT));
    }

    public boolean hasValidUrl() {
        return isValidDestination(url);
    }

    public static boolean isValidDestination(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = new URI(url);
            return uri.getHost() != null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
