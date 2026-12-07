package com.portfolio.erp.common;

import org.springframework.http.HttpStatusCode;

public record ErrorResponse(int status, String code, String message) {

    public static ErrorResponse of(HttpStatusCode status, String message) {
        String code = switch (status.value()) {
            case 401 -> "UNAUTHORIZED";
            case 403 -> "FORBIDDEN";
            case 404 -> "NOT_FOUND";
            case 409 -> "CONFLICT";
            default -> status.is4xxClientError() ? "VALIDATION_ERROR" : "INTERNAL_ERROR";
        };
        return new ErrorResponse(status.value(), code, message);
    }
}
