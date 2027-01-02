package in.rahulojha.urlshortner.config;

import in.rahulojha.urlshortner.exception.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.function.Consumer;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;

@Configuration
@Profile("docs & !prod & !production")
@SecurityScheme(name = "bearer", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
class OpenApiConfig {
    @Bean
    OpenApiCustomizer errorResponses() {
        return api -> {
            ModelConverters.getInstance().read(ApiError.class).forEach(api.getComponents()::addSchemas);
            api.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
                var responses = operation.getResponses();
                Consumer<Integer> error = code -> responses.addApiResponse(code.toString(),
                        new ApiResponse().description(HttpStatus.valueOf(code).getReasonPhrase())
                                .content(new Content().addMediaType("application/json", new MediaType()
                                        .schema(new Schema<>().$ref("#/components/schemas/ApiError")))));
                error.accept(500);
                if (path.equals("/{shortKey}")) {
                    error.accept(410);
                    return;
                }
                if (!path.startsWith("/api/analytics/")) error.accept(400);
                if (path.startsWith("/api/auth/") || path.equals("/api/shorten")) error.accept(429);
                if (path.equals("/api/shorten")) {
                    operation.addSecurityItem(new io.swagger.v3.oas.models.security.SecurityRequirement());
                    error.accept(409);
                }
                if (path.equals("/api/auth/authenticate") || path.startsWith("/api/my-urls")
                        || path.startsWith("/api/analytics/")) error.accept(401);
                if (path.contains("{shortKey}")) error.accept(404);
                if (path.startsWith("/api/my-urls/")) error.accept(503);
            }));
        };
    }
}
