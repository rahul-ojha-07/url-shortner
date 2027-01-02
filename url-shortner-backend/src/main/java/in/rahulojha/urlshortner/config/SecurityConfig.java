package in.rahulojha.urlshortner.config;

import in.rahulojha.urlshortner.exception.ApiSecurityErrors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final ApiSecurityErrors apiSecurityErrors;
    private final AuthenticationProvider authenticationProvider;
    private final Environment environment;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Value("${app.transport.public-origin:}") String publicOrigin,
            @Value("${app.transport.trusted-proxies:}") String trustedProxies) throws Exception {
        if (production()) {
            validateOrigin(publicOrigin);
            http.addFilterBefore(new HttpsRedirectFilter(publicOrigin, split(trustedProxies)), HeaderWriterFilter.class);
        }
        String[] documentation = {"/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml",
                "/swagger-ui.html", "/swagger-ui/**"};
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(apiSecurityErrors)
                        .accessDeniedHandler(apiSecurityErrors))
                .authorizeHttpRequests(auth -> {
                    if (environment.matchesProfiles("docs") && !production()) {
                        auth.requestMatchers(HttpMethod.GET, documentation).permitAll();
                    }
                    auth.requestMatchers(documentation).denyAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/shorten").permitAll()
                        .requestMatchers(HttpMethod.GET, "/{shortKey}").permitAll()
                        .anyRequest().authenticated();
                })
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private boolean production() {
        return environment.matchesProfiles("prod", "production");
    }

    private static List<String> split(String values) {
        return Arrays.stream(values.split(",")).map(String::trim).filter(value -> !value.isEmpty()).toList();
    }

    private void validateOrigin(String value) {
        URI origin = URI.create(value);
        if (origin.getHost() == null || origin.getUserInfo() != null || !origin.getPath().isEmpty()
                || origin.getQuery() != null || origin.getFragment() != null || origin.getPort() > 65535
                || !("https".equals(origin.getScheme()) || (!production() && "http".equals(origin.getScheme())))) {
            throw new IllegalArgumentException("Expected an explicit origin with a host and no path. Production requires HTTPS.");
        }
    }

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = split(allowedOrigins);
        origins.forEach(this::validateOrigin);
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS", "HEAD"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setExposedHeaders(List.of("Retry-After"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
