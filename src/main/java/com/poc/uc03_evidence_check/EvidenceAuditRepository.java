package com.poc.uc03_evidence_check;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EvidenceAuditRepository extends JpaRepository<EvidenceAuditEntity, Long> {

    Optional<EvidenceAuditEntity> findTopByCaseIdOrderByIdDesc(String caseId);
}
