package com.momo.server.domain.party.code;

import com.momo.server.global.code.SuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PartySuccessCode implements SuccessCode {
    PARTIES_FOUND("팟 목록을 조회했어요.");

    private final String message;
}