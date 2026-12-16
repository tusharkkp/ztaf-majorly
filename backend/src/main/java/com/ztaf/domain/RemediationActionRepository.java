package com.ztaf.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RemediationActionRepository extends JpaRepository<RemediationActionEntity, Long> {

    List<RemediationActionEntity> findTop50ByOrderByCreatedAtDesc();

    List<RemediationActionEntity> findByFindingIdOrderByCreatedAtDesc(Long findingId);
}
