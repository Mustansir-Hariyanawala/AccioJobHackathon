# Dellivery NDR Rescue Agent

When a delivery attempt fails, the courier raises an NDR (non-delivery report). If nobody fixes it, the parcel goes back to the seller (RTO, return to origin). This project contacts the customer by chat, agrees the next step in their language, writes it to the courier's transport management system (TMS), and lets an operations team watch and take over.

## Contents

1. Live deployment
2. Test logins and demo walkthrough
3. Features and status
4. Application screens
5. Tech stack and repository layout
6. Local setup
7. Environment variables
8. API reference
9. Tests
10. Deployment
11. Known limitations
12. AI usage log

## 1. Live deployment

| Service | URL |
| --- | --- |
| Web app | https://accio-job-hackathon.vercel.app |
| Backend status | https://acciojobhackathon.onrender.com/api/v1/system/status |
| Agent health | https://acciojobhackathon-agent.onrender.com/health |

Idle Render services sleep, so the first request can take a minute or so.

## 2. Test logins and demo walkthrough

**No login is required.** The app has no sign-in.

1. Open **NDR Queue** and sync open NDRs if the list is empty (this takes a few minutes).
2. Pick a shipment, then start a chat for its AWB (tracking number) in **Customer Chat**.
3. For a "customer not reachable" case, reply `kal shaam ko bhej do` (send it tomorrow evening). Tomorrow must not be a Sunday.
4. Reply `yes` to confirm. This writes to the TMS sandbox.
5. Open **Ops Console** to see the conversation, timeline and write-back record.
6. On another active chat, choose **Take Over** and reply as a human agent.
7. Send `STOP` in a chat to test opt-out.

## 3. Features and status

"Implemented" means the code is in this repository. It does not mean each feature was verified on the live deployment.

| Feature | Status | Notes |
| --- | --- | --- |
| NDR import, manual and scheduled | Implemented | Polls every 5 minutes by default |
| Chat in English, Hinglish, Hindi and Tamil | Implemented | Fixed reply templates |
| Reschedule, address update, prepaid switch, RTO | Implemented | Validated by the backend before writing |
| Pincode serviceability check | Implemented | Rejects if it cannot be verified |
| Idempotent write-back with audit record | Implemented | |
| Opt-out on STOP | Implemented | |
| One reminder, then human handover | Implemented | Timers are lost on restart |
| Ops console: takeover, release, resolve, manual actions | Implemented | |
| Metrics dashboard | Implemented | Rupee figures use assumed unit costs |
| Brand settings | Partial | Tone is saved but does not change replies |
| Evaluation hooks | Implemented | One TMS key per deployment |
| Authentication | Not implemented | |
| TMS webhook | Not implemented | Polling is used |

## 4. Application screens

| Screen | What it does |
| --- | --- |
| Ops Console | Lists and filters conversations; shows messages, shipment details, timeline and write-backs; takeover and manual actions |
| Customer Chat | WhatsApp-style chat simulator for the customer side |
| NDR Queue | Imports NDRs from the TMS, lists them and checks pincodes |
| Metrics | Contacted, resolved, rescued %, resolve time, cost per rescue, charts and safety counters |
| Brands | Sets each brand's tone and active flag |

## 5. Tech stack and repository layout

| Layer | Technology | Hosting |
| --- | --- | --- |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, Recharts | Vercel |
| Backend | Java 21, Spring Boot 4, JPA, Flyway | Render (Docker) |
| Agent | Python 3.12, FastAPI, LangGraph, Groq | Render (Docker) |
| Database | PostgreSQL 18 | Neon |

    backend/         REST API, business rules, TMS client, database migrations
    agent_service/   conversation agent, evaluation hooks, tests and sample replay
    frontend/        web app

## 6. Local setup

Prerequisites: Java 21, Python 3.12, Node.js with npm, Docker. Commands are PowerShell; on macOS or Linux use `./mvnw`, `source .venv/bin/activate` and `cp`.

**Database**

    docker run -d --name dellivery-postgres -p 5432:5432 -e POSTGRES_DB=dellivery -e POSTGRES_USER=dellivery -e POSTGRES_PASSWORD=<password> postgres:18

**Backend (port 8080)**

    cd backend
    copy .env.example .env      # set DATABASE_PASSWORD and TMS_API_KEY
    $env:JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Kolkata"
    .\mvnw.cmd spring-boot:run

**Agent (port 8000)**

    cd agent_service
    python -m venv .venv
    .venv\Scripts\activate
    pip install -r requirements.txt
    copy .env.example .env      # use the same TMS_API_KEY as the backend
    uvicorn app.main:app --port 8000 --workers 1

**Frontend (port 5173)**

    cd frontend
    npm install
    npm run dev

**Import failed deliveries**

    curl.exe -X POST "http://localhost:8080/api/v1/ndrs/sync?status=open"

