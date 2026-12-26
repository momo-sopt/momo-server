package com.momo.server.domain.showtime;

import com.momo.server.domain.showtime.repository.ConcertSyncRepository;
import com.momo.server.domain.showtime.service.KopisSyncService;
import com.momo.server.infrastructure.kopis.KopisClient;
import java.time.YearMonth;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KopisSyncServiceTest {

    private final KopisClient client = mock(KopisClient.class);
    private final ConcertSyncRepository repository = mock(ConcertSyncRepository.class);
    private final KopisSyncService service = new KopisSyncService(client, repository);

    @Test
    void syncsThisAndNextMonthInSeoul() {
        ZoneId seoul = ZoneId.of("Asia/Seoul");
        YearMonth before = YearMonth.now(seoul);

        service.sync();

        var months = ArgumentCaptor.forClass(YearMonth.class);
        verify(client, times(2)).fetchMonth(months.capture());
        YearMonth first = months.getAllValues().getFirst();
        assertThat(first).isIn(before, YearMonth.now(seoul));
        assertThat(months.getAllValues()).containsExactly(first, first.plusMonths(1));
    }

    @Test
    void abortsWithoutWritingWhenTheProviderRejectsTheKey() {
        when(client.fetchMonth(any())).thenThrow(new IllegalStateException("KOPIS 인증키 오류"));

        service.sync();

        verify(client).fetchMonth(any());
        verifyNoInteractions(repository);
    }
}
