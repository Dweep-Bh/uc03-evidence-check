package com.poc.uc03_evidence_check;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests: real Spring context, Flowable workflow and
 * JPA audit on an in-memory H2 database. Ollama is pointed at a dead port,
 * so the AI fallback message is exercised.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Uc03IntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String caseJson(String caseId, String evidenceTypes) {
        return """
                {
                  "caseId": "%s",
                  "orderId": "ORD-1",
                  "product": "Phone",
                  "issueDescription": "Screen cracked",
                  "requestedRemedy": "Replacement",
                  "uploadedEvidenceTypes": %s
                }
                """.formatted(caseId, evidenceTypes);
    }

    @Test
    void completeEvidenceIsReadyForUc04() throws Exception {
        mockMvc.perform(post("/api/uc03/check-evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(caseJson("IT-1", "[\"PRODUCT_PHOTO\", \"INVOICE\"]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_UC04"))
                .andExpect(jsonPath("$.missingItems").isEmpty());
    }

    @Test
    void missingInvoiceWaitsForCustomerThenResumeCompletes() throws Exception {
        MvcResult first = mockMvc.perform(post("/api/uc03/check-evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(caseJson("IT-2", "[\"PRODUCT_PHOTO\"]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_FOR_CUSTOMER"))
                .andExpect(jsonPath("$.missingItems[0]").value("EVIDENCE:INVOICE"))
                .andReturn();

        JsonNode body = objectMapper.readTree(first.getResponse().getContentAsString());
        String processInstanceId = body.get("processInstanceId").asText();

        mockMvc.perform(post("/api/uc03/cases/" + processInstanceId + "/customer-response")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(caseJson("IT-2", "[\"PRODUCT_PHOTO\", \"INVOICE\"]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_UC04"));
    }

    @Test
    void caseStatusReturnsLatestAudit() throws Exception {
        mockMvc.perform(post("/api/uc03/check-evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(caseJson("IT-3", "[\"PRODUCT_PHOTO\", \"INVOICE\"]")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/uc03/cases/IT-3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caseId").value("IT-3"))
                .andExpect(jsonPath("$.status").value("READY_FOR_UC04"));
    }

    @Test
    void invalidRequestReturns400() throws Exception {
        mockMvc.perform(post("/api/uc03/check-evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"caseId\": \"IT-4\", \"uploadedEvidenceTypes\": \"PRODUCT_PHOTO\"}"))
                .andExpect(status().isBadRequest());
    }
}
