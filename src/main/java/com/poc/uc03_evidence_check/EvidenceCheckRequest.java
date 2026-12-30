package com.poc.uc03_evidence_check;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Request body for POST /api/uc03/check-evidence.
 * All fields are optional at the API boundary: missing information is a
 * business outcome (WAITING_FOR_CUSTOMER), not a request error.
 */
public record EvidenceCheckRequest(
        String caseId,
        String orderId,
        String product,
        String issueDescription,
        String requestedRemedy,
        List<String> uploadedEvidenceTypes,
        Map<String, String> evidenceReadability,
        Map<String, String> evidenceImages) {

    /** Converts to the variable map consumed by the BPMN workflow. */
    public Map<String, Object> toWorkflowVariables() {
        Map<String, Object> body = new HashMap<>();
        body.put("caseId", caseId);
        body.put("orderId", orderId);
        body.put("product", product);
        body.put("issueDescription", issueDescription);
        body.put("requestedRemedy", requestedRemedy);
        body.put("uploadedEvidenceTypes",
                uploadedEvidenceTypes == null ? List.of() : uploadedEvidenceTypes);
        if (evidenceReadability != null) {
            body.put("evidenceReadability", evidenceReadability);
        }
        if (evidenceImages != null) {
            body.put("evidenceImages", evidenceImages);
        }
        return body;
    }
}
