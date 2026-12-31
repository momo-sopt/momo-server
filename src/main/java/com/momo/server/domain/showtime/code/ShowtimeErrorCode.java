package com.momo.server.domain.showtime.code;

import com.momo.server.global.code.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ShowtimeErrorCode implements ErrorCode {
    MISSING_YEAR_MONTH(HttpStatus.BAD_REQUEST, "조회할 연월을 입력해 주세요."),
    INVALID_YEAR_MONTH(HttpStatus.BAD_REQUEST, "연월은 YYYY-MM 형식으로 올바르게 입력해 주세요."),
    SYNC_NOT_STARTED(HttpStatus.SERVICE_UNAVAILABLE, "해당 월의 공연 정보 동기화가 아직 시작되지 않았습니다."),
    SYNC_IN_PROGRESS(HttpStatus.SERVICE_UNAVAILABLE, "해당 월의 공연 정보를 동기화하고 있습니다."),
    SYNC_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "해당 월의 공연 정보를 동기화하지 못했습니다.");

    private final HttpStatus status;
    private final String message;
}
