package com.momo.server.domain.showtime.exception;

import com.momo.server.domain.showtime.code.ShowtimeErrorCode;
import com.momo.server.global.exception.BusinessException;

public class MissingYearMonthException extends BusinessException {

    public MissingYearMonthException() {
        super(ShowtimeErrorCode.MISSING_YEAR_MONTH);
    }
}
