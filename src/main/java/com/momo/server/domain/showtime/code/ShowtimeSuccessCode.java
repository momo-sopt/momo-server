package com.momo.server.domain.showtime.code;

import com.momo.server.global.code.SuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ShowtimeSuccessCode implements SuccessCode {
    CONCERTS_FOUND("월별 공연과 회차 조회에 성공했습니다.");

    private final String message;
}
