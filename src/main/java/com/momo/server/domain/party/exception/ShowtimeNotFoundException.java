package com.momo.server.domain.party.exception;

import com.momo.server.domain.party.code.PartyErrorCode;
import com.momo.server.global.exception.BusinessException;

public class ShowtimeNotFoundException extends BusinessException {
    public ShowtimeNotFoundException() {
        super(PartyErrorCode.SHOWTIME_NOT_FOUND);
    }
}