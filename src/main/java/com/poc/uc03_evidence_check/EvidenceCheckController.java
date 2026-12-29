package com.poc.uc03_evidence_check;

import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.variable.api.history.HistoricVariableInstance;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/uc03")
public class EvidenceCheckController {

    private final RuntimeService runtimeService;
    private final HistoryService historyService;

    public EvidenceCheckController(RuntimeService runtimeService, HistoryService historyService) {
        this.runtimeService = runtimeService;
        this.historyService = historyService;
    }

    @PostMapping("/check-evidence")
    public Map<String, Object> checkEvidence(@RequestBody Map<String, Object> body) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("requestBody", body);

        // Start Flowable BPMN workflow (uc03Process)
        ProcessInstance process = runtimeService.startProcessInstanceByKey("uc03Process", vars);

        // Read variables from HistoryService (works for BOTH running and completed processes)
        Map<String, Object> result = new HashMap<>();
        List<HistoricVariableInstance> historicVars = historyService
                .createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId())
                .list();
        for (HistoricVariableInstance var : historicVars) {
            result.put(var.getVariableName(), var.getValue());
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("processInstanceId", process.getId());
        response.put("auditId", result.get("auditId"));
        response.put("caseId", body.getOrDefault("caseId", "UNKNOWN"));
        response.put("missingItems", result.get("missingItems"));
        response.put("draftCustomerMessage", result.get("draftCustomerMessage"));
        response.put("needsHumanReview", result.get("needsHumanReview"));
        response.put("status", result.get("status"));
        response.put("draftValid", result.get("draftValid"));
        response.put("simulatedRequestSent", result.get("simulatedRequestSent"));
        return response;
    }
}