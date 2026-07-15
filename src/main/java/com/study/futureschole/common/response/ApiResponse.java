package com.study.futureschole.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.study.futureschole.common.exception.ErrorCode;

// 공통 응답 데이터
public record ApiResponse<T>(
        boolean success,
        String code,
        @JsonInclude(JsonInclude.Include.NON_NULL) String message,
        @JsonInclude(JsonInclude.Include.NON_NULL) T data   // 예외 발생 시, 해당 필드는 null 처리해서 응답에서 제외
) {
    private static final String SUCCESS_CODE = "SUCCESS";

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, SUCCESS_CODE, null, data);
    }

    public static <T> ApiResponse<T> fail(ErrorCode code, String message) {
        return new ApiResponse<>(false, code.name(), message, null);
    }
}
