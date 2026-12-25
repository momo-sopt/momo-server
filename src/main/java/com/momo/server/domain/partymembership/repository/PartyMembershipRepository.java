package com.momo.server.domain.partymembership.repository;

import com.momo.server.domain.partymembership.entity.PartyMembership;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PartyMembershipRepository extends JpaRepository<PartyMembership, Long> {
}
