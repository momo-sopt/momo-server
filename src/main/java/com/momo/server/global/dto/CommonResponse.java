//CommonResponse.java
package com.momo.server.global.dto;

import com.momo.server.global.code.ErrorCode;
import com.momo.server.global.code.GlobalErrorCode;
import com.momo.server.global.code.SuccessCode;

public record CommonResponse<T>(
        int status,
        String code,
        String message,
        T data
) {

    public static <T> CommonResponse<T> success(SuccessCode successCode, T data) {
        return new CommonResponse<>(200, successCode.name(), successCode.getMessage(), data);
    }

    public static CommonResponse<Void> success(SuccessCode successCode) {
        return success(successCode, null);
    }

    public static CommonResponse<Void> error(ErrorCode errorCode) {
        return new CommonResponse<>(errorCode.getStatus().value(), errorCode.name(), errorCode.getMessage(), null);
    }

    public static CommonResponse<Void> validationError(String validationErrorMessage) {
        GlobalErrorCode errorCode = GlobalErrorCode.INVALID_INPUT;
        return new CommonResponse<>(errorCode.getStatus().value(), errorCode.name(), validationErrorMessage, null);
    }

    public static CommonResponse<Void> error(Exception e) {
        return error(GlobalErrorCode.INTERNAL_SERVER_ERROR);
    }
}
