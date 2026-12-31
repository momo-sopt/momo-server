package com.momo.server.domain.showtime.exception;

import com.momo.server.domain.showtime.code.ShowtimeErrorCode;
import com.momo.server.global.exception.BusinessException;

public class InvalidYearMonthException extends BusinessException {

    public InvalidYearMonthException() {
        super(ShowtimeErrorCode.INVALID_YEAR_MONTH);
    }
}
