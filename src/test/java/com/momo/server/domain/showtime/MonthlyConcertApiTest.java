package com.momo.server.domain.showtime;

import com.momo.server.domain.concert.entity.Concert;
import com.momo.server.domain.showtime.controller.MonthlyConcertController;
import com.momo.server.domain.showtime.entity.Showtime;
import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import com.momo.server.domain.showtime.repository.ConcertSyncStatusRepository;
import com.momo.server.domain.showtime.entity.ConcertSyncStatus;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import com.momo.server.domain.showtime.service.MonthlyConcertService;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.CannotCreateTransactionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(MonthlyConcertController.class)
@Import(MonthlyConcertService.class)
class MonthlyConcertApiTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ShowtimeRepository showtimes;

    @MockitoBean
    private ConcertSyncStatusRepository syncStatuses;

    @BeforeEach
    void syncedByDefault() {
        var status = org.mockito.Mockito.mock(ConcertSyncStatus.class);
        when(status.getLastSuccessAt()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
        when(syncStatuses.findById(any())).thenReturn(Optional.of(status));
    }

    @Test
    void distinguishesFirstSyncStates() throws Exception {
        when(syncStatuses.findById("2027-01")).thenReturn(Optional.empty());
        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("SYNC_NOT_STARTED"));
        var state = org.mockito.Mockito.mock(ConcertSyncStatus.class);
        when(syncStatuses.findById("2027-01")).thenReturn(Optional.of(state));
        when(state.getStatus()).thenReturn("IN_PROGRESS");
        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("SYNC_IN_PROGRESS"));
        when(state.getStatus()).thenReturn("FAILED");
        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("SYNC_FAILED"));
        verifyNoInteractions(showtimes);
    }

    @Test
    void servesPreviousSuccessfulDataDuringSyncAndAfterFailure() throws Exception {
        var state = org.mockito.Mockito.mock(ConcertSyncStatus.class);
        when(state.getLastSuccessAt()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
        when(syncStatuses.findById("2027-01")).thenReturn(Optional.of(state));
        Instant start = Instant.parse("2026-12-31T15:00:00Z");
        Instant end = Instant.parse("2027-01-31T15:00:00Z");
        Concert concert = new Concert("겨울 공연", "올림픽홀", null, "internal");
        when(showtimes.findWithConcertInPeriod(start, end))
                .thenReturn(List.of(new Showtime(concert, start, start.plusSeconds(3600))));
        for (String stateName : List.of("IN_PROGRESS", "FAILED")) {
            when(state.getStatus()).thenReturn(stateName);
            mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("CONCERTS_FOUND"))
                    .andExpect(jsonPath("$.data.items.length()").value(1))
                    .andExpect(jsonPath("$.data.items[0].title").value("겨울 공연"))
                    .andExpect(jsonPath("$.data.items[0].startsAt").value("2027-01-01T00:00:00+09:00"));
        }
    }
    @Test
    void readsTheWholeLeapMonthInKoreaTime() throws Exception {
        Instant start = Instant.parse("2028-01-31T15:00:00Z");
        Instant end = Instant.parse("2028-02-29T15:00:00Z");
        Concert concert = new Concert("겨울 공연", "올림픽홀", null, "internal");
        when(showtimes.findWithConcertInPeriod(start, end))
                .thenReturn(List.of(new Showtime(concert, start, start.plusSeconds(3600))));

        mvc.perform(get("/v1/concerts").param("yearMonth", "2028-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.code").value("CONCERTS_FOUND"))
                .andExpect(jsonPath("$.message").value("월별 공연과 회차 조회에 성공했습니다."))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("겨울 공연"))
                .andExpect(jsonPath("$.data.items[0].venue").value("올림픽홀"))
                .andExpect(jsonPath("$.data.items[0].posterUrl").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].startsAt").value("2028-02-01T00:00:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].endsAt").value("2028-02-01T01:00:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].canceled").value(false))
                .andExpect(jsonPath("$.data.items[0].sourceKey").doesNotExist());
    }

    @Test
    void returnsAnEmptyArrayForAMonthWithoutShowtimes() throws Exception {
        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test
    void rejectsYearMonthProvidedOnlyInHeader() throws Exception {
        mvc.perform(get("/v1/concerts").header("yearMonth", "2027-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_YEAR_MONTH"));
        verifyNoInteractions(showtimes);
    }

    @Test
    void rejectsInvalidYearMonthQueryEvenWithValidHeader() throws Exception {
        mvc.perform(get("/v1/concerts").queryParam("yearMonth", "2027-13").header("yearMonth", "2027-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_YEAR_MONTH"));
        verifyNoInteractions(showtimes);
    }

    @Test
    void rejectsMissingYearMonth() throws Exception {
        mvc.perform(get("/v1/concerts"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("MISSING_YEAR_MONTH"))
                .andExpect(jsonPath("$.message").value("조회할 연월을 입력해 주세요."))
                .andExpect(jsonPath("$.data").value(nullValue()));
        verifyNoInteractions(showtimes);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "202701", "2027-1", "2027-00", "2027-13", "2027-01-01", "+10000-01"})
    void rejectsInvalidYearMonth(String yearMonth) throws Exception {
        mvc.perform(get("/v1/concerts").param("yearMonth", yearMonth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("INVALID_YEAR_MONTH"))
                .andExpect(jsonPath("$.message").value("연월은 YYYY-MM 형식으로 올바르게 입력해 주세요."))
                .andExpect(jsonPath("$.data").value(nullValue()));
        verifyNoInteractions(showtimes);
    }

    @ParameterizedTest
    @ValueSource(classes = {CannotCreateTransactionException.class, DataAccessResourceFailureException.class,
            TransientDataAccessResourceException.class, QueryTimeoutException.class})
    void reportsDatabaseFailuresAsUnavailable(Class<? extends RuntimeException> failure) throws Exception {
        when(showtimes.findWithConcertInPeriod(any(), any())).thenThrow(failure);
        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("일시적으로 서비스를 이용할 수 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsDatabaseCauseAndStackWithoutExposingMessages(CapturedOutput output) throws Exception {
        var cause = new SQLException("private-connection-details", "08006");
        cause.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("DatabaseDriver", "connect", "DatabaseDriver.java", 42)
        });
        var failure = new DataAccessResourceFailureException("private-query-details", cause);
        when(showtimes.findWithConcertInPeriod(any(), any())).thenThrow(failure);

        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("일시적으로 서비스를 이용할 수 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));

        assertThat(output.getAll())
                .contains("DataAccessResourceFailureException", "java.sql.SQLException", "SQLState=08006",
                        "at DatabaseDriver.connect(DatabaseDriver.java:42)")
                .doesNotContain("private-connection-details", "private-query-details");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void hidesConstraintViolationDetailsWithoutTreatingThemAsAnOutage(CapturedOutput output) throws Exception {
        var cause = new SQLException("duplicate-private-value", "23505");
        when(showtimes.findWithConcertInPeriod(any(), any()))
                .thenThrow(new DataIntegrityViolationException("private-query", cause));

        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.data").value(nullValue()));

        assertThat(output.getAll()).contains("DataIntegrityViolationException", "SQLState=23505")
                .doesNotContain("private-query", "duplicate-private-value");
    }

    @Test
    void hidesUnexpectedFailureDetails() throws Exception {
        when(showtimes.findWithConcertInPeriod(any(), any())).thenThrow(new IllegalStateException("internal"));
        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("오류가 발생했습니다. 다시 시도해 주세요."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }
    @ParameterizedTest
    @ValueSource(strings = {"57P01", "57P02", "57P03", "23505", "58000"})
    void classifiesJpaDatabaseFailuresBySqlState(String sqlState) throws Exception {
        var cause = new SQLException("private-value", sqlState);
        var hibernateFailure = new org.hibernate.exception.GenericJDBCException("private-query", cause);
        var failure = new org.springframework.orm.jpa.vendor.HibernateJpaDialect().translateExceptionIfPossible(hibernateFailure);
        assertThat(failure).isInstanceOf(org.springframework.orm.jpa.JpaSystemException.class);
        when(showtimes.findWithConcertInPeriod(any(), any())).thenThrow(failure);
        boolean unavailable = sqlState.startsWith("57P");
        mvc.perform(get("/v1/concerts").param("yearMonth", "2027-01"))
                .andExpect(status().is(unavailable ? 503 : 500))
                .andExpect(jsonPath("$.code").value(unavailable ? "SERVICE_UNAVAILABLE" : "INTERNAL_SERVER_ERROR"));
    }
}
