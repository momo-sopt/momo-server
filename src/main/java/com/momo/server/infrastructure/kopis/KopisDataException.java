package com.momo.server.infrastructure.kopis;

/** 해당 월의 수집 결과만 폐기하고 다음 달을 계속 처리할 수 있는 오류. */
public class KopisDataException extends IllegalStateException {

    public KopisDataException(String message) {
        super(message);
    }
}
