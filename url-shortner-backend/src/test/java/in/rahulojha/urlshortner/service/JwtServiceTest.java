package in.rahulojha.urlshortner.service;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.core.userdetails.User;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner().withBean(JwtService.class);
    private final User viewer = new User("viewer", "unused", java.util.List.of());

    @Test
    void unconfiguredInstancesNeverShareSigningMaterial() {
        context.run(first -> {
            String token = first.getBean(JwtService.class).generateToken(viewer);
            context.run(second -> assertThrows(JwtException.class,
                    () -> second.getBean(JwtService.class).isTokenValid(token, viewer)));
        });
    }

    @Test
    void configuredReplicasAcceptEachOthersTokens() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        var replicas = context.withPropertyValues("application.security.jwt.secret-key=" + key);
        replicas.run(first -> {
            String token = first.getBean(JwtService.class).generateToken(viewer);
            replicas.run(second -> assertTrue(second.getBean(JwtService.class).isTokenValid(token, viewer)));
        });
    }
}
