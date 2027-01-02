package com.momo.server.domain.party.exception;

import com.momo.server.global.code.GlobalErrorCode;
import com.momo.server.global.exception.BusinessException;

public class InvalidPartyQueryException extends BusinessException {
    public InvalidPartyQueryException() {
        super(GlobalErrorCode.INVALID_INPUT);
    }
}