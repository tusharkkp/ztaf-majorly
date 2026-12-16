package com.ztaf.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FederatedSessionRepository extends JpaRepository<FederatedSessionEntity, Long> {

    List<FederatedSessionEntity> findTop50ByOrderByCreatedAtDesc();
}
