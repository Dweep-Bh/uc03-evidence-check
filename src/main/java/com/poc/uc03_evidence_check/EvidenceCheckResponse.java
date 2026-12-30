package com.poc.uc03_evidence_check;

import java.util.List;

/** Response body for POST /api/uc03/check-evidence. */
public record EvidenceCheckResponse(
        String processInstanceId,
        Long auditId,
        String caseId,
        List<String> missingItems,
        String draftCustomerMessage,
        Boolean needsHumanReview,
        String status,
        Boolean draftValid,
        Boolean simulatedRequestSent,
        List<String> suggestedEvidence) {
}
