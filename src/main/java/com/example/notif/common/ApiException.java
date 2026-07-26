package com.example.notif.common;

import org.springframework.http.HttpStatus;

/**
 * Base class for expected, client-facing failures.
 *
 * <p>Services throw these rather than {@code ResponseStatusException} so that the HTTP concern stays in
 * one place ({@link GlobalExceptionHandler}) and services remain independently testable.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    protected ApiException(HttpStatus status, String title, String message) {
        super(message);
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    /**
     * Requested resource does not exist, or exists but belongs to another tenant.
     *
     * <p>Cross-tenant access deliberately produces this rather than a 403: a 403 would confirm that the
     * identifier exists, leaking one tenant's data to another.
     */
    public static class NotFoundException extends ApiException {
        public NotFoundException(String message) {
            super(HttpStatus.NOT_FOUND, "Not Found", message);
        }

        public static NotFoundException of(String resource, Object id) {
            return new NotFoundException("%s '%s' was not found".formatted(resource, id));
        }
    }

    /** The request conflicts with existing state (duplicate slug, idempotency-key reuse, ...). */
    public static class ConflictException extends ApiException {
        public ConflictException(String message) {
            super(HttpStatus.CONFLICT, "Conflict", message);
        }
    }

    /** The request is well-formed but semantically invalid (limit above the global ceiling, ...). */
    public static class UnprocessableException extends ApiException {
        public UnprocessableException(String message) {
            super(HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable Entity", message);
        }
    }
}
