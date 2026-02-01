package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.dto.AuthRequest;
import in.rahulojha.urlshortner.dto.AuthResponse;
import in.rahulojha.urlshortner.dto.RegisterRequest;
import in.rahulojha.urlshortner.entity.Role;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.repository.UserRepository;
import lombok.RequiredArgsConstructor;

import static java.util.Objects.requireNonNull;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public AuthResponse register(RegisterRequest request) {
        var user = User.builder()
                .username(request.getUsername()) // This is display name, email is auth username
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER)
                .build();
        repository.save(requireNonNull(user));
        var jwtToken = jwtService.generateToken(user);
        return AuthResponse.builder()
                .token(jwtToken)
                .build();
    }

    public AuthResponse authenticate(AuthRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getEmail(),
                        request.getPassword()));
        var user = repository.findByEmail(request.getEmail())
                .orElseThrow();
        var jwtToken = jwtService.generateToken(user);
        return AuthResponse.builder()
                .token(jwtToken)
                .build();
    }
}
