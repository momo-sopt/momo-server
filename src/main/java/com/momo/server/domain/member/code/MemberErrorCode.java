package com.momo.server.domain.member.code;

import com.momo.server.global.code.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MemberErrorCode implements ErrorCode {
    INVALID_NICKNAME(HttpStatus.BAD_REQUEST, "닉네임은 앞뒤 공백 없이 1~6자로 입력해 주세요.");

    private final HttpStatus status;
    private final String message;
}
