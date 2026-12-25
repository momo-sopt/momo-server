package com.momo.server.domain.party.repository;

import com.momo.server.domain.party.entity.Party;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class PartyVersionRepositoryImpl implements PartyVersionRepository {

    private final EntityManager entityManager;

    // 참여 이력만 바뀌면 JPA가 Party의 변경을 감지하지 못한다.
    @Override
    public void incrementVersionForRosterChange(Party party) {
        entityManager.lock(party, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }
}
