package in.rahulojha.urlshortner.exception;

import java.util.Map;

public record ApiError(int status, String message, Map<String, String> fields) {
    public static ApiError forStatus(int status) {
        String message = switch (status) {
            case 400 -> "Check the request body and field types.";
            case 401 -> "Sign in to continue.";
            case 403 -> "You do not have permission for this action.";
            case 404 -> "Resource not found.";
            case 405 -> "This HTTP method is not supported.";
            case 410 -> "This link has expired.";
            case 503 -> "Link updates are temporarily unavailable. Try again later.";
            case 415 -> "Send the request as JSON.";
            case 429 -> "Too many attempts. Please try again later.";
            default -> status >= 500 ? "Something went wrong. Please try again later." : "Request rejected.";
        };
        return new ApiError(status, message, Map.of());
    }
}
