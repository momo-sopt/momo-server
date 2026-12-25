package com.momo.server.domain.party.repository;

import com.momo.server.domain.party.entity.Party;

public interface PartyVersionRepository {

    void incrementVersionForRosterChange(Party party);
}
