CREATE TABLE user_skills (
    id          UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id     BIGINT        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name        VARCHAR(64)   NOT NULL,
    description VARCHAR(1024) NOT NULL,
    body        TEXT          NOT NULL DEFAULT '',
    enabled     BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, name)
);

CREATE INDEX idx_user_skills_user_id ON user_skills(user_id);
