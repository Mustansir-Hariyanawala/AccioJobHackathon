# Dellivery NDR agent

FastAPI + LangGraph service. It talks to the customer and asks the Spring Boot backend to act.
The backend is unchanged; the agent only *reads* the TMS (NDR context, pincode check).

## Run

    cd agent_service
    python -m venv .venv && . .venv/bin/activate      # Windows: .venv\Scripts\activate
    pip install -r requirements.txt
    cp .env.example .env                              # set TMS_API_KEY (same as the backend)
    uvicorn app.main:app --port 8000 --workers 1

Start the backend first, with `TZ=Asia/Kolkata` (it uses the JVM's local date), and import NDRs:

    curl -X POST "http://localhost:8080/api/v1/ndrs/sync?status=open"

## API

| Method and path | Body | Returns |
| --- | --- | --- |
| POST /api/agent/conversations | {"awb"} | {"conversation_id", "messages":[{"text"}]} |
| POST /api/agent/conversations/{id}/messages | {"text"} | {"messages":[{"text"}]} |
| POST /api/eval/conversations | {"awb","tms_api_key"} | same, only if ENABLE_EVAL_HOOKS=true |
| POST /api/eval/conversations/{id}/messages | {"text"} | same |
| GET /health | | {"status":"ok"} |

For the frontend: use the two /api/agent routes for the customer chat. Use the backend directly for
history, takeover, release, resolve and timeline. CORS allows localhost:5173 and :3000 here;
the backend has its own CORS setup to check.

## Layout

    app/api/        HTTP routes
    app/agent/      parser (rules), graph (decisions), service (backend calls, reminder), templates
    app/clients/    backend (all writes), tms (read only), groq
    app/safety/     PII masking
    tests/  evals/  unit tests and the 300-sample replay

## Test

    python -m pytest -q
    python -m evals.run_samples ../database/sample_conversations.jsonl

The replay uses a fake backend and TMS, and the rules were written after reading these samples,
so its score is optimistic for unseen wording.

## Known limits

- One TMS tenant. A different `tms_api_key` on the eval hook gets HTTP 409.
- A shipment not yet imported triggers a full open-NDR sync, which can take minutes.
- Sessions and reminder timers are in memory. A restart loses half-collected answers and pending reminders.
- No authentication on any route.
- Addresses are parsed by rules only, so they are never sent to Groq. Unusual formats get asked again.
- Not yet run against the real backend, the TMS sandbox or Groq.
