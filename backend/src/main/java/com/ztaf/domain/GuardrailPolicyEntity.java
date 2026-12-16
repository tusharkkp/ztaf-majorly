package com.ztaf.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Stores the active Zero Trust guardrail autonomy mode (OBSERVE_ONLY, HITL_APPROVAL, AUTO_REMEDIATE).
 */
@Entity
@Table(name = "guardrail_policies")
public class GuardrailPolicyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "mode", nullable = false, length = 32)
    private String mode;

    @Column(name = "auto_remediate_max_risk", nullable = false)
    private Integer autoRemediateMaxRisk;

    @Column(name = "updated_by", length = 128)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public Integer getAutoRemediateMaxRisk() {
        return autoRemediateMaxRisk;
    }

    public void setAutoRemediateMaxRisk(Integer autoRemediateMaxRisk) {
        this.autoRemediateMaxRisk = autoRemediateMaxRisk;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
