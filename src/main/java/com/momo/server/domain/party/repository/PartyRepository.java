package com.momo.server.domain.party.repository;

import com.momo.server.domain.party.entity.Party;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PartyRepository extends JpaRepository<Party, Long>, PartyVersionRepository {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Party p where p.id = :partyId")
    Optional<Party> findByIdForUpdate(@Param("partyId") Long partyId);
}
