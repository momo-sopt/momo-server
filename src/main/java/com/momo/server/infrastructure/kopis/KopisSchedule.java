package com.momo.server.infrastructure.kopis;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class KopisSchedule {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu.MM.dd")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final String DAYS = "월화수목금토일";
    private static final String DAY = "[월화수목금토일]요일";
    private static final String TIME = "(?:[01]?\\d|2[0-3]):[0-5]\\d";
    private static final Pattern SLOT = Pattern.compile(
            "(" + DAY + "(?:~" + DAY + ")?|매일)\\((" + TIME + "(?:," + TIME + ")*)\\)");
    private static final Pattern RUNTIME = Pattern.compile("(?:(\\d{1,2})시간)?(?:(\\d{1,3})분)?");

    private KopisSchedule() {
    }

    static List<Instant> starts(YearMonth month, String from, String to, String guidance) {
        try {
            LocalDate start = LocalDate.parse(from, DATE);
            LocalDate end = LocalDate.parse(to, DATE);
            if (start.isBefore(month.atDay(1))) {
                start = month.atDay(1);
            }
            if (end.isAfter(month.atEndOfMonth())) {
                end = month.atEndOfMonth();
            }
            var starts = new TreeSet<Instant>();
            // 안내 문구 전체가 해석될 때만 반복 일정을 만든다. 공휴일이나 예외 날짜는 추측하지 않는다.
            for (String slot : guidance.replaceAll("\\s+", "").split("(?<=\\)),", -1)) {
                Matcher match = SLOT.matcher(slot);
                if (!match.matches()) {
                    return List.of();
                }
                for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
                    if (includes(match.group(1), date.getDayOfWeek().getValue() - 1)) {
                        for (String time : match.group(2).split(",")) {
                            LocalTime at = LocalTime.parse(time.length() == 4 ? "0" + time : time);
                            starts.add(date.atTime(at).atZone(SEOUL).toInstant());
                        }
                    }
                }
            }
            return List.copyOf(starts);
        } catch (DateTimeException invalidDate) {
            return List.of();
        }
    }

    private static boolean includes(String days, int day) {
        if (days.equals("매일")) {
            return true;
        }
        int first = DAYS.indexOf(days.charAt(0));
        int last = DAYS.indexOf(days.charAt(days.lastIndexOf('~') + 1));
        return first <= last ? first <= day && day <= last : day >= first || day <= last;
    }

    static Duration runtime(String text) {
        Matcher match = RUNTIME.matcher(text.replaceAll("\\s+", ""));
        if (!match.matches()) {
            return null;
        }
        int hours = match.group(1) == null ? 0 : Integer.parseInt(match.group(1));
        int minutes = match.group(2) == null ? 0 : Integer.parseInt(match.group(2));
        return hours + minutes == 0 ? null : Duration.ofMinutes(hours * 60L + minutes);
    }
}
