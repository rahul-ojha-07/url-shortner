package in.rahulojha.urlshortner.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                              HttpStatusCode status, WebRequest request) {
        return super.handleExceptionInternal(ex, ApiError.forStatus(status.value()), headers, status, request);
    }

    @ExceptionHandler
    ResponseEntity<ApiError> invalidFields(InvalidFieldsException ex) {
        return ResponseEntity.badRequest().body(new ApiError(400, ex.getMessage(), ex.fields()));
    }

    @ExceptionHandler
    ResponseEntity<ApiError> aliasConflict(AliasConflictException ex) {
        return ResponseEntity.status(409).body(
                new ApiError(409, ex.getMessage(), Map.of("customAlias", ex.getMessage())));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> badCredentials() {
        return ResponseEntity.status(401).body(new ApiError(401, "Invalid email or password.", Map.of()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden() {
        return ResponseEntity.status(403).body(ApiError.forStatus(403));
    }

    @ExceptionHandler
    ResponseEntity<ApiError> unexpected(Exception ex) {
        log.error("Unhandled request failure ({})", ex.getClass().getName());
        return ResponseEntity.internalServerError().body(ApiError.forStatus(500));
    }
}
