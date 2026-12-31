package com.momo.server.infrastructure.kopis;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class KopisScheduleTest {

    private static final YearMonth JANUARY = YearMonth.of(2027, 1);

    @Test
    void clipsTheRangeToTheRequestedMonthAndDeduplicatesTimes() {
        assertThat(KopisSchedule.starts(JANUARY, "2026.12.31", "2027.01.03",
                "목요일 ~ 토요일(19:00, 9:30), 금요일(19:00), 일요일(16:00)"))
                .containsExactly(
                        Instant.parse("2027-01-01T00:30:00Z"), Instant.parse("2027-01-01T10:00:00Z"),
                        Instant.parse("2027-01-02T00:30:00Z"), Instant.parse("2027-01-02T10:00:00Z"),
                        Instant.parse("2027-01-03T07:00:00Z"));
    }

    @Test
    void includesLeapDayAndExcludesNextMonth() {
        assertThat(KopisSchedule.starts(YearMonth.of(2028, 2), "2028.02.29", "2028.03.01", "매일(00:00)"))
                .containsExactly(Instant.parse("2028-02-28T15:00:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "미정", "토요일(19:00)", "금요일(25:00)", "금요일(17:00), 공휴일(16:00)"})
    void doesNotGuessUnconfirmedShowtimes(String guidance) {
        assertThat(KopisSchedule.starts(JANUARY, "2027.01.01", "2027.01.01", guidance)).isEmpty();
    }

    @Test
    void leavesUnknownOrNonPositiveRuntimeUnset() {
        assertThat(KopisSchedule.runtime("1시간 30분")).isEqualTo(Duration.ofMinutes(90));
        assertThat(KopisSchedule.runtime("120분")).isEqualTo(Duration.ofHours(2));
        assertThat(KopisSchedule.runtime("2시간")).isEqualTo(Duration.ofHours(2));
        assertThat(KopisSchedule.runtime("미정")).isNull();
        assertThat(KopisSchedule.runtime("0분")).isNull();
    }
}
