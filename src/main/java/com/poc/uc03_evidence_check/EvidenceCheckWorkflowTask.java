package com.poc.uc03_evidence_check;

import org.flowable.engine.delegate.DelegateExecution;
import org.springframework.stereotype.Component;
import java.util.*;

@Component("evidenceCheckWorkflowTask")
public class EvidenceCheckWorkflowTask {

    private final ChecklistService checklistService;
    private final AiGatewayService aiGatewayService;
    private final EvidenceAuditRepository auditRepository;

    public EvidenceCheckWorkflowTask(
            ChecklistService checklistService,
            AiGatewayService aiGatewayService,
            EvidenceAuditRepository auditRepository) {
        this.checklistService = checklistService;
        this.aiGatewayService = aiGatewayService;
        this.auditRepository = auditRepository;
    }

    @SuppressWarnings("unchecked")
    public void execute(DelegateExecution execution) {
        Map<String, Object> body = (Map<String, Object>) execution.getVariable("requestBody");
        String caseId = String.valueOf(body.getOrDefault("caseId", "UNKNOWN"));

        // Vision AI: if evidence images are supplied, check readability
        // automatically instead of relying on a manual flag.
        Object imagesObj = body.get("evidenceImages");
        if (imagesObj instanceof Map<?, ?> images && !images.isEmpty()) {
            Map<String, String> readability = new HashMap<>();
            Object existing = body.get("evidenceReadability");
            if (existing instanceof Map<?, ?> existingMap) {
                existingMap.forEach((k, v) -> readability.put(String.valueOf(k), String.valueOf(v)));
            }
            images.forEach((type, image) -> {
                String result = aiGatewayService.checkImageReadability(String.valueOf(image));
                if (!"UNKNOWN".equals(result)) {
                    readability.put(String.valueOf(type), result);
                }
            });
            body.put("evidenceReadability", readability);
        }

        List<String> missing = checklistService.findMissing(body);
        List<String> suggestedEvidence = checklistService.suggestAdditionalEvidence(body);
        String product = String.valueOf(body.getOrDefault("product", "item"));

        String draftMessage = missing.isEmpty()
                ? ""
                : aiGatewayService.draftCustomerRequest(product, missing);
        boolean draftValid = aiGatewayService.isDraftValid(draftMessage, missing);
        boolean humanReview = !missing.isEmpty() && !draftValid;
        String status = missing.isEmpty()
                ? "READY_FOR_UC04"
                : (humanReview ? "HUMAN_REVIEW" : "WAITING_FOR_CUSTOMER");

        EvidenceAuditEntity audit = new EvidenceAuditEntity(
                caseId, String.join(",", missing), draftMessage, humanReview, status
        );
        auditRepository.save(audit);

        execution.setVariable("auditId", audit.getId());
        execution.setVariable("missingItems", missing);
        execution.setVariable("draftCustomerMessage", draftMessage);
        execution.setVariable("needsHumanReview", humanReview);
        execution.setVariable("status", status);
        execution.setVariable("draftValid", draftValid);
        // Simulated send: no real message leaves the system in this POC.
        execution.setVariable("simulatedRequestSent", "WAITING_FOR_CUSTOMER".equals(status));
        execution.setVariable("suggestedEvidence", suggestedEvidence);
    }
}