-- Device authorization table: tracks which controllers are authorized to access which desktop devices.
-- Supports same-account (owner == controller) and cross-account remote control.
CREATE TABLE device_authorizations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_user_id   BIGINT      NOT NULL REFERENCES users(id),
    controller_user_id BIGINT   NOT NULL REFERENCES users(id),
    device_id       VARCHAR(64) NOT NULL,
    device_name     VARCHAR(128),
    grant_type      VARCHAR(16) NOT NULL DEFAULT 'permanent',
    pairing_code    VARCHAR(8),
    expires_at      TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    revoked_at      TIMESTAMP WITH TIME ZONE,
    revoked_by      VARCHAR(16),
    CONSTRAINT chk_grant_type CHECK (grant_type IN ('once', 'temporary', 'permanent'))
);

-- Fast lookup: "which devices has this user authorized others to access?"
CREATE INDEX idx_device_auth_owner ON device_authorizations (owner_user_id, revoked_at);

-- Fast lookup: "which devices can this controller access?"
CREATE INDEX idx_device_auth_controller ON device_authorizations (controller_user_id, revoked_at);

-- Fast lookup by device_id (for authorization checks when routing tool calls)
CREATE INDEX idx_device_auth_device ON device_authorizations (device_id, revoked_at);

-- Unique active pairing code (only one active code per device at a time)
-- Note: expiry is checked at query time, not in index predicate (now() is not IMMUTABLE).
CREATE UNIQUE INDEX idx_device_auth_pairing_code ON device_authorizations (pairing_code)
    WHERE pairing_code IS NOT NULL AND revoked_at IS NULL;
