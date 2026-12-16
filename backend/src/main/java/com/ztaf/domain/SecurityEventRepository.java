package com.ztaf.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SecurityEventRepository extends JpaRepository<SecurityEventEntity, Long> {

    List<SecurityEventEntity> findTop50ByOrderByReceivedAtDesc();
}
