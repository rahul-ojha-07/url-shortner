package in.rahulojha.urlshortner.controller;

import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.dto.LinkChange;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.entity.UrlMapping;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import in.rahulojha.urlshortner.exception.InvalidFieldsException;
import in.rahulojha.urlshortner.service.UrlShorteningService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import static java.util.Objects.requireNonNull;

@RestController
@RequiredArgsConstructor
public class UrlController {

    private final UrlShorteningService urlShorteningService;

    @PostMapping("/api/shorten")
    public ResponseEntity<Map<String, String>> shortenUrl(@RequestBody ShortenRequest request) {
        Map<String, String> errors = new HashMap<>();
        if (!request.hasValidUrl()) {
            errors.put("url", ShortenRequest.INVALID_URL);
        }
        if (!request.hasValidAlias()) {
            errors.put("customAlias", "Choose a non-reserved alias of 1-10 letters (A-Z), digits, hyphens or underscores.");
        }
        InvalidFieldsException.throwIfInvalid(errors);

        User user = null;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User) {
            user = (User) authentication.getPrincipal();
        }

        String shortKey = urlShorteningService.shortenUrl(request, user);
        return ResponseEntity.ok(Map.of("shortKey", shortKey));
    }

    @PatchMapping("/api/my-urls/{shortKey}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable String shortKey, @AuthenticationPrincipal User owner,
                       @RequestBody Map<String, Object> body) {
        urlShorteningService.update(shortKey, owner, LinkChange.parse(body));
    }

    @GetMapping("/{shortKey}")
    public ResponseEntity<Void> redirect(@PathVariable String shortKey) {
        return urlShorteningService.getOriginalUrl(shortKey)
                .map(url -> ResponseEntity.status(HttpStatus.FOUND)
                        .location(requireNonNull(URI.create(url)))
                        .<Void>build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/api/my-urls")
    public ResponseEntity<List<UrlMapping>> getUserUrls() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User) {
            User user = (User) authentication.getPrincipal();
            return ResponseEntity.ok(urlShorteningService.getUserUrls(user));
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}
