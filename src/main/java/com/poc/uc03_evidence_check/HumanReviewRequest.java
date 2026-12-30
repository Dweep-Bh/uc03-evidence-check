package com.poc.uc03_evidence_check;

/** Request body for POST /api/uc03/cases/{processInstanceId}/human-review. */
public record HumanReviewRequest(String decision, String reviewer, String note) {
}
