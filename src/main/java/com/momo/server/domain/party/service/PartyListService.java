package com.momo.server.domain.party.service;

import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.member.repository.MemberRepository;
import com.momo.server.domain.party.dto.request.PartyListRequest;
import com.momo.server.domain.party.dto.response.PartyListResponse;
import com.momo.server.domain.party.dto.response.PartyListResponse.CreateAction;
import com.momo.server.domain.party.dto.response.PartyListResponse.JoinAction;
import com.momo.server.domain.party.dto.response.PartyListResponse.PartyCard;
import com.momo.server.domain.party.entity.GenderPolicy;
import com.momo.server.domain.party.entity.Party;
import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.entity.PartyStatus;
import com.momo.server.domain.party.exception.UnauthorizedPartyRequestException;
import com.momo.server.domain.party.exception.ShowtimeNotFoundException;
import com.momo.server.domain.party.repository.PartyRepository;
import com.momo.server.domain.party.repository.PartyRepository.PartyCount;
import com.momo.server.domain.partymembership.entity.PartyMembership;
import com.momo.server.domain.partymembership.repository.PartyMembershipRepository;
import com.momo.server.domain.showtime.entity.Showtime;
import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PartyListService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final List<PartyStatus> ACTIVE_STATUSES = List.of(PartyStatus.RECRUITING, PartyStatus.CONFIRMED);

    private final ShowtimeRepository showtimeRepository;
    private final PartyRepository partyRepository;
    private final PartyMembershipRepository membershipRepository;
    private final MemberRepository memberRepository;

    // 페이지·현재 인원·전체 만석 여부가 서로 다른 시점의 데이터를 참조하지 않도록 같은 스냅샷에서 조회한다.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PartyListResponse readParties(PartyListRequest request, Long memberId) {
        Showtime showtime = showtimeRepository.findWithConcertById(request.showtimeId())
                .orElseThrow(ShowtimeNotFoundException::new);
        Member member = memberId == null ? null : memberRepository.findById(memberId)
                .orElseThrow(UnauthorizedPartyRequestException::new);
        if (showtime.getCanceledAt() != null) {
            return PartyListResponse.of(showtime, CreateAction.BLOCKED, null, List.of(),
                    request.page(), request.size(), false, false);
        }

        Instant now = Instant.now();
        Instant joinCutoff = now.plusSeconds(600);
        PartyMembership membership = member == null ? null : membershipRepository
                .findActiveForTrip(member.getId(), request.showtimeId(), request.direction(), ACTIVE_STATUSES)
                .orElse(null);
        Long myPartyId = membership == null ? null : membership.getParty().getId();
        PartyCard mySoloParty = findSoloParty(membership, now, joinCutoff);
        Long excludedPartyId = mySoloParty == null ? null : mySoloParty.partyId();

        Page<PartyCount> parties = partyRepository.findListRows(request.showtimeId(), request.direction(),
                ACTIVE_STATUSES, excludedPartyId, now, joinCutoff, PageRequest.of(request.page() - 1, request.size()));
        List<PartyCard> items = parties.getContent().stream()
                .map(row -> PartyCard.of(row, joinAction(row, member, myPartyId, now, joinCutoff)))
                .toList();
        boolean allFull = parties.getTotalElements() > 0 && !partyRepository.existsNonFullParty(
                request.showtimeId(), request.direction(), ACTIVE_STATUSES, excludedPartyId);

        return PartyListResponse.of(showtime, createAction(showtime, request.direction(), member, myPartyId, now),
                mySoloParty, items, request.page(), request.size(), parties.hasNext(), allFull);
    }

    private PartyCard findSoloParty(PartyMembership membership, Instant now, Instant joinCutoff) {
        if (membership == null || !membership.isHost()) {
            return null;
        }
        PartyCount row = partyRepository.findCountById(membership.getParty().getId()).orElse(null);
        if (row == null || row.getCurrentCount() != 1 || row.getParty().getStatus() != PartyStatus.RECRUITING
                || !isOpen(row.getParty(), now, joinCutoff)) {
            return null;
        }
        return PartyCard.of(row, JoinAction.ALREADY_JOINED);
    }

    private static CreateAction createAction(Showtime showtime, PartyDirection direction, Member member,
                                            Long myPartyId, Instant now) {
        if (myPartyId != null || (direction == PartyDirection.TO_VENUE && creationClosed(showtime, now))) {
            return CreateAction.BLOCKED;
        }
        if (member == null) {
            return CreateAction.LOGIN;
        }
        if (member.getVerifiedAt() == null) {
            return CreateAction.VERIFY;
        }
        return Boolean.TRUE.equals(member.getAdult()) ? CreateAction.CREATE : CreateAction.BLOCKED;
    }

    private static boolean creationClosed(Showtime showtime, Instant now) {
        ZonedDateTime start = showtime.getStartsAt().atZone(SEOUL);
        ZonedDateTime last = start.withSecond(0).withNano(0).minusMinutes(start.getMinute() % 5);
        if (!last.isBefore(start)) {
            last = last.minusMinutes(5);
        }
        return !last.toLocalDate().equals(start.toLocalDate()) || !now.isBefore(last.minusMinutes(10).toInstant());
    }

    private static JoinAction joinAction(PartyCount row, Member member, Long myPartyId, Instant now, Instant joinCutoff) {
        Party party = row.getParty();
        if (Objects.equals(party.getId(), myPartyId)) {
            return JoinAction.ALREADY_JOINED;
        }
        if (row.getCurrentCount() >= party.getCapacity()) {
            return JoinAction.FULL;
        }
        if (!isOpen(party, now, joinCutoff)) {
            return JoinAction.CLOSED;
        }
        if (member == null) {
            return JoinAction.LOGIN;
        }
        if (member.getVerifiedAt() == null) {
            return JoinAction.VERIFY;
        }
        if (!Boolean.TRUE.equals(member.getAdult()) || (party.getGenderPolicy() != GenderPolicy.ANY
                && !party.getGenderPolicy().name().equals(member.getGender().name()))) {
            return JoinAction.BLOCKED;
        }
        return myPartyId == null ? JoinAction.JOIN : JoinAction.SWITCH;
    }

    private static boolean isOpen(Party party, Instant now, Instant joinCutoff) {
        return party.getDepartureAt().isAfter(joinCutoff)
                && (party.getStatus() == PartyStatus.CONFIRMED
                || (party.getStatus() == PartyStatus.RECRUITING && party.getRecruitmentClosesAt().isAfter(now)));
    }
}