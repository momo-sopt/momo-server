package com.momo.server.domain.party.code;

import com.momo.server.global.code.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PartyErrorCode implements ErrorCode {
    SHOWTIME_NOT_FOUND(HttpStatus.NOT_FOUND, "공연 회차를 찾을 수 없어요."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다.");

    private final HttpStatus status;
    private final String message;
}