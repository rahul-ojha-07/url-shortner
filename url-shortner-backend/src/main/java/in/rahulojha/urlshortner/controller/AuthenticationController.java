package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.dto.AuthRequest;
import in.rahulojha.urlshortner.dto.AuthResponse;
import in.rahulojha.urlshortner.dto.RegisterRequest;
import in.rahulojha.urlshortner.exception.InvalidFieldsException;
import in.rahulojha.urlshortner.service.AuthenticationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthenticationController {

    private final AuthenticationService service;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request) {
        var errors = credentialErrors(request.getEmail(), request.getPassword());
        if (!StringUtils.hasText(request.getUsername())) {
            errors.put("username", "Enter a username.");
        }
        InvalidFieldsException.throwIfInvalid(errors);
        return ResponseEntity.ok(service.register(request));
    }

    @PostMapping("/authenticate")
    public ResponseEntity<AuthResponse> authenticate(@RequestBody AuthRequest request) {
        InvalidFieldsException.throwIfInvalid(credentialErrors(request.getEmail(), request.getPassword()));
        return ResponseEntity.ok(service.authenticate(request));
    }

    private Map<String, String> credentialErrors(String email, String password) {
        Map<String, String> errors = new HashMap<>();
        if (!StringUtils.hasText(email)) {
            errors.put("email", "Enter an email address.");
        }
        if (!StringUtils.hasText(password)) {
            errors.put("password", "Enter a password.");
        }
        return errors;
    }
}
