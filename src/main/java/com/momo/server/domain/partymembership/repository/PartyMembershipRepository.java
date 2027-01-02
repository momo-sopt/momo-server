package com.momo.server.domain.partymembership.repository;

import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.entity.PartyStatus;
import com.momo.server.domain.partymembership.entity.PartyMembership;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PartyMembershipRepository extends JpaRepository<PartyMembership, Long> {

    @Query("""
            select m from PartyMembership m join fetch m.party p
            where m.member.id = :memberId and m.showtimeId = :showtimeId
              and m.direction = :direction and m.endedAt is null and p.status in :statuses
            """)
    Optional<PartyMembership> findActiveForTrip(@Param("memberId") Long memberId,
                                                @Param("showtimeId") long showtimeId,
                                                @Param("direction") PartyDirection direction,
                                                @Param("statuses") List<PartyStatus> statuses);
}