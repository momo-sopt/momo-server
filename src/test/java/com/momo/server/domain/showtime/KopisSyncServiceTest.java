package com.momo.server.domain.showtime;

import com.momo.server.domain.showtime.repository.ConcertSyncRepository;
import com.momo.server.domain.showtime.service.KopisSyncService;
import com.momo.server.global.config.SchedulingConfig;
import com.momo.server.infrastructure.kopis.KopisClient;
import com.momo.server.infrastructure.kopis.KopisDataException;
import com.momo.server.infrastructure.kopis.KopisMonth;
import java.sql.SQLException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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

    @BeforeEach
    void setUp() {
        when(client.fetchMonth(any())).thenReturn(new KopisMonth(List.of(), Map.of()));
    }

    @Test
    void keepsSchedulingEnabledWhenKopisSyncIsDisabled() {
        new ApplicationContextRunner()
                .withUserConfiguration(SchedulingConfig.class, KopisSyncService.class)
                .withPropertyValues("KOPIS_API_KEY=example", "kopis.sync.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(KopisSyncService.class)
                        .hasSingleBean(ScheduledAnnotationBeanPostProcessor.class));
    }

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
        verify(repository).markInProgress(any());
        verify(repository).markFailed(any());
    }

    @Test
    void skipsOnlyTheMonthWithInvalidData() {
        when(client.fetchMonth(any())).thenThrow(new KopisDataException("KOPIS 상세 공연 ID 불일치"))
                .thenReturn(new KopisMonth(List.of(), Map.of()));

        service.sync();

        var months = ArgumentCaptor.forClass(YearMonth.class);
        verify(client, times(2)).fetchMonth(months.capture());
        assertThat(months.getValue()).isEqualTo(months.getAllValues().getFirst().plusMonths(1));
        verify(repository).upsertAndFindMissing(eq(List.of()), any(), any());
    }

    @Test
    void reportsExclusionCountsEvenWhenAllConcertsAreSkipped(CapturedOutput output) {
        var month = YearMonth.of(2027, 1);
        when(client.fetchMonth(month)).thenReturn(new KopisMonth(List.of(), Map.of("지역 누락", 2, "공연장 누락", 1)));

        service.syncMonth(month);

        assertThat(output.getAll()).contains("2027-01 동기화 완료, 공연 0건, 회차 0건, 제외 공연 3건",
                "지역 누락=2", "공연장 누락=1");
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
        when(repository.upsertAndFindMissing(any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("raw SQL", cause));

        service.sync();

        var month = ArgumentCaptor.forClass(YearMonth.class);
        verify(client).fetchMonth(month.capture());
        assertThat(output.getAll()).contains(month.getValue().toString(), "DataAccessResourceFailureException", "08006")
                .doesNotContain("private connection details", "raw SQL", "동기화 완료", "기존 회차 누락");
    }
}
