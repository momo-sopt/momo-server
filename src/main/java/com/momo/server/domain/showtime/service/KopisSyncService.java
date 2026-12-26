package com.momo.server.domain.showtime.service;

import com.momo.server.domain.showtime.repository.ConcertSyncRepository;
import com.momo.server.infrastructure.kopis.KopisClient;
import com.momo.server.infrastructure.kopis.KopisConcert;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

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
        YearMonth current = YearMonth.now(ZoneId.of("Asia/Seoul"));
        var months = targetMonth.isBlank()
                ? List.of(current, current.plusMonths(1))
                : List.of(YearMonth.parse(targetMonth));
        for (YearMonth month : months) {
            try {
                syncMonth(month);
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
