package com.momo.server.domain.showtime.service;

import com.momo.server.domain.showtime.dto.response.MonthlyConcertResponse;
import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MonthlyConcertService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final ShowtimeRepository showtimeRepository;

    @Transactional(readOnly = true)
    public MonthlyConcertResponse readConcerts(YearMonth month) {
        Instant start = month.atDay(1).atStartOfDay(SEOUL).toInstant();
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(SEOUL).toInstant();
        return MonthlyConcertResponse.of(showtimeRepository.findWithConcertInPeriod(start, end), SEOUL);
    }
}
