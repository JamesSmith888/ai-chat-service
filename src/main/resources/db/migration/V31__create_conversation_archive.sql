-- V31: Server-side conversation archive
--
-- Stores login-user chat transcripts separately from user_memories.  The memory
-- table remains the curated long-term fact/procedure store; these archive
-- tables are an on-demand searchable transcript layer for cross-session recall.

CREATE TABLE conversations (
    id           UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    thread_id    VARCHAR(64)  NOT NULL,
    title        VARCHAR(256) NOT NULL DEFAULT 'Untitled',
    workspace_id VARCHAR(128),
    source       VARCHAR(50)  NOT NULL DEFAULT 'chat',
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted_at   TIMESTAMPTZ,
    UNIQUE (user_id, thread_id)
);

CREATE INDEX idx_conversations_user_updated
    ON conversations (user_id, updated_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_conversations_user_thread
    ON conversations (user_id, thread_id);

CREATE TABLE conversation_messages (
    id                 UUID        NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    conversation_id    UUID        NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    user_id            BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    client_message_id  VARCHAR(128) NOT NULL,
    role               VARCHAR(20) NOT NULL CHECK (role IN ('user', 'assistant', 'system')),
    content            TEXT        NOT NULL DEFAULT '',
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    metadata           JSONB       NOT NULL DEFAULT '{}'::jsonb,
    tool_calls_summary JSONB       NOT NULL DEFAULT '[]'::jsonb,
    generated_images   JSONB       NOT NULL DEFAULT '[]'::jsonb,
    search_vector      TSVECTOR,
    UNIQUE (user_id, conversation_id, client_message_id)
);

CREATE INDEX idx_conversation_messages_conversation_created
    ON conversation_messages (conversation_id, created_at ASC);

CREATE INDEX idx_conversation_messages_user_created
    ON conversation_messages (user_id, created_at DESC);

CREATE INDEX idx_conversation_messages_generated_images
    ON conversation_messages USING GIN (generated_images);

CREATE INDEX idx_conversation_messages_metadata
    ON conversation_messages USING GIN (metadata);

CREATE INDEX idx_conversation_messages_search_vector
    ON conversation_messages USING GIN (search_vector);

CREATE INDEX idx_conversation_messages_user_fts
    ON conversation_messages (user_id)
    WHERE search_vector IS NOT NULL;

CREATE OR REPLACE FUNCTION trg_conversation_messages_search_vector()
RETURNS trigger AS $$
BEGIN
    NEW.search_vector := to_tsvector(
        'simple',
        COALESCE(NEW.content, '') || ' ' ||
        COALESCE(NEW.generated_images::text, '') || ' ' ||
        COALESCE(NEW.tool_calls_summary::text, '') || ' ' ||
        COALESCE(NEW.metadata::text, '')
    );
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trig_conversation_messages_fts
    BEFORE INSERT OR UPDATE OF content, generated_images, tool_calls_summary, metadata
    ON conversation_messages
    FOR EACH ROW
EXECUTE FUNCTION trg_conversation_messages_search_vector();