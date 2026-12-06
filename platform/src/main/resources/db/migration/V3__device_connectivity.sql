-- Connectivity watchdog: remember when a device was flagged as silent so we alert once, not every hour.
ALTER TABLE device ADD COLUMN connectivity_lost_at TIMESTAMPTZ;
CREATE INDEX ix_device_active_last_seen ON device (status, last_seen_at) WHERE status = 'ACTIVE';
