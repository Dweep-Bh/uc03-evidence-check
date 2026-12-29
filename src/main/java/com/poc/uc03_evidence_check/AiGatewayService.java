package com.poc.uc03_evidence_check;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.time.Duration;
import java.util.*;

@Service
public class AiGatewayService {

    private static final Logger log = LoggerFactory.getLogger(AiGatewayService.class);

    private final RestClient restClient;
    private final String modelName;

    public AiGatewayService(
            @Value("${ollama.base-url:http://localhost:11434}") String ollamaBaseUrl,
            @Value("${ollama.model:qwen3:1.7b}") String modelName) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.restClient = RestClient.builder()
                .baseUrl(ollamaBaseUrl)
                .requestFactory(factory)
                .build();
        this.modelName = modelName;
    }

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
                "model", modelName,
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
            log.warn("Ollama draft failed, using fallback message: {}", e.getMessage());
            return "FALLBACK: Please provide the missing items: " + missingItems;
        }
        return "";
    }

    // Deterministic guardrail: the AI must never promise an outcome.
    public boolean needsHumanReview(String draftMessage) {
        String lower = draftMessage.toLowerCase();
        return lower.contains("refund approved")
                || lower.contains("guaranteed refund")
                || lower.contains("replacement approved")
                || lower.contains("guaranteed replacement")
                || lower.contains("we will refund")
                || lower.contains("we will replace");
    }

    // Validate the AI draft against the approved checklist: every missing
    // item should be asked for, and no outcome may be promised.
    public boolean isDraftValid(String draftMessage, List<String> missingItems) {
        if (draftMessage == null || draftMessage.isBlank()) {
            return missingItems.isEmpty();
        }
        if (needsHumanReview(draftMessage)) {
            return false;
        }
        String lower = draftMessage.toLowerCase();
        for (String item : missingItems) {
            String keyword = item.substring(item.indexOf(':') + 1)
                    .toLowerCase().replace('_', ' ');
            // Accept either the full phrase or its last word (e.g. "photo", "invoice").
            String lastWord = keyword.substring(keyword.lastIndexOf(' ') + 1);
            if (!lower.contains(keyword) && !lower.contains(lastWord)) {
                return false;
            }
        }
        return true;
    }
}