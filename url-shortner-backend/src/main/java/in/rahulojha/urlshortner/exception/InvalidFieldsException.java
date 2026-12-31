package in.rahulojha.urlshortner.exception;

import java.util.Map;

public final class InvalidFieldsException extends RuntimeException {
    private final Map<String, String> fields;

    private InvalidFieldsException(Map<String, String> fields) {
        super("Check the highlighted fields.");
        this.fields = Map.copyOf(fields);
    }

    public Map<String, String> fields() {
        return fields;
    }

    public static void throwIfInvalid(Map<String, String> fields) {
        if (!fields.isEmpty()) {
            throw new InvalidFieldsException(fields);
        }
    }
}