A sandbox key is created with `POST /v1/sandbox/tenants` on https://d2fx6o52qv8n2b.cloudfront.net.

## 7. Environment variables

Each service has a `.env.example`. Never commit real values.

| Service | Variable | Purpose |
| --- | --- | --- |
| Backend | `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | PostgreSQL connection (JDBC URL) |
| Backend | `TMS_BASE_URL`, `TMS_API_KEY` | Courier TMS access |
| Backend | `CORS_ALLOWED_ORIGINS` | Allowed frontend origins, comma-separated |
| Backend | `NDR_POLL_INITIAL_DELAY_MS`, `NDR_POLL_INTERVAL_MS` | Polling schedule |
| Agent | `BACKEND_BASE_URL` | Backend address |
| Agent | `TMS_BASE_URL`, `TMS_API_KEY` | Same values as the backend |
| Agent | `GROQ_API_KEY`, `GROQ_MODEL` | Optional; rules only when empty |
| Agent | `ENABLE_EVAL_HOOKS` | Turns on `/api/eval/*` |
| Agent | `CORS_ALLOWED_ORIGINS` | Allowed frontend origins |
| Agent | `REMINDER_SECONDS`, `WRITE_RETRY_SECONDS` | Reminder and retry timing |
| Frontend | `VITE_BACKEND_URL`, `VITE_AGENT_URL` | Empty locally; full URLs when deployed |

## 8. API reference

### Agent service

| Method and path | Body | Returns |
| --- | --- | --- |
| `POST /api/agent/conversations` | `{"awb"}` | `{"conversation_id","messages":[{"text"}]}` |
| `POST /api/agent/conversations/{id}/messages` | `{"text"}` | `{"messages":[{"text"}]}` |
| `POST /api/eval/conversations` | `{"awb","tms_api_key"}` | Same as chat start |
| `POST /api/eval/conversations/{id}/messages` | `{"text"}` | Same as chat message |
| `GET /health` | | `{"status":"ok"}` |

The eval routes need `ENABLE_EVAL_HOOKS=true`. A different `tms_api_key` returns HTTP 409.

### Backend

| Method and path | Purpose |
| --- | --- |
| `GET /api/v1/system/status` | Service status |
| `POST /api/v1/ndrs/sync?status=open\|closed\|all` | Import NDRs |
| `GET /api/v1/ops/ndrs` | List NDRs |
| `GET /api/v1/ops/conversations` | List conversations |
| `GET /api/v1/ops/metrics` | Dashboard metrics |
| `POST /api/v1/conversations` | Create or fetch the active conversation |
| `GET /api/v1/conversations/{id}` | Conversation details |
| `GET`, `POST /api/v1/conversations/{id}/messages` | Read or add messages |
| `POST /api/v1/conversations/{id}/takeover`, `/release`, `/resolve`, `/reminder` | Control a conversation |
| `GET /api/v1/shipments/{awb}` | Shipment details |
| `GET /api/v1/shipments/{awb}/timeline`, `/writebacks` | Audit history |
| `POST /api/v1/shipments/{awb}/actions` | Validated write-back |
| `GET /api/v1/pincodes/{pincode}` | Pincode check |
| `GET /api/v1/brands`, `PATCH /api/v1/brands/{id}` | Brand settings |

## 9. Tests

    cd backend;        .\mvnw.cmd test            # needs PostgreSQL
    cd agent_service;  python -m pytest -q         # uses fakes
    python -m evals.run_samples <path>/sample_conversations.jsonl   # run from agent_service

The sample conversations are not committed. An earlier rules-only run was recorded as 298/300. The rules were written after reading those samples, so accuracy on new wording is likely lower.

## 10. Deployment

Deploy in this order, because each step needs the previous URL.

| Step | Host | Root directory | Health check |
| --- | --- | --- | --- |
| 1. Database | Neon (direct connection string, not pooled) | | |
| 2. Backend | Render, Docker | `backend` | `/actuator/health` |
| 3. Agent | Render, Docker, one instance | `agent_service` | `/health` |
| 4. Frontend | Vercel, Vite preset | `frontend` | |

After step 4, set `CORS_ALLOWED_ORIGINS` on both Render services to the Vercel URL, without a trailing slash.

## 11. Known limitations

- No authentication: anyone with a URL can read and change sandbox data.
- Agent sessions and reminder timers are held in memory.
- One TMS tenant per deployment.
- Brand tone is not applied to replies.

## 12. AI usage log

| Date | Tool | Used for | Verification |
| --- | --- | --- | --- |
| 27 Dec 2026 | Claude | Production configuration, CORS changes, backend Dockerfile, Maven mirror, deployment guidance | Render build and health endpoints |
| 27 Dec 2026 | Claude | Drafting README.md and ARCHITECTURE.md from the code | TODO: author review |
| TODO | TODO: other AI tools | TODO: planning, backend, agent, frontend | TODO |
