package com.poc.uc03_evidence_check;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "uc03_check_audit")
public class EvidenceAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String caseId;
    private String missingItems;

    @Column(columnDefinition = "TEXT")
    private String draftCustomerMessage;

    private boolean needsHumanReview;
    private String status;
    private LocalDateTime createdAt = LocalDateTime.now();

    public EvidenceAuditEntity() {}

    public EvidenceAuditEntity(String caseId, String missingItems, String draftCustomerMessage, boolean needsHumanReview, String status) {
        this.caseId = caseId;
        this.missingItems = missingItems;
        this.draftCustomerMessage = draftCustomerMessage;
        this.needsHumanReview = needsHumanReview;
        this.status = status;
    }

    public Long getId() { return id; }
    public String getCaseId() { return caseId; }
    public String getMissingItems() { return missingItems; }
    public String getDraftCustomerMessage() { return draftCustomerMessage; }
    public boolean isNeedsHumanReview() { return needsHumanReview; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}