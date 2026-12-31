package com.momo.server.domain.member.exception;

import com.momo.server.domain.member.code.MemberErrorCode;
import com.momo.server.global.exception.BusinessException;

public class InvalidNicknameException extends BusinessException {

    public InvalidNicknameException() {
        super(MemberErrorCode.INVALID_NICKNAME);
    }
}
