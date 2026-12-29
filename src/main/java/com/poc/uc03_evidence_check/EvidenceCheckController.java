package com.poc.uc03_evidence_check;

import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.variable.api.history.HistoricVariableInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/uc03")
public class EvidenceCheckController {

    private static final Logger log = LoggerFactory.getLogger(EvidenceCheckController.class);

    private final RuntimeService runtimeService;
    private final HistoryService historyService;

    public EvidenceCheckController(RuntimeService runtimeService, HistoryService historyService) {
        this.runtimeService = runtimeService;
        this.historyService = historyService;
    }

    @PostMapping("/check-evidence")
    public EvidenceCheckResponse checkEvidence(@RequestBody EvidenceCheckRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request body must not be empty");
        }
        String caseId = request.caseId() == null || request.caseId().isBlank()
                ? "UNKNOWN" : request.caseId();
        log.info("Evidence check requested for case {}", caseId);

        // Start Flowable BPMN workflow (uc03Process)
        ProcessInstance process = runtimeService.startProcessInstanceByKey(
                "uc03Process", Map.of("requestBody", request.toWorkflowVariables()));

        // Read variables from HistoryService (works for BOTH running and completed processes)
        Map<String, Object> result = new HashMap<>();
        List<HistoricVariableInstance> historicVars = historyService
                .createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId())
                .list();
        for (HistoricVariableInstance var : historicVars) {
            result.put(var.getVariableName(), var.getValue());
        }

        EvidenceCheckResponse response = new EvidenceCheckResponse(
                process.getId(),
                (Long) result.get("auditId"),
                caseId,
                castMissingItems(result.get("missingItems")),
                (String) result.get("draftCustomerMessage"),
                (Boolean) result.get("needsHumanReview"),
                (String) result.get("status"),
                (Boolean) result.get("draftValid"),
                (Boolean) result.get("simulatedRequestSent"));
        log.info("Evidence check completed for case {} with status {}", caseId, response.status());
        return response;
    }

    @SuppressWarnings("unchecked")
    private List<String> castMissingItems(Object value) {
        return value == null ? List.of() : (List<String>) value;
    }
}
