package com.poc.uc03_evidence_check;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class Uc03LogicTests {

    private final ChecklistService checklist = new ChecklistService();
    private final AiGatewayService ai = new AiGatewayService("http://localhost:11434", "qwen3:1.7b", "llava");

    @Test
    void completeRequestHasNoMissingItems() {
        Map<String, Object> body = Map.of(
                "orderId", "ORD-1",
                "product", "Phone",
                "issueDescription", "Screen cracked",
                "requestedRemedy", "Replacement",
                "uploadedEvidenceTypes", List.of("PRODUCT_PHOTO", "INVOICE"));
        assertTrue(checklist.findMissing(body).isEmpty());
    }

    @Test
    void missingEvidenceIsDetected() {
        Map<String, Object> body = Map.of(
                "orderId", "ORD-1",
                "product", "Phone",
                "issueDescription", "Screen cracked",
                "requestedRemedy", "Replacement",
                "uploadedEvidenceTypes", List.of("PRODUCT_PHOTO"));
        assertEquals(List.of("EVIDENCE:INVOICE"), checklist.findMissing(body));
    }

    @Test
    void unreadableEvidenceIsFlaggedWhenReadabilityProvided() {
        Map<String, Object> body = Map.of(
                "orderId", "ORD-1",
                "product", "Phone",
                "issueDescription", "Screen cracked",
                "requestedRemedy", "Replacement",
                "uploadedEvidenceTypes", List.of("PRODUCT_PHOTO", "INVOICE"),
                "evidenceReadability", Map.of("PRODUCT_PHOTO", "UNREADABLE"));
        assertEquals(List.of("EVIDENCE_UNREADABLE:PRODUCT_PHOTO"), checklist.findMissing(body));
    }

    @Test
    void guardrailCatchesOutcomePromises() {
        assertTrue(ai.needsHumanReview("Your refund approved, money is on the way."));
        assertTrue(ai.needsHumanReview("We will replace your product."));
        assertFalse(ai.needsHumanReview("Please share the invoice so we can check."));
    }

    @Test
    void draftMustAskForEveryMissingItem() {
        List<String> missing = List.of("EVIDENCE:INVOICE");
        assertTrue(ai.isDraftValid("Could you please share the invoice?", missing));
        assertFalse(ai.isDraftValid("Could you please share a photo?", missing));
        assertFalse(ai.isDraftValid("Your refund approved. Please share the invoice.", missing));
    }
}
