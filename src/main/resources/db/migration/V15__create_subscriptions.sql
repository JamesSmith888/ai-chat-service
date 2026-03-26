-- V15: Scheduled subscription push (in-app inbox / 站内信)
--
-- user_subscriptions  — each row is one user's scheduled content request.
-- push_notification_contents — the generated content inbox, one row per execution.

CREATE TABLE user_subscriptions (
    id               BIGSERIAL PRIMARY KEY,
    user_id          BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name             VARCHAR(100)  NOT NULL,
    prompt           TEXT          NOT NULL,
    frequency        VARCHAR(10)   NOT NULL DEFAULT 'DAILY'
                         CHECK (frequency IN ('DAILY', 'WEEKLY')),
    day_of_week      SMALLINT                             -- 0=Mon … 6=Sun; NULL for DAILY
                         CHECK (day_of_week BETWEEN 0 AND 6),
    hour_utc         SMALLINT      NOT NULL CHECK (hour_utc   BETWEEN 0 AND 23),
    minute_utc       SMALLINT      NOT NULL DEFAULT 0 CHECK (minute_utc BETWEEN 0 AND 59),
    enabled          BOOLEAN       NOT NULL DEFAULT TRUE,
    last_executed_at TIMESTAMPTZ,
    next_execute_at  TIMESTAMPTZ   NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_subscription_name UNIQUE (user_id, name)
);

CREATE INDEX idx_subscriptions_next_execute ON user_subscriptions (next_execute_at)
    WHERE enabled = TRUE;

-- ---------------------------------------------------------------------------

CREATE TABLE push_notification_contents (
    id              BIGSERIAL PRIMARY KEY,
    subscription_id BIGINT       REFERENCES user_subscriptions (id) ON DELETE SET NULL,
    user_id         BIGINT        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    title           VARCHAR(200)  NOT NULL,
    content         TEXT          NOT NULL,
    citations       JSONB         NOT NULL DEFAULT '[]',
    is_read         BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_push_content_user_created
    ON push_notification_contents (user_id, created_at DESC);
CREATE INDEX idx_push_content_unread
    ON push_notification_contents (user_id, is_read)
    WHERE is_read = FALSE;
