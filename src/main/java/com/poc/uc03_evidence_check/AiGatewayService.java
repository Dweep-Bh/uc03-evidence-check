package com.poc.uc03_evidence_check;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.*;

@Service
public class AiGatewayService {

    private final RestClient restClient = RestClient.create("http://localhost:11434");

    // Using your installed model for fast local testing.
    // Change to "gemma4:12b" later when deploying with full hardware.
    private static final String MODEL_NAME = "qwen3:1.7b";

    public String draftCustomerRequest(String product, List<String> missingItems) {
        if (missingItems.isEmpty()) {
            return "";
        }

        String prompt = "You are a polite customer support assistant. "
                + "The customer reported an issue with product: " + product + ". "
                + "The following required items are missing: " + missingItems + ". "
                + "Write a short, polite 2-3 sentence message asking the customer to provide these missing items. "
                + "Do NOT promise any refund or replacement approval.";

        Map<String, Object> requestBody = Map.of(
                "model", MODEL_NAME,
                "prompt", prompt,
                "stream", false
        );

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restClient.post()
                    .uri("/api/generate")
                    .body(requestBody)
                    .retrieve()
                    .body(Map.class);

            if (response != null && response.get("response") != null) {
                return response.get("response").toString().trim();
            }
        } catch (Exception e) {
            return "FALLBACK: Please provide the missing items: " + missingItems;
        }
        return "";
    }

    // Step 7: Simple deterministic guardrail check
    public boolean needsHumanReview(String draftMessage) {
        String lower = draftMessage.toLowerCase();
        return lower.contains("refund approved") || lower.contains("guaranteed refund");
    }
}