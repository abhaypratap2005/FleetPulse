package com.ord.ordsystem.api;

import com.ord.ordsystem.api.ApiModels.ErrorResponse;
import com.ord.ordsystem.api.ApiModels.FieldError;
import com.ord.ordsystem.service.DomainException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ErrorResponse> domain(DomainException ex, HttpServletRequest request) {
        return response(ex.getStatus(), ex.getCode(), ex.getMessage(), request, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldError(e.getField(), e.getDefaultMessage()))
                .collect(Collectors.toList());
        String message = fieldErrors.stream()
                .map(fe -> fe.field() + ": " + fe.message())
                .collect(Collectors.joining(", "));
        return response(422, "VALIDATION_ERROR", message, request, fieldErrors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ErrorResponse> constraint(ConstraintViolationException ex, HttpServletRequest request) {
        return response(422, "VALIDATION_ERROR", ex.getMessage(), request, null);
    }

    private ResponseEntity<ErrorResponse> response(int status, String code, String message,
                                                    HttpServletRequest request,
                                                    List<FieldError> fieldErrors) {
        // Use request correlation ID header if present (set by gateway); otherwise generate one
        String correlationId = request.getHeader("X-Correlation-Id");
        if (correlationId == null || correlationId.isBlank())
            correlationId = UUID.randomUUID().toString();

        return ResponseEntity.status(status).body(
                new ErrorResponse(OffsetDateTime.now(), status, code, message,
                        request.getRequestURI(), correlationId, fieldErrors));
    }
}
