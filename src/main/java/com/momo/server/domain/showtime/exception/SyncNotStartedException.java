package com.momo.server.domain.showtime.exception;

import com.momo.server.domain.showtime.code.ShowtimeErrorCode;
import com.momo.server.global.exception.BusinessException;

public class SyncNotStartedException extends BusinessException {
    public SyncNotStartedException() {
        super(ShowtimeErrorCode.SYNC_NOT_STARTED);
    }
}
