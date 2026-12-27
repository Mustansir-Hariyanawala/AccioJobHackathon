# Architecture

## Contents

1. Overview
2. System diagram
3. Components and responsibilities
4. Data flows
5. Conversation rules
6. Data model
7. Reliability, safety and privacy
8. Design decisions and trade-offs
9. Deliberately not built

## 1. Overview

Dellivery NDR Rescue resolves failed deliveries through a chat with the customer. It has four deployed parts: a React web app, a Spring Boot backend, a Python conversation agent and a PostgreSQL database. It integrates with the courier's TMS sandbox and, optionally, Groq for intent classification.

## 2. System diagram

```mermaid
flowchart LR
  subgraph Vercel
    UI["React web app"]
  end
  subgraph Render
    AG["Agent: FastAPI + LangGraph"]
    BE["Backend: Spring Boot"]
  end
  DB[("PostgreSQL on Neon")]
  TMS["Courier TMS sandbox"]
  LLM["Groq LLM"]

  UI -->|customer chat| AG
  UI -->|ops console and history| BE
  AG -->|messages and actions| BE
  BE -->|read and write| DB
  BE -->|NDR import and write-back| TMS
  AG -->|read only: NDR and pincode| TMS
  AG -->|masked text| LLM
```

## 3. Components and responsibilities

| Component | Owns | Never does |
| --- | --- | --- |
| Web app | Display and user input | Calls the TMS or database, holds a secret |
| Backend | Data, business rules, TMS writes, idempotency, timeline, opt-out, AI/human ownership | Interprets free text |
| Agent | Intent, next step, reply text, reminder | Writes to the TMS or database |
| Database | System of record | |

Backend layers: controllers, services, business rules, TMS integration (client, rate limiter, retry, scheduler) and repositories.

Agent modules: `api` (routes), `agent` (parser, graph, session, service, templates), `clients` (backend, TMS, Groq) and `safety` (masking).

## 4. Data flows

### 4.1 NDR import

```mermaid
sequenceDiagram
  participant S as Scheduler or operator
  participant BE as Backend
  participant TMS
  participant DB as PostgreSQL
  S->>BE: start sync
  loop each page
    BE->>TMS: get NDRs (rate limited, with retry)
    TMS-->>BE: page of records
    BE->>DB: upsert brands, shipments, NDR events
  end
```

### 4.2 Customer turn and write-back

```mermaid
sequenceDiagram
  participant C as Customer
  participant AG as Agent
  participant BE as Backend
  participant DB as PostgreSQL
  participant TMS
  C->>AG: message
  AG->>BE: save customer message
  AG->>AG: rules, then Groq if allowed
  AG->>BE: save reply asking to confirm
  AG-->>C: confirm?
  C->>AG: yes
  AG->>BE: save message, request action
  BE->>BE: validate business rules
  BE->>DB: record operation with idempotency key
  BE->>TMS: write with the same key
  TMS-->>BE: result
  BE->>DB: update operation, shipment, timeline
  BE-->>AG: SUCCEEDED
  AG->>BE: save final reply, resolve
  AG-->>C: done
```

If a write's outcome is unknown, the agent waits and resends the same request once. If it still fails, the conversation is handed to a human.

## 5. Conversation rules

| NDR reason | Possible outcome |
| --- | --- |
| `CUSTOMER_NOT_REACHABLE` | `SCHEDULE_REATTEMPT` |
| `FUTURE_DELIVERY_REQUESTED` | `SCHEDULE_REATTEMPT` |
| `COD_NOT_READY` | `SCHEDULE_REATTEMPT` or `SWITCH_TO_PREPAID` |
| `ADDRESS_ISSUE` | `UPDATE_ADDRESS` |
| `CUSTOMER_REFUSED` | `CONFIRM_RTO`, or handover if they want delivery |

- Actions are confirmed with the customer before writing. A "yes" to the opening question of a refusal case counts as confirmation of the return.
- Reattempts: today to three days ahead, no Sundays, morning, afternoon or evening.
- Address updates need a street line, landmark and serviceable 6-digit pincode.
- Requests for money get a polite refusal. Abusive messages close the chat politely.
- After three messages the agent cannot act on, a human takes over.
- A silent customer gets one reminder (after 10 minutes by default), then a human takes over.

