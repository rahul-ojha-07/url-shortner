package in.rahulojha.urlshortner.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import in.rahulojha.urlshortner.dto.ShortenRequest;
import in.rahulojha.urlshortner.dto.LinkChange;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.exception.InvalidFieldsException;
import in.rahulojha.urlshortner.service.UrlShorteningService;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import in.rahulojha.urlshortner.service.DeviceType;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import static java.util.Objects.requireNonNull;

@RestController
@RequiredArgsConstructor
public class UrlController {

    private final UrlShorteningService urlShorteningService;

    @io.swagger.v3.oas.annotations.Operation(description = "Send a bearer token to own the link. Omit it for a guest link.")
    @SecurityRequirement(name = "bearer")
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

    @SecurityRequirement(name = "bearer")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            schema = @Schema(oneOf = {LinkChange.Destination.class, LinkChange.Activity.class, LinkChange.Deletion.class})))
    @PatchMapping("/api/my-urls/{shortKey}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable String shortKey, @AuthenticationPrincipal User owner,
                       @RequestBody Map<String, Object> body) {
        urlShorteningService.update(shortKey, owner, LinkChange.parse(body));
    }

    @ApiResponse(responseCode = "302", description = "Follow the destination", content = @Content,
            headers = @Header(name = "Location", schema = @Schema(type = "string", format = "uri")))
    @ApiResponse(responseCode = "404", description = "Missing, paused or deleted", content = @Content)
    @GetMapping("/{shortKey}")
    public ResponseEntity<Void> redirect(@PathVariable String shortKey,
                                         @RequestHeader(value = "User-Agent", required = false) String agent) {
        return urlShorteningService.getOriginalUrl(shortKey, DeviceType.parse(agent))
                .map(url -> ResponseEntity.status(HttpStatus.FOUND)
                        .location(requireNonNull(URI.create(url)))
                        .<Void>build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
