package com.momo.server.domain.party.exception;

import com.momo.server.global.code.GlobalErrorCode;
import com.momo.server.global.exception.BusinessException;

public class InvalidPartyPageSizeException extends BusinessException {
    public InvalidPartyPageSizeException() {
        super(GlobalErrorCode.INVALID_PAGE_SIZE);
    }
}