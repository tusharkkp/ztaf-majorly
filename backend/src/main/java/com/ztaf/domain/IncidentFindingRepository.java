package com.ztaf.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidentFindingRepository extends JpaRepository<IncidentFindingEntity, Long> {

    List<IncidentFindingEntity> findTop50ByOrderByCreatedAtDesc();
}
