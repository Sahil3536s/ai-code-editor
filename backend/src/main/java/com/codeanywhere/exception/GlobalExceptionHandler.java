package com.codeanywhere.exception;

import com.codeanywhere.dto.AiResponse;
import com.codeanywhere.dto.ApiError;
import com.codeanywhere.dto.ExecutionResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ExecutionValidationException.class)
    public ResponseEntity<ExecutionResponse> handleExecutionValidation(ExecutionValidationException ex) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ExecutionResponse.error(ex.getErrorType(), ex.getMessage(), null));
    }

    @ExceptionHandler(ExecutionQueueFullException.class)
    public ResponseEntity<ExecutionResponse> handleQueueFull(ExecutionQueueFullException ex) {
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .body(ExecutionResponse.error("QUEUE_FULL", ex.getMessage(), null));
    }

    @ExceptionHandler({DockerUnavailableException.class, PistonUnavailableException.class})
    public ResponseEntity<ExecutionResponse> handleExecutionBackendUnavailable(RuntimeException ex) {
        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ExecutionResponse.error("DOCKER_UNAVAILABLE", ex.getMessage(), true));
    }

    @ExceptionHandler(ExecutionTimeoutException.class)
    public ResponseEntity<ExecutionResponse> handleExecutionTimeout(ExecutionTimeoutException ex) {
        return ResponseEntity
                .status(HttpStatus.GATEWAY_TIMEOUT)
                .body(ExecutionResponse.error("TIMEOUT", ex.getMessage(), null));
    }

    @ExceptionHandler(AiServiceException.class)
    public ResponseEntity<AiResponse> handleAiServiceError(AiServiceException ex) {
        return ResponseEntity
                .status(ex.getStatus())
                .body(AiResponse.fail(null, ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleBadJson(HttpMessageNotReadableException ex, HttpServletRequest req) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiError.of(400, "INVALID_REQUEST", "Malformed JSON request body.", req.getRequestURI()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .orElse("Invalid request payload.");
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiError.of(400, "INVALID_REQUEST", message, req.getRequestURI()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoResourceFoundException ex, HttpServletRequest req) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ApiError.of(404, "NOT_FOUND", "Not found. See GET / for available routes.", req.getRequestURI()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ExecutionResponse> handleUnhandled(Exception ex) {
        log.error("Unhandled server error", ex);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ExecutionResponse.error("INTERNAL_ERROR", "Internal server error.", null));
    }
}
