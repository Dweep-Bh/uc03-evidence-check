# UC-03 Evidence Check

A proof-of-concept microservice that checks whether a customer complaint has
all required information and evidence, drafts a polite request for anything
missing using a local LLM, and routes the case through a BPMN workflow.

Built as part of a QA Automation to Development learning journey.

## What it does

1. Receives a complaint via `POST /api/uc03/check-evidence`.
2. Starts a Flowable BPMN workflow (`uc03Process`).
3. Evaluates the evidence rules with the **Flowable DMN rule engine**
   (decision table in `src/main/resources/dmn/evidence-rules.dmn`, not
   hard-coded): mandatory fields (`orderId`, `product`, `issueDescription`,
   `requestedRemedy`) and required evidence (`PRODUCT_PHOTO`, `INVOICE`).
   Optionally accepts an `evidenceReadability` map, or `evidenceImages`
   (base64) which are checked by a Vision AI model for readability.
4. Suggests additional evidence based on the issue (e.g. close-up photo of
   damage, proof of payment for a refund).
5. If anything is missing, a local LLM (Ollama, `qwen3:1.7b`) drafts a short,
   polite message asking the customer for the missing items.
6. A deterministic guardrail validates the draft against the checklist and
   blocks any outcome promise (e.g. "refund approved"). Invalid drafts are
   routed to human review.
7. The BPMN gateway routes the case by status:
   - `READY_FOR_UC04` — everything present
   - `WAITING_FOR_CUSTOMER` — information missing, simulated request sent;
     the workflow waits and re-checks when the customer responds
   - `HUMAN_REVIEW` — AI draft failed validation; a reviewer approves/rejects
8. Every check is stored in PostgreSQL (`uc03_check_audit`) as an audit trail.

## APIs (4)

| API | Purpose |
| --- | --- |
| `POST /api/uc03/check-evidence` | Check a complaint, start the workflow |
| `POST /api/uc03/cases/{processInstanceId}/customer-response` | Customer sends missing info, workflow re-checks |
| `POST /api/uc03/cases/{processInstanceId}/human-review` | Reviewer approves/rejects a flagged case |
| `GET /api/uc03/cases/{caseId}` | Latest status of a case |

Swagger UI: http://localhost:8080/swagger-ui.html (when the app is running)

## Tech stack

- Java 21, Spring Boot
- Flowable BPMN workflow engine + Flowable DMN rule engine
- PostgreSQL (via Docker Compose), Spring Data JPA
- Ollama local LLM (text + optional Vision model)
- Swagger UI, Postman collection, JUnit (unit + integration tests)

## Prerequisites

- Java 21+
- Docker Desktop
- Ollama (optional but recommended): https://ollama.com
- Postman (optional, for the collection)

## How to run

```bash
git clone https://github.com/Dweep-Bh/uc03-evidence-check.git
cd uc03-evidence-check

# 1. Create your .env from the example and set your own DB password
cp .env.example .env        # Windows: copy .env.example .env
# edit .env -> DB_PASSWORD=<your own password>

# 2. Start PostgreSQL
docker compose up -d postgres

# 3. Local LLM (optional; without it a fallback message is used)
ollama pull qwen3:1.7b

# 4. Run the app (set the same DB password you put in .env)
# Windows cmd:  set DB_PASSWORD=<your password>
# PowerShell:   $env:DB_PASSWORD="<your password>"
# macOS/Linux:  export DB_PASSWORD=<your password>
./mvnw spring-boot:run      # Windows: .\mvnw.cmd spring-boot:run
```

No API key is needed for local running. The app sets the timezone to
`Asia/Kolkata` by default (override with `APP_TIMEZONE`).

Then open Swagger UI at http://localhost:8080/swagger-ui.html or import the
Postman collection (below).

## Example request

```http
POST http://localhost:8080/api/uc03/check-evidence
Content-Type: application/json

{
  "caseId": "CASE-102",
  "orderId": "ORD-1",
  "product": "Phone",
  "issueDescription": "Screen cracked",
  "requestedRemedy": "Replacement",
  "uploadedEvidenceTypes": ["PRODUCT_PHOTO", "INVOICE"]
}
```

Expected: `200 OK`, `status: READY_FOR_UC04`, `missingItems: []`.
Remove `INVOICE` and the status becomes `WAITING_FOR_CUSTOMER` with an AI
draft asking for the invoice.

## Tests

```bash
./mvnw test                 # Windows: .\mvnw.cmd test
```

10 tests: 5 unit tests (checklist/DMN fallback, guardrail, draft validation),
4 integration tests (full API flow on in-memory H2, no Docker needed) and
1 context-load test.

## Postman

Import `postman/UC03-Evidence-Check.postman_collection.json` — 7 test cases
with assertions covering all 4 APIs (complete evidence, missing invoice,
unreadable photo, invalid request, customer response resume, human review,
case status).

## Rules (DMN rule engine)

Evidence rules live in the DMN decision table
`src/main/resources/dmn/evidence-rules.dmn` and are evaluated by the
Flowable DMN engine — changing a rule means editing the table, not Java code.
If the DMN engine is unavailable, built-in fallback rules apply the same
defaults so a case is never blocked.

## Flowable Modeler (visual BPMN/DMN editor)

XML is hard to read, so use the Flowable Modeler to see and edit the BPMN
workflow and DMN decision table visually. Stop the app first (the Modeler
uses port 8080):

```bash
docker compose --profile modeler up -d
```

Open http://localhost:8080/flowable-modeler and sign in with `admin` / `test`.
Import `src/main/resources/processes/uc03-evidence-check.bpmn20.xml` under
Processes and `src/main/resources/dmn/evidence-rules.dmn` under Decision
Tables to visualise or edit them, then export back to those files.
Stop it with `docker compose --profile modeler down`, then start PostgreSQL
again with `docker compose up -d postgres` before running the app.

## Configuration

All configuration is via environment variables (see `.env.example`):
`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `OLLAMA_BASE_URL`, `OLLAMA_MODEL`,
`OLLAMA_VISION_MODEL`, `APP_TIMEZONE`, and optional `API_KEY` (if set,
`/api/**` requires a matching `X-API-Key` header). Never commit `.env` —
it is gitignored.

## What's included

- 4 REST APIs with DTOs, validation, structured error handling and logging
- Flowable BPMN workflow with customer-response loop and human review task
- Flowable DMN decision table for evidence rules (+ fallback)
- AI draft generation (Ollama) with a deterministic guardrail
- Vision AI readability check for uploaded evidence images
- Additional-evidence suggestions, PostgreSQL audit trail
- Swagger UI, Postman collection (7 cases), unit + integration tests (10)
- Docker Compose (PostgreSQL + optional Flowable Modeler), Dockerfile
- Environment-based configuration, optional API-key auth
