package com.momo.server.domain.party;

import com.momo.server.domain.concert.entity.Concert;
import com.momo.server.domain.member.entity.Gender;
import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.member.repository.MemberRepository;
import com.momo.server.domain.party.controller.PartyListController;
import com.momo.server.domain.party.entity.GenderPolicy;
import com.momo.server.domain.party.entity.Party;
import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.entity.PartyStatus;
import com.momo.server.domain.party.repository.PartyRepository;
import com.momo.server.domain.party.repository.PartyRepository.PartyCount;
import com.momo.server.domain.party.service.PartyListService;
import com.momo.server.domain.partymembership.entity.PartyMembership;
import com.momo.server.domain.partymembership.repository.PartyMembershipRepository;
import com.momo.server.domain.showtime.entity.Showtime;
import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(PartyListController.class)
@Import(PartyListService.class)
class PartyListApiTest {

    private static final List<PartyStatus> ACTIVE = List.of(PartyStatus.RECRUITING, PartyStatus.CONFIRMED);
    private static final PartyDirection DIRECTION = PartyDirection.FROM_VENUE;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ShowtimeRepository showtimes;
    @MockitoBean
    private PartyRepository parties;
    @MockitoBean
    private PartyMembershipRepository memberships;
    @MockitoBean
    private MemberRepository members;

    private Showtime showtime;

    @BeforeEach
    void setUp() {
        Concert concert = new Concert("겨울 공연", "공연장", null, "test");
        ReflectionTestUtils.setField(concert, "id", 31L);
        showtime = new Showtime(concert, Instant.now().minusSeconds(3600), null);
        ReflectionTestUtils.setField(showtime, "id", 102L);
        when(showtimes.findWithConcertById(102)).thenReturn(Optional.of(showtime));
    }

    @Test
    void anonymousListHasPublicCardAndLoginActions() throws Exception {
        PageRequest page = PageRequest.of(0, 20);
        PartyCount row = row(42L, 2, 4, 3600, GenderPolicy.ANY);
        when(parties.findListRows(eq(102L), eq(DIRECTION), eq(ACTIVE), isNull(), any(), any(), eq(page)))
                .thenReturn(new PageImpl<>(List.of(row), page, 1));
        when(parties.existsNonFullParty(102L, DIRECTION, ACTIVE, null)).thenReturn(true);

        mvc.perform(request())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PARTIES_FOUND"))
                .andExpect(jsonPath("$.data.showtime.showtimeId").value(102))
                .andExpect(jsonPath("$.data.createAction").value("LOGIN"))
                .andExpect(jsonPath("$.data.mySoloParty").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].partyId").value(42))
                .andExpect(jsonPath("$.data.items[0].currentCount").value(2))
                .andExpect(jsonPath("$.data.items[0].joinAction").value("LOGIN"))
                .andExpect(jsonPath("$.data.items[0].memberId").doesNotExist())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.allFull").value(false));
        verifyNoInteractions(members, memberships);
    }

