package com.maniayya.wms.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Instant;
import java.util.List;

/**
 * Turns exceptions into ApiError JSON.
 * The parent class already knows the status code for Spring's own web errors
 * (bad JSON, wrong HTTP method, unknown URL...); we only change the body.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ApiError> handleNotFound(NotFoundException ex, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(UnauthorizedException.class)
    ResponseEntity<ApiError> handleUnauthorized(UnauthorizedException ex, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<ApiError> handleConflict(ConflictException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    ResponseEntity<ApiError> handleBusinessRule(BusinessRuleException ex, HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage(), request);
    }

    /** Another request changed the same data, and the retry failed too. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<ApiError> handleConcurrency(ConcurrencyFailureException ex, HttpServletRequest request) {
        log.warn("Concurrent update on {}: {}", request.getRequestURI(), ex.getMessage());
        return error(HttpStatus.CONFLICT, "The data was changed by another request, please try again", request);
    }

    /** A database constraint failed, for example two requests created the same SKU at once. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Database constraint violation on {}: {}", request.getRequestURI(), ex.getMessage());
        return error(HttpStatus.CONFLICT, "The request conflicts with existing data", request);
    }

    /** The background upload queue is full. */
    @ExceptionHandler(TaskRejectedException.class)
    ResponseEntity<ApiError> handleBusy(TaskRejectedException ex, HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Too many uploads in progress, try again later", request);
    }

    /** For example ?sort=unknownField */
    @ExceptionHandler(PropertyReferenceException.class)
    ResponseEntity<ApiError> handleUnknownSortField(PropertyReferenceException ex, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Unknown sort field: " + ex.getPropertyName(), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error on {}", request.getRequestURI(), ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", request);
    }

    /** @Valid failed: report every invalid field. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ApiError.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(field -> new ApiError.FieldError(field.getField(), field.getDefaultMessage()))
                .toList();
        ApiError body = body(status, "Validation failed", path(request), fieldErrors);
        return ResponseEntity.status(status).headers(headers).body(body);
    }

    /** All other Spring web errors pass through here. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object ignored, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String message = status.is5xxServerError() ? "Unexpected error" : clientMessage(status);
        return ResponseEntity.status(status).headers(headers)
                .body(body(status, message, path(request), List.of()));
    }

    private String clientMessage(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Malformed request: check the JSON body and parameter types";
            case 404 -> "No such endpoint";
            case 405 -> "HTTP method not allowed for this URL";
            case 413 -> "File is too large (limit 2 MB)";
            case 415 -> "Unsupported content type";
            default -> "Request could not be processed";
        };
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(body(status, message, request.getRequestURI(), List.of()));
    }

    private ApiError body(HttpStatusCode status, String message, String path, List<ApiError.FieldError> fieldErrors) {
        String reason = HttpStatus.valueOf(status.value()).getReasonPhrase();
        return new ApiError(Instant.now(), status.value(), reason, message, path, fieldErrors);
    }

    private String path(WebRequest request) {
        return ((ServletWebRequest) request).getRequest().getRequestURI();
    }
}
