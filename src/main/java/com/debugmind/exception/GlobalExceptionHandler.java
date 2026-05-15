package com.debugmind.exception;

import com.debugmind.dto.response.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.List;

/**
 * GlobalExceptionHandler — Centralized error handling for all controllers.
 *
 * Catches exceptions thrown anywhere in the application and converts them
 * into consistent JSON error responses that the frontend can handle.
 *
 * Without this, Spring Boot would return generic 500 HTML errors.
 * With this, every error returns a structured JSON object.
 *
 * @RestControllerAdvice = @ControllerAdvice + @ResponseBody
 * Applies to all @RestController classes automatically.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handle @Valid bean validation errors.
     * Triggered when a request body fails validation (@NotBlank, @Size, etc.)
     *
     * Returns: 400 Bad Request with list of field-level error messages
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationErrors(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        // Collect all field validation error messages
        List<String> errors = ex.getBindingResult()
            .getFieldErrors()
            .stream()
            .map(FieldError::getDefaultMessage)
            .toList();

        log.warn("Validation failed for {}: {}", request.getRequestURI(), errors);

        return ResponseEntity.badRequest().body(
            ApiErrorResponse.builder()
                .status(400)
                .error("Validation Failed")
                .message("Request validation failed")
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .validationErrors(errors)
                .build()
        );
    }

    /**
     * Handle file size exceeded errors.
     * Triggered when an uploaded file is larger than spring.servlet.multipart.max-file-size
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleFileSizeExceeded(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(
            ApiErrorResponse.builder()
                .status(413)
                .error("File Too Large")
                .message("File exceeds maximum allowed size of 10MB")
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .build()
        );
    }

    /**
     * Handle illegal argument errors (e.g., invalid file type).
     * These are deliberately thrown in service layer for bad inputs.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request
    ) {
        log.warn("Bad request at {}: {}", request.getRequestURI(), ex.getMessage());

        return ResponseEntity.badRequest().body(
            ApiErrorResponse.builder()
                .status(400)
                .error("Bad Request")
                .message(ex.getMessage())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .build()
        );
    }

    /**
     * Handle RuntimeExceptions thrown in services.
     * These include AI service failures, database errors, etc.
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiErrorResponse> handleRuntimeException(
            RuntimeException ex,
            HttpServletRequest request
    ) {
        log.error("Runtime error at {}: {}", request.getRequestURI(), ex.getMessage(), ex);

        // Don't expose internal error details to clients
        String message = ex.getMessage() != null && ex.getMessage().length() < 200
            ? ex.getMessage()
            : "An internal error occurred. Please try again.";

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
            ApiErrorResponse.builder()
                .status(500)
                .error("Internal Server Error")
                .message(message)
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .build()
        );
    }

    /**
     * Catch-all handler for any unhandled exceptions.
     * Prevents accidental information leakage.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGenericException(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unhandled exception at {}: {}", request.getRequestURI(), ex.getMessage(), ex);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
            ApiErrorResponse.builder()
                .status(500)
                .error("Internal Server Error")
                .message("Something went wrong. Our team has been notified.")
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .build()
        );
    }
}
