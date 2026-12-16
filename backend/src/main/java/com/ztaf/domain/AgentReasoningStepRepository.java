package com.ztaf.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgentReasoningStepRepository extends JpaRepository<AgentReasoningStepEntity, Long> {

    List<AgentReasoningStepEntity> findByFindingIdOrderByStepOrderAsc(Long findingId);
}
