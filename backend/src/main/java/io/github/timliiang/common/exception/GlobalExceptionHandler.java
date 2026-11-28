package io.github.timliiang.common.exception;

import io.github.timliiang.ai.exception.AiOutputException;
import io.github.timliiang.ai.exception.AiRateLimitedException;
import io.github.timliiang.ai.exception.AiUnavailableException;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.HashMap;
import java.util.Map;

// Spring picks the handler whose exception type is closest to the thrown one, so the specific
// handlers below win over the RuntimeException catch-all regardless of their order in this file.
//
// Body shapes: { "error": "..." } is shown to the user by the frontend's parseApiError;
// { field: "..." } is per-field validation; the 404/403 handlers keep their existing "message" key.
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // @Valid fails for DTO
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationError(
            MethodArgumentNotValidException ex) {

        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
                errors.put(error.getField(), error.getDefaultMessage()));

        return ResponseEntity.badRequest().body(errors);
    }

    // Spring MVC's own client errors that happen to be RuntimeExceptions (unparseable JSON body,
    // "abc" for a Long path variable). Without this they would fall into the 500 catch-all.
    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class})
    public ResponseEntity<Map<String, String>> handleMalformedRequest(RuntimeException ex) {
        return error(HttpStatus.BAD_REQUEST, "Malformed request");
    }

    // An upload over spring.servlet.multipart.max-file-size. 413 Payload Too Large, the status
    // made for exactly this. Listed before MultipartException: it is a subclass, and while Spring
    // would pick the closer match anyway, reading top-down then matches what happens.
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
        return error(HttpStatus.CONTENT_TOO_LARGE, "That image is over 2 MB. Choose a smaller one.");
    }

    // A malformed multipart body, or the "file" part missing altogether.
    @ExceptionHandler({MultipartException.class, MissingServletRequestPartException.class})
    public ResponseEntity<Map<String, String>> handleBadMultipart(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "Choose an image to upload.");
    }

    @ExceptionHandler(FieldValidationException.class)
    public ResponseEntity<Map<String, String>> handleFieldValidation(FieldValidationException ex) {
        return ResponseEntity.badRequest().body(Map.of(ex.getField(), ex.getMessage()));
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(BadRequestException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    // 401: the caller is not (or no longer) identified, e.g. a wrong password at login.
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, String>> handleAuthentication(AuthenticationException ex) {
        return error(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict(ConflictException ex) {
        return error(HttpStatus.CONFLICT, ex.getMessage());
    }

    // A unique constraint caught what an existsBy... check missed (two requests racing). The raw
    // message contains SQL, so it is logged, not returned.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation", ex);
        return error(HttpStatus.CONFLICT, "That conflicts with existing data");
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleResourceNotFound(
            ResourceNotFoundException ex) {

        Map<String, String> error = new HashMap<>();
        error.put("message", ex.getMessage());

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }

    // 403: the caller is identified but not allowed (editing someone else's review).
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(
            AccessDeniedException ex) {

        Map<String, String> error = new HashMap<>();
        error.put("message", ex.getMessage());

        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error);
    }

    // --- AI features. Each message is written for the member; causes are logged where thrown. ---

    // 422: their list is too thin for this feature yet. The message says what to do about it.
    @ExceptionHandler(NotEnoughDataException.class)
    public ResponseEntity<Map<String, String>> handleNotEnoughData(NotEnoughDataException ex) {
        return error(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
    }

    // 429 with Retry-After (seconds, rounded up so the client never retries a moment too early).
    @ExceptionHandler(AiRateLimitedException.class)
    public ResponseEntity<Map<String, String>> handleAiRateLimited(AiRateLimitedException ex) {
        long seconds = Math.max(1, (ex.getRetryAfter().toMillis() + 999) / 1000);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(Map.of("error", ex.getMessage()));
    }

    // 503: no AI vendor configured, or it didn't answer. Temporary, from the member's side.
    @ExceptionHandler(AiUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleAiUnavailable(AiUnavailableException ex) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    // 502: the model answered twice with nothing usable. Like TMDB failing, an upstream's fault.
    @ExceptionHandler(AiOutputException.class)
    public ResponseEntity<Map<String, String>> handleAiOutput(AiOutputException ex) {
        return error(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    // Anything else is a bug or an upstream failure, not the user's mistake: log the real cause,
    // return a generic 500. ResponseStatusException and similar already carry a deliberate status.
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleUnexpected(RuntimeException ex) {
        if (ex instanceof ErrorResponse errorResponse) {
            String detail = errorResponse.getBody().getDetail();
            return ResponseEntity.status(errorResponse.getStatusCode())
                    .body(Map.of("error", detail != null ? detail : "Request failed"));
        }
        log.error("Unhandled exception", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong");
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
