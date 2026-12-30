package com.poc.uc03_evidence_check;

import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.variable.api.history.HistoricVariableInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/uc03")
public class EvidenceCheckController {

    private static final Logger log = LoggerFactory.getLogger(EvidenceCheckController.class);

    private final RuntimeService runtimeService;
    private final HistoryService historyService;
    private final TaskService taskService;
    private final EvidenceAuditRepository auditRepository;

    public EvidenceCheckController(RuntimeService runtimeService, HistoryService historyService,
                                   TaskService taskService, EvidenceAuditRepository auditRepository) {
        this.runtimeService = runtimeService;
        this.historyService = historyService;
        this.taskService = taskService;
        this.auditRepository = auditRepository;
    }

    @PostMapping("/check-evidence")
    public EvidenceCheckResponse checkEvidence(@RequestBody EvidenceCheckRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request body must not be empty");
        }
        String caseId = request.caseId() == null || request.caseId().isBlank()
                ? "UNKNOWN" : request.caseId();
        log.info("Evidence check requested for case {}", caseId);

        ProcessInstance process = runtimeService.startProcessInstanceByKey(
                "uc03Process", Map.of("requestBody", request.toWorkflowVariables()));
        return buildResponse(process.getId(), caseId);
    }

    /**
     * Customer supplied the missing information: complete the waiting task
     * with the updated evidence and re-run the check in the same process.
     */
    @PostMapping("/cases/{processInstanceId}/customer-response")
    public EvidenceCheckResponse customerResponse(@PathVariable String processInstanceId,
                                                  @RequestBody EvidenceCheckRequest request) {
        Task task = findTask(processInstanceId, "waitCustomerTask");
        String caseId = request.caseId() == null || request.caseId().isBlank()
                ? "UNKNOWN" : request.caseId();
        log.info("Customer response received for case {}", caseId);
        taskService.complete(task.getId(), Map.of("requestBody", request.toWorkflowVariables()));
        return buildResponse(processInstanceId, caseId);
    }

    /** Human reviewer approves or rejects a case routed to HUMAN_REVIEW. */
    @PostMapping("/cases/{processInstanceId}/human-review")
    public Map<String, Object> humanReview(@PathVariable String processInstanceId,
                                           @RequestBody HumanReviewRequest request) {
        if (request == null || request.decision() == null
                || !(request.decision().equalsIgnoreCase("APPROVED")
                     || request.decision().equalsIgnoreCase("REJECTED"))) {
            throw new IllegalArgumentException("decision must be APPROVED or REJECTED");
        }
        Task task = findTask(processInstanceId, "humanReviewTask");
        String status = "REVIEWED_" + request.decision().toUpperCase();
        log.info("Human review {} for process {} by {}", status, processInstanceId, request.reviewer());
        taskService.complete(task.getId(), Map.of(
                "status", status,
                "reviewer", request.reviewer() == null ? "" : request.reviewer(),
                "reviewNote", request.note() == null ? "" : request.note()));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("processInstanceId", processInstanceId);
        response.put("status", status);
        response.put("reviewer", request.reviewer());
        response.put("note", request.note());
        return response;
    }

    /** Latest known status of a case from the audit trail. */
    @GetMapping("/cases/{caseId}")
    public ResponseEntity<Map<String, Object>> caseStatus(@PathVariable String caseId) {
        return auditRepository.findTopByCaseIdOrderByIdDesc(caseId)
                .map(audit -> {
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("caseId", audit.getCaseId());
                    body.put("status", audit.getStatus());
                    body.put("missingItems", audit.getMissingItems().isBlank()
                            ? List.of() : List.of(audit.getMissingItems().split(",")));
                    body.put("needsHumanReview", audit.isNeedsHumanReview());
                    body.put("auditId", audit.getId());
                    body.put("updatedAt", audit.getCreatedAt().toString());
                    return ResponseEntity.ok(body);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private Task findTask(String processInstanceId, String taskKey) {
        Task task = taskService.createTaskQuery()
                .processInstanceId(processInstanceId)
                .taskDefinitionKey(taskKey)
                .singleResult();
        if (task == null) {
            throw new IllegalArgumentException(
                    "No " + taskKey + " waiting for process " + processInstanceId);
        }
        return task;
    }

    private EvidenceCheckResponse buildResponse(String processInstanceId, String caseId) {
        Map<String, Object> result = new HashMap<>();
        List<HistoricVariableInstance> historicVars = historyService
                .createHistoricVariableInstanceQuery()
                .processInstanceId(processInstanceId)
                .list();
        for (HistoricVariableInstance var : historicVars) {
            result.put(var.getVariableName(), var.getValue());
        }
        EvidenceCheckResponse response = new EvidenceCheckResponse(
                processInstanceId,
                (Long) result.get("auditId"),
                caseId,
                castList(result.get("missingItems")),
                (String) result.get("draftCustomerMessage"),
                (Boolean) result.get("needsHumanReview"),
                (String) result.get("status"),
                (Boolean) result.get("draftValid"),
                (Boolean) result.get("simulatedRequestSent"),
                castList(result.get("suggestedEvidence")));
        log.info("Evidence check completed for case {} with status {}", caseId, response.status());
        return response;
    }

    @SuppressWarnings("unchecked")
    private List<String> castList(Object value) {
        return value == null ? List.of() : (List<String>) value;
    }
}
