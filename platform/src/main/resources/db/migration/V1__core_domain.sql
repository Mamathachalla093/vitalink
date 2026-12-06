-- VitalLink core domain schema (multi-tenant SaaS: every aggregate carries tenant_id)

CREATE TABLE patient (
    id              UUID PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    mrn             VARCHAR(64)  NOT NULL,           -- medical record number (PHI)
    given_name      VARCHAR(120) NOT NULL,
    family_name     VARCHAR(120) NOT NULL,
    birth_date      DATE         NOT NULL,
    care_program    VARCHAR(40)  NOT NULL,           -- e.g. HEART_FAILURE, HYPERTENSION, COPD
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_patient_mrn UNIQUE (tenant_id, mrn)
);

CREATE TABLE device (
    id              UUID PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    serial_number   VARCHAR(80)  NOT NULL,
    device_type     VARCHAR(40)  NOT NULL,           -- PULSE_OXIMETER, BP_CUFF, WEIGHT_SCALE, ECG_PATCH
    firmware        VARCHAR(40),
    status          VARCHAR(20)  NOT NULL,           -- REGISTERED, ACTIVE, SUSPENDED, RETIRED
    patient_id      UUID REFERENCES patient(id),
    last_seen_at    TIMESTAMPTZ,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_device_serial UNIQUE (tenant_id, serial_number)
);

CREATE TABLE observation (
    id              UUID PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    patient_id      UUID         NOT NULL REFERENCES patient(id),
    device_id       UUID         NOT NULL REFERENCES device(id),
    loinc_code      VARCHAR(20)  NOT NULL,           -- FHIR-style coding, e.g. 59408-5 SpO2
    vital_sign      VARCHAR(30)  NOT NULL,
    value_numeric   DOUBLE PRECISION NOT NULL,
    unit            VARCHAR(20)  NOT NULL,
    effective_at    TIMESTAMPTZ  NOT NULL,
    ingested_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_obs_patient_time ON observation (tenant_id, patient_id, effective_at DESC);

CREATE TABLE clinical_alert (
    id              UUID PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    patient_id      UUID         NOT NULL REFERENCES patient(id),
    rule_code       VARCHAR(60)  NOT NULL,
    severity        VARCHAR(20)  NOT NULL,           -- INFO, WARNING, CRITICAL
    status          VARCHAR(20)  NOT NULL,           -- OPEN, ACKNOWLEDGED, RESOLVED
    message         TEXT         NOT NULL,
    raised_at       TIMESTAMPTZ  NOT NULL,
    acknowledged_by VARCHAR(120),
    acknowledged_at TIMESTAMPTZ,
    version         BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX ix_alert_open ON clinical_alert (tenant_id, status, raised_at DESC);

-- Transactional outbox: domain events are written in the same DB transaction as the
-- aggregate change and relayed to Kafka afterwards (no dual-write problem).
CREATE TABLE outbox_event (
    id              UUID PRIMARY KEY,
    aggregate_type  VARCHAR(60)  NOT NULL,
    aggregate_id    VARCHAR(80)  NOT NULL,
    event_type      VARCHAR(80)  NOT NULL,
    topic           VARCHAR(120) NOT NULL,
    payload         JSONB        NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at    TIMESTAMPTZ
);
CREATE INDEX ix_outbox_unpublished ON outbox_event (created_at) WHERE published_at IS NULL;
