-- Engagement context: care-team time per patient for RPM treatment-management codes (99457 / 99470).
-- Minutes and channel only, no clinical free text (minimum-necessary PHI).
CREATE TABLE care_touch (
    id              UUID PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    patient_id      UUID         NOT NULL REFERENCES patient(id),
    occurred_at     TIMESTAMPTZ  NOT NULL,
    minutes         INTEGER      NOT NULL CHECK (minutes BETWEEN 1 AND 240),
    interactive     BOOLEAN      NOT NULL,
    channel         VARCHAR(20)  NOT NULL,           -- PHONE, VIDEO, SMS, PORTAL
    logged_by       VARCHAR(120) NOT NULL
);
CREATE INDEX ix_care_touch_period ON care_touch (tenant_id, occurred_at);

-- Counting reading days per billing period scans observations by tenant and time.
CREATE INDEX ix_obs_tenant_time ON observation (tenant_id, effective_at);
