package com.poc.uc03_evidence_check;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EvidenceAuditRepository extends JpaRepository<EvidenceAuditEntity, Long> {
}