package com.donow.auth.exception;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) {
    }

    public static ApiErrorResponse of(int status, String error, String message, String path) {
        return of(status, error, message, path, List.of());
    }

    public static ApiErrorResponse of(int status, String error, String message, String path,
                                      List<FieldError> fieldErrors) {
        return new ApiErrorResponse(Instant.now().truncatedTo(ChronoUnit.SECONDS),
                status, error, message, path, fieldErrors);
    }
}
