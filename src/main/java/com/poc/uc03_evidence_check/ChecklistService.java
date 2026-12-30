package com.poc.uc03_evidence_check;

import org.flowable.dmn.api.DmnDecisionService;
import org.flowable.dmn.engine.DmnEngine;
import org.flowable.dmn.engine.DmnEngineConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evidence checklist rules are evaluated by the Flowable DMN rule engine
 * (decision table in dmn/evidence-rules.dmn), not hard-coded here.
 * Changing a rule means editing the decision table, not this code.
 * If the DMN engine is unavailable, a built-in fallback applies the
 * same default rules so a case is never blocked.
 */
@Service
public class ChecklistService {

    private static final Logger log = LoggerFactory.getLogger(ChecklistService.class);
    private static final String DECISION_KEY = "evidenceCheckDecision";

    private volatile DmnDecisionService dmnDecisionService;

    public ChecklistService() {
    }

    /**
     * Standalone DMN engine (in-memory) so the decision table runs without
     * extra Spring auto-configuration. Built lazily on first use.
     */
    private DmnDecisionService dmnDecisionService() {
        if (dmnDecisionService == null) {
            synchronized (this) {
                if (dmnDecisionService == null) {
                    DmnEngineConfiguration configuration = DmnEngineConfiguration
                            .createStandaloneInMemDmnEngineConfiguration();
                    configuration.setDatabaseSchemaUpdate("true");
                    DmnEngine engine = configuration.buildDmnEngine();
                    engine.getDmnRepositoryService().createDeployment()
                            .addClasspathResource("dmn/evidence-rules.dmn")
                            .deploy();
                    dmnDecisionService = engine.getDmnDecisionService();
                }
            }
        }
        return dmnDecisionService;
    }

    @SuppressWarnings("unchecked")
    public List<String> findMissing(Map<String, Object> body) {
        List<String> uploaded = (List<String>) body.getOrDefault("uploadedEvidenceTypes", List.of());

        Map<String, Object> variables = new HashMap<>();
        variables.put("orderIdPresent", isPresent(body.get("orderId")));
        variables.put("productPresent", isPresent(body.get("product")));
        variables.put("issueDescriptionPresent", isPresent(body.get("issueDescription")));
        variables.put("requestedRemedyPresent", isPresent(body.get("requestedRemedy")));
        variables.put("productPhotoUploaded", uploaded.contains("PRODUCT_PHOTO"));
        variables.put("invoiceUploaded", uploaded.contains("INVOICE"));

        List<String> missing = evaluateRules(variables);

        // Vision AI readability is a runtime signal, applied after the rules.
        Object readabilityObj = body.get("evidenceReadability");
        if (readabilityObj instanceof Map<?, ?> readability) {
            for (String type : List.of("PRODUCT_PHOTO", "INVOICE")) {
                Object value = readability.get(type);
                if (value != null && "UNREADABLE".equalsIgnoreCase(value.toString())
                        && uploaded.contains(type)) {
                    missing.add("EVIDENCE_UNREADABLE:" + type);
                }
            }
        }
        return missing;
    }

    private List<String> evaluateRules(Map<String, Object> variables) {
        {
            try {
                List<Map<String, Object>> results = dmnDecisionService()
                        .createExecuteDecisionBuilder()
                        .decisionKey(DECISION_KEY)
                        .variables(variables)
                        .execute();
                List<String> missing = new ArrayList<>();
                for (Map<String, Object> result : results) {
                    Object item = result.get("missingItem");
                    if (item != null) {
                        missing.add(item.toString());
                    }
                }
                return missing;
            } catch (Exception e) {
                log.warn("DMN rule evaluation failed, using fallback rules: {}", e.getMessage());
            }
        }
        return fallbackRules(variables);
    }

    /** Same default rules as the DMN table, used only if DMN is unavailable. */
    private List<String> fallbackRules(Map<String, Object> variables) {
        List<String> missing = new ArrayList<>();
        if (!Boolean.TRUE.equals(variables.get("orderIdPresent"))) missing.add("FIELD:orderId");
        if (!Boolean.TRUE.equals(variables.get("productPresent"))) missing.add("FIELD:product");
        if (!Boolean.TRUE.equals(variables.get("issueDescriptionPresent"))) missing.add("FIELD:issueDescription");
        if (!Boolean.TRUE.equals(variables.get("requestedRemedyPresent"))) missing.add("FIELD:requestedRemedy");
        if (!Boolean.TRUE.equals(variables.get("productPhotoUploaded"))) missing.add("EVIDENCE:PRODUCT_PHOTO");
        if (!Boolean.TRUE.equals(variables.get("invoiceUploaded"))) missing.add("EVIDENCE:INVOICE");
        return missing;
    }

    private boolean isPresent(Object value) {
        return value != null && !value.toString().isBlank();
    }

    /**
     * Suggests additional evidence that would help investigate the issue,
     * based on the reported problem and requested remedy.
     */
    public List<String> suggestAdditionalEvidence(Map<String, Object> body) {
        String issue = String.valueOf(body.getOrDefault("issueDescription", "")).toLowerCase();
        String remedy = String.valueOf(body.getOrDefault("requestedRemedy", "")).toLowerCase();
        List<String> suggestions = new ArrayList<>();
        if (issue.contains("crack") || issue.contains("damage") || issue.contains("broken")) {
            suggestions.add("CLOSE_UP_PHOTO_OF_DAMAGE");
            suggestions.add("PHOTO_OF_PACKAGING");
        }
        if (issue.contains("not working") || issue.contains("dead") || issue.contains("power")) {
            suggestions.add("VIDEO_SHOWING_THE_ISSUE");
            suggestions.add("PHOTO_OF_SERIAL_NUMBER");
        }
        if (remedy.contains("refund")) {
            suggestions.add("PROOF_OF_PAYMENT");
        }
        if (remedy.contains("replace")) {
            suggestions.add("PHOTO_OF_SERIAL_NUMBER");
        }
        return suggestions.stream().distinct().toList();
    }
}
