package com.momo.server.domain.party.exception;

import com.momo.server.domain.party.code.PartyErrorCode;
import com.momo.server.global.exception.BusinessException;

public class UnauthorizedPartyRequestException extends BusinessException {
    public UnauthorizedPartyRequestException() {
        super(PartyErrorCode.UNAUTHORIZED);
    }
}