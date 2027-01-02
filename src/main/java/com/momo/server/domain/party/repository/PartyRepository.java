package com.momo.server.domain.party.repository;

import com.momo.server.domain.party.entity.Party;
import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.entity.PartyStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PartyRepository extends JpaRepository<Party, Long>, PartyVersionRepository {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Party p where p.id = :partyId")
    Optional<Party> findByIdForUpdate(@Param("partyId") Long partyId);

    interface PartyCount {
        Party getParty();
        long getCurrentCount();
    }

    @Query(value = """
            select p as party, count(m.id) as currentCount
            from Party p left join PartyMembership m on m.party = p and m.endedAt is null
            where p.showtime.id = :showtimeId and p.direction = :direction
              and p.status in :statuses
              and (:excludedPartyId is null or p.id <> :excludedPartyId)
            group by p
            order by case when count(m.id) < p.capacity and p.departureAt > :joinCutoff
                            and (p.status = com.momo.server.domain.party.entity.PartyStatus.CONFIRMED
                            or p.recruitmentClosesAt > :now)
                          then 0 else 1 end,
                     p.departureAt, count(m.id) desc, p.createdAt, p.id
            """,
            countQuery = """
            select count(p.id) from Party p
            where p.showtime.id = :showtimeId and p.direction = :direction
              and p.status in :statuses
              and (:excludedPartyId is null or p.id <> :excludedPartyId)
            """)
    Page<PartyCount> findListRows(@Param("showtimeId") long showtimeId,
                                 @Param("direction") PartyDirection direction,
                                 @Param("statuses") List<PartyStatus> statuses,
                                 @Param("excludedPartyId") Long excludedPartyId,
                                 @Param("now") Instant now, @Param("joinCutoff") Instant joinCutoff,
                                 Pageable pageable);

    @Query("""
            select p as party, count(m.id) as currentCount
            from Party p left join PartyMembership m on m.party = p and m.endedAt is null
            where p.id = :partyId
            group by p
            """)
    Optional<PartyCount> findCountById(@Param("partyId") Long partyId);

    @Query("""
            select case when count(p.id) > 0 then true else false end from Party p
            where p.showtime.id = :showtimeId and p.direction = :direction
              and p.status in :statuses
              and (:excludedPartyId is null or p.id <> :excludedPartyId)
              and p.capacity > (select count(m.id) from PartyMembership m where m.party = p and m.endedAt is null)
            """)
    boolean existsNonFullParty(@Param("showtimeId") long showtimeId,
                               @Param("direction") PartyDirection direction,
                               @Param("statuses") List<PartyStatus> statuses,
                               @Param("excludedPartyId") Long excludedPartyId);
}