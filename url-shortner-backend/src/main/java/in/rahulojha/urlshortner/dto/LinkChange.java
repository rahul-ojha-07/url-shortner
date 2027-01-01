package in.rahulojha.urlshortner.dto;

import in.rahulojha.urlshortner.exception.InvalidFieldsException;

import java.util.Map;

public sealed interface LinkChange {
    record Destination(String url) implements LinkChange {}
    record Activity(boolean active) implements LinkChange {}
    record Deletion(boolean deleted) implements LinkChange {}

    // Reject coercion of numbers or strings into destructive boolean operations.
    static LinkChange parse(Map<String, Object> body) {
        if (body.size() == 1) {
            if (body.get("deleted") instanceof Boolean deleted) {
                return new Deletion(deleted);
            }
            if (body.get("active") instanceof Boolean active) {
                return new Activity(active);
            }
            if (body.containsKey("url")) {
                if (body.get("url") instanceof String url && ShortenRequest.isValidDestination(url)) {
                    return new Destination(url);
                }
                throw InvalidFieldsException.forField("url", ShortenRequest.INVALID_URL);
            }
        }
        throw InvalidFieldsException.forField("change", "Supply one URL or a boolean active or deleted flag.");
    }
}
