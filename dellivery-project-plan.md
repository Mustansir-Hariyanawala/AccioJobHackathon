# Dellivery NDR Rescue — Project plan

## Four phases
1. Backend — Spring Boot 4.x, Java 21, PostgreSQL, reliable TMS integration, ingestion, write-back, APIs and data model.
2. Agent — Python 3.12.6, FastAPI, LangGraph, Groq, multilingual handling, structured outcomes, safety and evaluation.
3. Frontend — React + TypeScript, customer chat, Ops console, takeover, metrics and timeline.
4. Deployment — Docker, Azure preferred; Railway/Render for backend and Vercel for frontend if pilot time is tight.

## Backend milestones
- B1 project scaffold, config, DB migration, basic health endpoints.
- B2 TMS client: retry/backoff, 429 Retry-After, database-backed global rate limit, pagination.
- B3 ingestion: webhook + polling, deduplicate NDR events and persist shipments.
- B4 write-back: persistent operation records, stable idempotency keys, reconciliation after unknown write outcomes.
- B5 APIs: shipment, NDR, conversation, timeline, ops and exact `/api/eval/*` contracts.
- B6 backend tests: retries, pagination, dedupe, action validation, TMS lost-response behavior.

## Source data facts verified
- 2,000 NDR events.
- Exact NDR reason codes: CUSTOMER_NOT_REACHABLE, COD_NOT_READY, CUSTOMER_REFUSED, FUTURE_DELIVERY_REQUESTED, ADDRESS_ISSUE.
- 10 brands.
- Preferred language values in NDR data: `hi`, `ta`, `en`, or null (613 records).
- 300 sample conversations across en, hinglish, hi and ta.

Do not put source customer PII into the public Git repository.
