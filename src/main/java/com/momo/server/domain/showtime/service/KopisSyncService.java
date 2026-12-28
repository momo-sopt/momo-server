package com.momo.server.domain.showtime.service;

import com.momo.server.domain.showtime.repository.ConcertSyncRepository;
import com.momo.server.infrastructure.kopis.KopisClient;
import com.momo.server.infrastructure.kopis.KopisConcert;
import com.momo.server.infrastructure.kopis.KopisDataException;
import java.sql.SQLException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

@Slf4j
@Service
@RequiredArgsConstructor
@EnableScheduling
@ConditionalOnProperty(name = "KOPIS_API_KEY")
@ConditionalOnProperty(name = "kopis.sync.enabled", havingValue = "true", matchIfMissing = true)
@Import({KopisClient.class, ConcertSyncRepository.class})
public class KopisSyncService {

    private final KopisClient client;
    private final ConcertSyncRepository repository;

    @Value("${kopis.sync.month:}")
    private String targetMonth = "";

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.DAYS)
    public void sync() {
        if (!targetMonth.isBlank() && !targetMonth.matches("[0-9]{4}-(0[1-9]|1[0-2])")) {
            log.error("KOPIS_SYNC_MONTH 설정 오류, YYYY-MM 형식의 유효한 연월을 입력하세요.");
            return;
        }
        YearMonth current = YearMonth.now(ZoneId.of("Asia/Seoul"));
        var months = targetMonth.isBlank()
                ? List.of(current, current.plusMonths(1))
                : List.of(YearMonth.parse(targetMonth));
        for (YearMonth month : months) {
            try {
                syncMonth(month);
            } catch (KopisDataException e) {
                log.error("KOPIS {} 데이터 오류로 해당 월 저장 생략, {}", month, e.getMessage());
            } catch (DataAccessException | TransactionException e) {
                Throwable cause = e.getMostSpecificCause();
                log.error("KOPIS {} DB 저장 실패, {} (SQLState {})", month, e.getClass().getSimpleName(),
                        cause instanceof SQLException sql ? sql.getSQLState() : "없음");
                return;
            } catch (IllegalStateException e) {
                log.error("KOPIS {} 동기화 실패, {}", month, e.getMessage());
                return;
            }
        }
    }

    public void syncMonth(YearMonth month) {
        List<KopisConcert> concerts = client.fetchMonth(month);
        repository.upsertAll(concerts);
        int showtimes = concerts.stream().mapToInt(c -> c.starts().size()).sum();
        log.info("KOPIS {} 동기화 완료, 공연 {}건, 회차 {}건", month, concerts.size(), showtimes);
    }
}