    @Test
    void canceledShowtimeBlocksCreationWithoutQueryingParties() throws Exception {
        ReflectionTestUtils.setField(showtime, "canceledAt", Instant.now());
        mvc.perform(request()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.showtime.canceled").value(true))
                .andExpect(jsonPath("$.data.createAction").value("BLOCKED"))
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.mySoloParty").value(nullValue()))
                .andExpect(jsonPath("$.data.allFull").value(false));
        verifyNoInteractions(parties, memberships);
    }

    @Test
    void validatesQueryAndRejectsUnverifiedAuthorizationHeader() throws Exception {
        mvc.perform(get("/v1/parties")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(get("/v1/parties").param("showtimeId", "0").param("direction", "FROM_VENUE"))
                .andExpect(status().isBadRequest());
        mvc.perform(request().param("page", "0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"))
                .andExpect(jsonPath("$.message").value("page는 1 이상의 정수여야 하며 조회 범위를 초과할 수 없습니다."));
        mvc.perform(request().param("page", "2147483647").param("size", "20")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"))
                .andExpect(jsonPath("$.message").value("page는 1 이상의 정수여야 하며 조회 범위를 초과할 수 없습니다."));
        mvc.perform(request().param("size", "101")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"))
                .andExpect(jsonPath("$.message").value("size는 1~100 사이의 정수여야 합니다."));
        mvc.perform(request().header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(parties, showtimes, members, memberships);
    }

    @Test
    void missingShowtimeReturns404() throws Exception {
        when(showtimes.findWithConcertById(102)).thenReturn(Optional.empty());
        mvc.perform(request()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHOWTIME_NOT_FOUND"));
        verifyNoInteractions(parties);
    }

    @Test
    void verifiedHostSeesOwnSoloPartySeparatelyAndMustSwitchManually() throws Exception {
        verifiedMember();
        PartyCount solo = row(42L, 1, 4, 3600, GenderPolicy.ANY);
        PartyMembership own = mock(PartyMembership.class);
        when(own.isHost()).thenReturn(true);
        Party soloParty = solo.getParty();
        when(own.getParty()).thenReturn(soloParty);
        when(memberships.findActiveForTrip(7L, 102L, DIRECTION, ACTIVE)).thenReturn(Optional.of(own));
        when(parties.findCountById(42L)).thenReturn(Optional.of(solo));
        PageRequest page = PageRequest.of(0, 20);
        PartyCount available = row(43L, 2, 4, 7200, GenderPolicy.ANY);
        PartyCount full = row(44L, 4, 4, 7200, GenderPolicy.ANY);
        PartyCount closed = row(45L, 2, 4, 500, GenderPolicy.ANY);
        PartyCount incompatible = row(46L, 2, 4, 7200, GenderPolicy.FEMALE);
        when(parties.findListRows(eq(102L), eq(DIRECTION), eq(ACTIVE), eq(42L), any(), any(), eq(page)))
                .thenReturn(new PageImpl<>(List.of(available, full, closed, incompatible), page, 4));
        when(parties.existsNonFullParty(102L, DIRECTION, ACTIVE, 42L)).thenReturn(true);

        mvc.perform(request().principal(() -> "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createAction").value("BLOCKED"))
                .andExpect(jsonPath("$.data.mySoloParty.partyId").value(42))
                .andExpect(jsonPath("$.data.items[0].joinAction").value("SWITCH"))
                .andExpect(jsonPath("$.data.items[1].joinAction").value("FULL"))
                .andExpect(jsonPath("$.data.items[2].joinAction").value("CLOSED"))
                .andExpect(jsonPath("$.data.items[3].joinAction").value("BLOCKED"));
    }

    @Test
    void allFullUsesEntireResultNotOnlyCurrentPage() throws Exception {
        PageRequest page = PageRequest.of(0, 1);
        PartyCount full = row(44L, 4, 4, 7200, GenderPolicy.ANY);
        when(parties.findListRows(eq(102L), eq(DIRECTION), eq(ACTIVE), isNull(), any(), any(), eq(page)))
                .thenReturn(new PageImpl<>(List.of(full), page, 2));
        when(parties.existsNonFullParty(102L, DIRECTION, ACTIVE, null)).thenReturn(false, true);
        mvc.perform(request().param("size", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.allFull").value(true));
        mvc.perform(request().param("size", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allFull").value(false));
    }

    @Test
    void unverifiedMemberMustVerifyAndEmptyIsNotAllFull() throws Exception {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(7L);
        when(members.findById(7L)).thenReturn(Optional.of(member));
        PageRequest page = PageRequest.of(0, 20);
        when(parties.findListRows(eq(102L), eq(DIRECTION), eq(ACTIVE), isNull(), any(), any(), eq(page)))
                .thenReturn(new PageImpl<>(List.of(), page, 0));
        mvc.perform(request().principal(() -> "7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createAction").value("VERIFY"))
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.allFull").value(false));
    }

    private Member verifiedMember() {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(7L);
        when(member.getVerifiedAt()).thenReturn(Instant.now());
        when(member.getAdult()).thenReturn(true);
        when(member.getGender()).thenReturn(Gender.MALE);
        when(members.findById(7L)).thenReturn(Optional.of(member));
        return member;
    }

    private PartyCount row(long id, int count, int capacity, long departureSeconds, GenderPolicy genderPolicy) {
        Instant now = Instant.now();
        Party party = Party.builder().showtime(showtime).direction(DIRECTION)
                .origin("공연장").destination("역").departureAt(now.plusSeconds(departureSeconds))
                .capacity((short) capacity).genderPolicy(genderPolicy)
                .recruitmentClosesAt(now.plusSeconds(1200)).build();
        ReflectionTestUtils.setField(party, "id", id);
        PartyCount row = mock(PartyCount.class);
        when(row.getParty()).thenReturn(party);
        when(row.getCurrentCount()).thenReturn((long) count);
        return row;
    }

    private static MockHttpServletRequestBuilder request() {
        return get("/v1/parties").param("showtimeId", "102").param("direction", "FROM_VENUE");
    }
}