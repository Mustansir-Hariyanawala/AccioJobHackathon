
-- ==========================================
-- V1: INITIAL DELLIVERY DATABASE SCHEMA
-- ==========================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ==========================================
-- BRANDS
-- ==========================================

CREATE TABLE brands (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    name VARCHAR(150) NOT NULL UNIQUE,
    tone VARCHAR(50) NOT NULL DEFAULT 'friendly',

    active BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ==========================================
-- SHIPMENTS
-- ==========================================

CREATE TABLE shipments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    brand_id UUID REFERENCES brands(id),

    awb VARCHAR(100) NOT NULL UNIQUE,

    customer_name VARCHAR(150),
    customer_phone VARCHAR(30),
    preferred_language VARCHAR(30),

    address_line1 VARCHAR(500),
    landmark VARCHAR(255),
    city VARCHAR(100),
    pincode VARCHAR(10),

    payment_mode VARCHAR(30),
    cod_amount NUMERIC(12,2),

    shipment_status VARCHAR(50) NOT NULL DEFAULT 'UNKNOWN',

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_shipments_brand_id ON shipments(brand_id);
CREATE INDEX idx_shipments_status ON shipments(shipment_status);

-- ==========================================
-- NDR EVENTS
-- ==========================================

CREATE TABLE ndr_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    tms_ndr_id VARCHAR(100) NOT NULL UNIQUE,

    shipment_id UUID NOT NULL REFERENCES shipments(id),

    reason_code VARCHAR(100) NOT NULL,
    courier_remark TEXT,

    attempt_no INTEGER NOT NULL DEFAULT 1,
    attempted_at TIMESTAMPTZ,

    processing_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',

    source_status VARCHAR(30) NOT NULL DEFAULT 'open',

    raw_payload JSONB,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ndr_shipment_id ON ndr_events(shipment_id);
CREATE INDEX idx_ndr_processing_status ON ndr_events(processing_status);
CREATE INDEX idx_ndr_attempted_at ON ndr_events(attempted_at);
CREATE INDEX idx_ndr_reason_code ON ndr_events(reason_code);

-- ==========================================
-- CONVERSATIONS
-- ==========================================

CREATE TABLE conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    shipment_id UUID NOT NULL REFERENCES shipments(id),

    language VARCHAR(30),

    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',

    owner_type VARCHAR(30) NOT NULL DEFAULT 'AI',

    reminder_sent BOOLEAN NOT NULL DEFAULT FALSE,

    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_conversations_shipment_id
    ON conversations(shipment_id);

CREATE INDEX idx_conversations_status
    ON conversations(status);

-- ==========================================
-- MESSAGES
-- ==========================================

CREATE TABLE messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    conversation_id UUID NOT NULL REFERENCES conversations(id),

    sender VARCHAR(30) NOT NULL,

    content TEXT NOT NULL,

    language VARCHAR(30),

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_messages_conversation_id
    ON messages(conversation_id);

-- ==========================================
-- SHIPMENT TIMELINE
-- ==========================================

CREATE TABLE timeline_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    shipment_id UUID NOT NULL REFERENCES shipments(id),

    event_type VARCHAR(100) NOT NULL,

    actor_type VARCHAR(30) NOT NULL,

    description TEXT,

    metadata JSONB,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_timeline_shipment_id_created
    ON timeline_events(shipment_id, created_at);

-- ==========================================
-- TMS WRITEBACK OPERATIONS
-- ==========================================

CREATE TABLE writeback_operations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    shipment_id UUID NOT NULL REFERENCES shipments(id),

    operation_type VARCHAR(50) NOT NULL,

    idempotency_key VARCHAR(150) NOT NULL UNIQUE,

    request_payload JSONB NOT NULL,

    response_payload JSONB,

    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',

    attempt_count INTEGER NOT NULL DEFAULT 0,

    last_error TEXT,

    next_retry_at TIMESTAMPTZ,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_writeback_status
    ON writeback_operations(status);

CREATE INDEX idx_writeback_shipment
    ON writeback_operations(shipment_id);

-- ==========================================
-- TMS POLLING STATE
-- ==========================================

CREATE TABLE tms_sync_state (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    sync_name VARCHAR(100) NOT NULL UNIQUE,

    last_successful_sync_at TIMESTAMPTZ,

    last_page INTEGER,

    status VARCHAR(30) NOT NULL DEFAULT 'IDLE',

    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);