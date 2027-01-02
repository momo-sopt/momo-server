package com.momo.server.domain.showtime.service;

import com.momo.server.domain.showtime.dto.response.MonthlyConcertResponse;
import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import com.momo.server.domain.showtime.repository.ConcertSyncStatusRepository;
import com.momo.server.domain.showtime.exception.SyncNotStartedException;
import com.momo.server.domain.showtime.exception.SyncInProgressException;
import com.momo.server.domain.showtime.exception.SyncFailedException;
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
    private final ConcertSyncStatusRepository syncStatuses;

    @Transactional(readOnly = true)
    public MonthlyConcertResponse readConcerts(YearMonth month) {
        var sync = syncStatuses.findById(month.toString()).orElseThrow(SyncNotStartedException::new);
        if (sync.getLastSuccessAt() == null) {
            if ("FAILED".equals(sync.getStatus())) {
                throw new SyncFailedException();
            }
            throw new SyncInProgressException();
        }
        Instant start = month.atDay(1).atStartOfDay(SEOUL).toInstant();
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(SEOUL).toInstant();
        return MonthlyConcertResponse.of(showtimeRepository.findWithConcertInPeriod(start, end), SEOUL);
    }
}
