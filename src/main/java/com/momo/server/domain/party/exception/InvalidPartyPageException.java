package com.momo.server.domain.party.exception;

import com.momo.server.global.code.GlobalErrorCode;
import com.momo.server.global.exception.BusinessException;

public class InvalidPartyPageException extends BusinessException {
    public InvalidPartyPageException() {
        super(GlobalErrorCode.INVALID_PAGE);
    }
}