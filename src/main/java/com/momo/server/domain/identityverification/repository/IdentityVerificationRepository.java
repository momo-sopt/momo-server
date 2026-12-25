package com.momo.server.domain.identityverification.repository;

import com.momo.server.domain.identityverification.entity.IdentityVerification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdentityVerificationRepository extends JpaRepository<IdentityVerification, Long> {
}
