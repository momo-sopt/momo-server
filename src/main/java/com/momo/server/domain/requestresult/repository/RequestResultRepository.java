package com.momo.server.domain.requestresult.repository;

import com.momo.server.domain.requestresult.entity.RequestResult;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestResultRepository extends JpaRepository<RequestResult, Long> {
}
