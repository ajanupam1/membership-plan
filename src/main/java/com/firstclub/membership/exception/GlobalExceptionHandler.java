package com.firstclub.membership.exception;

import com.firstclub.membership.exception.*;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.stream.Collectors;

/**
 * Central error handling. Every error becomes an RFC 7807 {@link ProblemDetail} — there
 * are no bare 500s and no stack traces leaked to clients.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    private static final URI NOT_FOUND_TYPE = URI.create("urn:membership:not-found");
    private static final URI CONFLICT_TYPE = URI.create("urn:membership:conflict");
    private static final URI VALIDATION_TYPE = URI.create("urn:membership:validation");
    private static final URI INTERNAL_TYPE = URI.create("urn:membership:internal-error");

    @ExceptionHandler({UserNotFoundException.class, SubscriptionNotFoundException.class,
            PlanNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        pd.setTitle("Resource not found");
        pd.setType(NOT_FOUND_TYPE);
        return pd;
    }

    @ExceptionHandler({IllegalStateTransitionException.class,
            DuplicateActiveSubscriptionException.class})
    public ProblemDetail handleConflict(RuntimeException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        pd.setTitle("Conflict");
        pd.setType(CONFLICT_TYPE);
        return pd;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleBeanValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                detail.isEmpty() ? "Validation failed" : detail);
        pd.setTitle("Validation failed");
        pd.setType(VALIDATION_TYPE);
        return pd;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        pd.setTitle("Validation failed");
        pd.setType(VALIDATION_TYPE);
        return pd;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Malformed or unreadable request body");
        pd.setTitle("Bad request");
        pd.setType(VALIDATION_TYPE);
        return pd;
    }

    /** Catch-all: still a structured ProblemDetail, never a stack trace. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.");
        pd.setTitle("Internal server error");
        pd.setType(INTERNAL_TYPE);
        return pd;
    }
}
