package com.momo.server.domain.showtime.exception;

import com.momo.server.domain.showtime.code.ShowtimeErrorCode;
import com.momo.server.global.exception.BusinessException;

public class SyncInProgressException extends BusinessException {
    public SyncInProgressException() {
        super(ShowtimeErrorCode.SYNC_IN_PROGRESS);
    }
}
