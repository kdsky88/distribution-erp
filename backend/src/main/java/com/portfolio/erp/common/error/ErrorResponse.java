package com.portfolio.erp.common.error;

import java.util.List;

/** 04 계약 §0 에러 형식. fieldErrors는 VALIDATION_ERROR일 때만 (null이면 직렬화 생략). */
public record ErrorResponse(int status, String code, String message, List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) {}

    public static ErrorResponse of(ErrorCode code, String message) {
        return new ErrorResponse(code.getStatus().value(), code.name(), message, null);
    }

    public static ErrorResponse of(ErrorCode code) {
        return of(code, code.getDefaultMessage());
    }
}
