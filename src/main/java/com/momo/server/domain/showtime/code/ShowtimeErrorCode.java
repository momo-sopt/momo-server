package com.momo.server.domain.showtime.code;

import com.momo.server.global.code.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ShowtimeErrorCode implements ErrorCode {
    MISSING_YEAR_MONTH(HttpStatus.BAD_REQUEST, "조회할 연월을 입력해 주세요."),
    INVALID_YEAR_MONTH(HttpStatus.BAD_REQUEST, "연월은 YYYY-MM 형식으로 올바르게 입력해 주세요.");

    private final HttpStatus status;
    private final String message;
}
