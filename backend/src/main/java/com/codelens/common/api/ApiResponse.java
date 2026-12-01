package com.codelens.common.api;

import java.time.Instant;
import java.util.List;

/**
 * Envelope used by every endpoint, so clients handle success and failure the
 * same way everywhere.
 */
public record ApiResponse<T>(boolean success, T data, ApiErrorBody error, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, Instant.now());
    }

    public static ApiResponse<Void> failure(String code, String message) {
        return failure(code, message, List.of());
    }

    public static ApiResponse<Void> failure(String code, String message, List<FieldViolation> details) {
        return new ApiResponse<>(false, null, new ApiErrorBody(code, message, details), Instant.now());
    }

    public record ApiErrorBody(String code, String message, List<FieldViolation> details) {
    }

    public record FieldViolation(String field, String message) {
    }
}