## 6. Data model

```mermaid
erDiagram
  brands |o--o{ shipments : has
  shipments ||--o{ ndr_events : has
  shipments ||--o{ conversations : has
  conversations ||--o{ messages : contains
  shipments ||--o{ timeline_events : records
  shipments ||--o{ writeback_operations : records

  brands {
    uuid id PK
    varchar name UK
    varchar tone
    boolean active
  }
  shipments {
    uuid id PK
    uuid brand_id FK
    varchar awb UK
    varchar customer_name
    varchar customer_phone
    varchar preferred_language
    varchar address_line1
    varchar landmark
    varchar city
    varchar pincode
    varchar payment_mode
    numeric cod_amount
    varchar shipment_status
    boolean customer_opted_out
  }
  ndr_events {
    uuid id PK
    varchar tms_ndr_id UK
    uuid shipment_id FK
    varchar reason_code
    text courier_remark
    int attempt_no
    timestamptz attempted_at
    varchar processing_status
    varchar source_status
    jsonb raw_payload
  }
  conversations {
    uuid id PK
    uuid shipment_id FK
    varchar language
    varchar status
    varchar owner_type
    boolean reminder_sent
    timestamptz started_at
    timestamptz resolved_at
  }
  messages {
    uuid id PK
    uuid conversation_id FK
    varchar sender
    text content
    varchar language
    timestamptz created_at
  }
  timeline_events {
    uuid id PK
    uuid shipment_id FK
    varchar event_type
    varchar actor_type
    text description
    jsonb metadata
    timestamptz created_at
  }
  writeback_operations {
    uuid id PK
    uuid shipment_id FK
    varchar operation_type
    varchar idempotency_key UK
    jsonb request_payload
    jsonb response_payload
    varchar status
    int attempt_count
    text last_error
    timestamptz next_retry_at
  }
  tms_sync_state {
    uuid id PK
    varchar sync_name UK
    timestamptz last_successful_sync_at
    int last_page
    varchar status
  }
```

Most tables also carry `created_at` and `updated_at`. A partial unique index allows only one active conversation per shipment. Flyway manages the schema.

## 7. Reliability, safety and privacy

| Concern | Measure |
| --- | --- |
| Duplicate writes | Key hashed from the request; the operation is saved before calling the TMS |
| TMS errors | Retries on 429, 5xx and network errors, honouring `Retry-After` |
| TMS rate limit | Backend capped at 25 requests a minute |
| Bad pincode | Fails closed if it cannot be verified |
| False promises | All replies are fixed templates |
| Personal data | Phone numbers, emails and the customer's name are masked before Groq; address cases are not sent; phones are masked in the ops API |
| Opt-out | Saved locally first, then synced to the TMS |

## 8. Design decisions and trade-offs

### Only the backend writes
**Why:** business rules, idempotency and audit live in one place. **Cost:** an extra network hop.

### Fixed reply templates
**Why:** the model cannot invent a refund or discount. **Cost:** less natural replies, and brand tone is not applied.

### Rules first, LLM only for intent
**Why:** cheaper, and the agent still works without Groq. **Cost:** unfamiliar phrasing can be missed.

### Agent sessions in memory
**Why:** simple. **Cost:** one instance only; a restart loses partial answers and pending reminders.

### In-memory rate limiter
**Why:** no extra infrastructure. **Cost:** not shared across instances, and the agent's TMS reads are not counted.

### Polling instead of webhooks
**Why:** no public callback to secure. **Cost:** new NDRs appear with a delay.

### Separate hosting per part
**Why:** each deploys independently. **Cost:** CORS setup, and free services sleep.

## 9. Deliberately not built

| Item | Note |
| --- | --- |
| Authentication | Needed before using real customer data |
| Real WhatsApp integration | The web chat simulates it |
| Multiple TMS tenants | One key per deployment |
| Persistent job queue | Needed for reliable reminders at scale |
