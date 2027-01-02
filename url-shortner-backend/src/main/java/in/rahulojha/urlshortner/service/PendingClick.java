package in.rahulojha.urlshortner.service;

import java.time.Instant;
import java.util.UUID;

record PendingClick(String eventId, String shortKey, Instant time, DeviceType device) {
    static PendingClick create(String shortKey, DeviceType device) {
        return new PendingClick(UUID.randomUUID().toString(), shortKey, Instant.now(), device);
    }
}
