package com.momo.server.domain.showtime.dto.response;

import com.momo.server.domain.concert.entity.Concert;
import com.momo.server.domain.showtime.entity.Showtime;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

public record MonthlyConcertResponse(
        @Schema(description = "시작 일시 순으로 정렬된 회차 목록. 회차가 없으면 빈 배열입니다.")
        List<Item> items
) {
    public static MonthlyConcertResponse of(List<Showtime> showtimes, ZoneId zone) {
        return new MonthlyConcertResponse(showtimes.stream().map(s -> Item.of(s, zone)).toList());
    }

    @Schema(name = "MonthlyConcertItem")
    public record Item(
            @Schema(description = "공연 ID", example = "31") Long concertId,
            @Schema(description = "공연명", example = "윈터 라이브 2027") String title,
            @Schema(description = "포스터 URL", example = "https://example.com/poster.jpg", nullable = true)
            String posterUrl,
            @Schema(description = "공연장", example = "KSPO DOME") String venue,
            @Schema(description = "팟 조회에 사용하는 회차 ID", example = "102") Long showtimeId,
            @Schema(description = "시작 일시", example = "2027-01-16T18:00:00+09:00") OffsetDateTime startsAt,
            @Schema(description = "종료 일시. 미정이면 null입니다.", example = "2027-01-16T20:00:00+09:00", nullable = true)
            OffsetDateTime endsAt,
            @Schema(description = "회차 취소 여부", example = "false") boolean canceled
    ) {
        private static Item of(Showtime showtime, ZoneId zone) {
            Concert concert = showtime.getConcert();
            return new Item(
                    concert.getId(), concert.getTitle(), concert.getPosterUrl(), concert.getVenue(),
                    showtime.getId(), showtime.getStartsAt().atZone(zone).toOffsetDateTime(),
                    showtime.getEndsAt() == null ? null : showtime.getEndsAt().atZone(zone).toOffsetDateTime(),
                    showtime.getCanceledAt() != null
            );
        }
    }
}
