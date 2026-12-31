package com.momo.server.domain.showtime.exception;

import com.momo.server.domain.showtime.code.ShowtimeErrorCode;
import com.momo.server.global.exception.BusinessException;

public class SyncFailedException extends BusinessException {
    public SyncFailedException() {
        super(ShowtimeErrorCode.SYNC_FAILED);
    }
}
