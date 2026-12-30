# UC-03 Evidence Check

A proof-of-concept microservice that checks whether a customer complaint has all required information and evidence, drafts a polite request for anything missing using a local LLM, and routes the case through a BPMN workflow.

Built as part of a QA Automation to Development learning journey.

## What it does

1. Receives a complaint via `POST /api/uc03/check-evidence`.
2. Starts a Flowable BPMN workflow (`uc03Process`).
3. Validates mandatory fields (`orderId`, `product`, `issueDescription`, `requestedRemedy`) and required evidence (`PRODUCT_PHOTO`, `INVOICE`). Optionally accepts an `evidenceReadability` map (e.g. from a Vision AI check) and flags unreadable evidence.
4. If anything is missing, a local LLM (Ollama, `qwen3:1.7b`) drafts a short, polite message asking the customer for the missing items.
5. A deterministic guardrail validates the draft against the checklist and blocks any outcome promise (e.g. "refund approved"). Invalid drafts are routed to human review.
6. The BPMN gateway routes the case by status:
   - `READY_FOR_UC04` — everything present
   - `WAITING_FOR_CUSTOMER` — information missing, simulated request sent
   - `HUMAN_REVIEW` — AI draft failed validation
7. Every check is stored in PostgreSQL (`uc03_check_audit`) as an audit trail.

## Tech stack

- Java 21, Spring Boot
- Flowable BPMN workflow engine
- PostgreSQL (via Docker Compose), Spring Data JPA
- Ollama local LLM
- Postman for API testing

## Run locally

```bash
docker compose up -d        # PostgreSQL
ollama pull qwen3:1.7b      # local LLM
./mvnw spring-boot:run
```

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

Example response:

```json
{
  "processInstanceId": "...",
  "auditId": 13,
  "caseId": "CASE-102",
  "missingItems": [],
  "draftCustomerMessage": "",
  "needsHumanReview": false,
  "status": "READY_FOR_UC04",
  "draftValid": true,
  "simulatedRequestSent": false
}
```

## Production configuration

All configuration comes from environment variables (see `.env.example`):

| Variable | Purpose |
| --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection |
| `OLLAMA_BASE_URL`, `OLLAMA_MODEL` | Local LLM endpoint and model |
| `API_KEY` | When set, `/api/**` requires a matching `X-API-Key` header |
| `PORT` | Server port (default 8080) |

Run with Docker:

```bash
cp .env.example .env   # fill in real values, never commit .env
docker compose up -d   # PostgreSQL with healthcheck and persistent volume
docker build -t uc03-evidence-check .
docker run --env-file .env -p 8080:8080 uc03-evidence-check
```

Invalid requests return a structured `400` error; unexpected failures return a
generic `500` without leaking internals. Key events are logged (case received,
status decided, AI fallback used).

## Test with Postman

Import `postman/UC03-Evidence-Check.postman_collection.json` into Postman.
It contains four ready-to-run requests (complete evidence, missing invoice,
unreadable photo, invalid request) with response assertions. No API key is
needed for local testing.


## Full UC-03 flow

- `POST /api/uc03/check-evidence` — start a case. Response includes
  `suggestedEvidence` (additional evidence that would help investigation).
  Supply `evidenceImages` (base64 per evidence type) to run the Vision AI
  readability check automatically (Ollama vision model, `OLLAMA_VISION_MODEL`,
  default `llava`; optional — without it the check is skipped).
- `POST /api/uc03/cases/{processInstanceId}/customer-response` — customer
  supplied the missing items; the same process re-runs the check.
- `POST /api/uc03/cases/{processInstanceId}/human-review` — reviewer
  decision (`APPROVED` / `REJECTED`) for cases in `HUMAN_REVIEW`.
- `GET /api/uc03/cases/{caseId}` — latest case status from the audit trail.


## API documentation (Swagger)

Start the app and open http://localhost:8080/swagger-ui.html to explore and
test all APIs from the browser.

## Rules (DMN rule engine)

Evidence checklist rules live in a Flowable DMN decision table
(`src/main/resources/dmn/evidence-rules.dmn`), evaluated by the DMN rule
engine at runtime. To change a rule, edit the decision table — no Java
code change is needed. A built-in fallback applies the same default rules
if the DMN engine is unavailable.

## Flowable Modeler (visual BPMN/DMN editor)

XML is hard to read, so use the Flowable Modeler to see and edit the
BPMN workflow and DMN decision table visually:

```bash
docker compose --profile modeler up -d
```

Open http://localhost:8080/flowable-modeler and sign in with
`admin` / `test`. Import `src/main/resources/processes/uc03-evidence-check.bpmn20.xml`
and `src/main/resources/dmn/evidence-rules.dmn` to visualise or edit them,
then export back to those files.
