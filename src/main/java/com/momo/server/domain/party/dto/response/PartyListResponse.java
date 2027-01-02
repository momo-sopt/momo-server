package com.momo.server.domain.party.dto.response;

import com.momo.server.domain.party.entity.GenderPolicy;
import com.momo.server.domain.party.entity.Party;
import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.entity.PartyStatus;
import com.momo.server.domain.party.repository.PartyRepository.PartyCount;
import com.momo.server.domain.showtime.dto.response.MonthlyConcertResponse;
import com.momo.server.domain.showtime.entity.Showtime;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

public record PartyListResponse(
        @Schema(description = "선택한 공연 회차") MonthlyConcertResponse.Item showtime,
        @Schema(description = "팟 만들기 버튼 상태") CreateAction createAction,
        @Schema(description = "본인이 혼자 모집 중인 팟. 없으면 null", nullable = true) PartyCard mySoloParty,
        @Schema(description = "정렬된 공개 팟 목록") List<PartyCard> items,
        @Schema(description = "현재 페이지 (1부터)", example = "1") int page,
        @Schema(description = "페이지 크기", example = "20") int size,
        @Schema(description = "다음 페이지 존재 여부") boolean hasNext,
        @Schema(description = "내 혼자 모집 중인 팟을 제외한 전체 목록이 비어 있지 않고 모두 만석인지 여부") boolean allFull
) {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public static PartyListResponse of(Showtime showtime, CreateAction createAction, PartyCard mySoloParty,
                                       List<PartyCard> items, int page, int size, boolean hasNext, boolean allFull) {
        return new PartyListResponse(MonthlyConcertResponse.Item.of(showtime, SEOUL), createAction,
                mySoloParty, items, page, size, hasNext, allFull);
    }

    public enum CreateAction { LOGIN, VERIFY, CREATE, BLOCKED }

    public enum JoinAction { LOGIN, VERIFY, JOIN, SWITCH, FULL, CLOSED, ALREADY_JOINED, BLOCKED }

    public record PartyCard(
            @Schema(description = "팟 ID", example = "42") Long partyId,
            @Schema(description = "이동 방향") PartyDirection direction,
            @Schema(description = "출발지") String origin,
            @Schema(description = "도착지") String destination,
            @Schema(description = "출발 예정 일시 (KST)") OffsetDateTime departureAt,
            @Schema(description = "현재 인원 (팟장 포함)") int currentCount,
            @Schema(description = "정원 (2~4명)") int capacity,
            @Schema(description = "성별 조건") GenderPolicy genderPolicy,
            @Schema(description = "모집글", nullable = true) String description,
            @Schema(description = "팟 상태") PartyStatus status,
            @Schema(description = "참여 마감 일시 (출발 10분 전)") OffsetDateTime joinClosesAt,
            @Schema(description = "참여 버튼 상태") JoinAction joinAction
    ) {
        public static PartyCard of(PartyCount row, JoinAction joinAction) {
            Party party = row.getParty();
            return new PartyCard(party.getId(), party.getDirection(), party.getOrigin(), party.getDestination(),
                    party.getDepartureAt().atZone(SEOUL).toOffsetDateTime(), Math.toIntExact(row.getCurrentCount()),
                    party.getCapacity(), party.getGenderPolicy(), party.getDescription(), party.getStatus(),
                    party.getDepartureAt().minusSeconds(600).atZone(SEOUL).toOffsetDateTime(), joinAction);
        }
    }
}