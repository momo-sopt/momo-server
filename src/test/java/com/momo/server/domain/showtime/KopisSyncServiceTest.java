package com.momo.server.domain.showtime;

import com.momo.server.domain.showtime.repository.ConcertSyncRepository;
import com.momo.server.domain.showtime.service.KopisSyncService;
import com.momo.server.infrastructure.kopis.KopisClient;
import com.momo.server.infrastructure.kopis.KopisDataException;
import java.sql.SQLException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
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

    @Test
    void skipsOnlyTheMonthWithInvalidData() {
        when(client.fetchMonth(any())).thenThrow(new KopisDataException("KOPIS 상세 공연 ID 불일치"))
                .thenReturn(List.of());

        service.sync();

        var months = ArgumentCaptor.forClass(YearMonth.class);
        verify(client, times(2)).fetchMonth(months.capture());
        assertThat(months.getValue()).isEqualTo(months.getAllValues().getFirst().plusMonths(1));
        verify(repository).upsertAll(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"202701", "2027-13", "+10000-01", "invalid-secret"})
    void reportsInvalidMonthWithoutCallingProvider(String value, CapturedOutput output) {
        ReflectionTestUtils.setField(service, "targetMonth", value);

        service.sync();

        verifyNoInteractions(client, repository);
        assertThat(output.getAll()).contains("KOPIS_SYNC_MONTH", "YYYY-MM").doesNotContain(value);
    }

    @Test
    void syncsOnlyConfiguredMonth() {
        ReflectionTestUtils.setField(service, "targetMonth", "2027-01");

        service.sync();

        verify(client).fetchMonth(YearMonth.of(2027, 1));
    }

    @Test
    void stopsAfterDatabaseFailureAndReportsMonthWithoutDatabaseDetails(CapturedOutput output) {
        var cause = new SQLException("private connection details", "08006");
        doThrow(new DataAccessResourceFailureException("raw SQL", cause)).when(repository).upsertAll(any());

        service.sync();

        var month = ArgumentCaptor.forClass(YearMonth.class);
        verify(client).fetchMonth(month.capture());
        assertThat(output.getAll()).contains(month.getValue().toString(), "DataAccessResourceFailureException", "08006")
                .doesNotContain("private connection details", "raw SQL");
    }
}
