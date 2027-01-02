package in.rahulojha.urlshortner.service;

import java.time.Instant;
import java.util.UUID;

record PendingClick(String eventId, String shortKey, Instant time) {
    static PendingClick create(String shortKey) {
        return new PendingClick(UUID.randomUUID().toString(), shortKey, Instant.now());
    }
}
