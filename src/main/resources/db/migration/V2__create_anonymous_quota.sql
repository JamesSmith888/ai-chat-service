CREATE TABLE anonymous_quotas (
    device_id   VARCHAR(64)  NOT NULL PRIMARY KEY,
    message_count INT        NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
