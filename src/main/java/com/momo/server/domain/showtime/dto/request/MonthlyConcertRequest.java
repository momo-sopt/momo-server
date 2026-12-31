package com.momo.server.domain.showtime.dto.request;

import com.momo.server.domain.showtime.exception.InvalidYearMonthException;
import com.momo.server.domain.showtime.exception.MissingYearMonthException;
import java.time.YearMonth;

public record MonthlyConcertRequest(String yearMonth) {

    public YearMonth parseYearMonth() {
        if (yearMonth == null) {
            throw new MissingYearMonthException();
        }
        if (!yearMonth.matches("[0-9]{4}-(0[1-9]|1[0-2])")) {
            throw new InvalidYearMonthException();
        }
        return YearMonth.parse(yearMonth);
    }
}
