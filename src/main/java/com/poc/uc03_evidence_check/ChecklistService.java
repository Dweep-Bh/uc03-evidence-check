package com.poc.uc03_evidence_check;

import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class ChecklistService {

    @SuppressWarnings("unchecked")
    public List<String> findMissing(Map<String, Object> body) {
        List<String> missing = new ArrayList<>();

        for (String field : List.of("orderId", "product", "issueDescription", "requestedRemedy")) {
            Object val = body.get(field);
            if (val == null || val.toString().isBlank()) {
                missing.add("FIELD:" + field);
            }
        }

        List<String> uploaded = (List<String>) body.getOrDefault("uploadedEvidenceTypes", List.of());
        if (!uploaded.contains("PRODUCT_PHOTO")) missing.add("EVIDENCE:PRODUCT_PHOTO");
        if (!uploaded.contains("INVOICE")) missing.add("EVIDENCE:INVOICE");

        return missing;
    }
}