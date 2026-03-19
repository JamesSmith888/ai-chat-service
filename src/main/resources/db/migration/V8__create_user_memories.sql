-- V8: User long-term memory store
-- Stores per-user memories across all conversation threads.
-- Supports five memory types: profile, note, episodic, procedural, summary.
-- Embeddings are stored as float8[] to support variable dimensions across providers.
-- Cosine similarity is implemented via a custom PL/pgSQL function.

-- Enable pgvector extension if present (Supabase includes it by default).
-- We use float8[] rather than the pgvector vector type because:
--   - Different LLM providers produce different embedding dimensions
--   - A single user may change providers over time
--   - float8[] + custom SQL function avoids dimension mismatch errors
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Cosine similarity helper function for semantic search over float8[] columns.
-- Returns a value in [-1, 1]; higher is more similar.
CREATE OR REPLACE FUNCTION cosine_similarity(a float8[], b float8[])
RETURNS float8 AS $$
DECLARE
    dot_product float8 := 0;
    norm_a      float8 := 0;
    norm_b      float8 := 0;
    i           int;
    len         int;
BEGIN
    len := array_length(a, 1);
    IF len IS NULL OR len != array_length(b, 1) THEN
        RETURN 0;
    END IF;
    FOR i IN 1..len LOOP
        dot_product := dot_product + a[i] * b[i];
        norm_a      := norm_a      + a[i] * a[i];
        norm_b      := norm_b      + b[i] * b[i];
    END LOOP;
    IF norm_a = 0 OR norm_b = 0 THEN
        RETURN 0;
    END IF;
    RETURN dot_product / (sqrt(norm_a) * sqrt(norm_b));
END;
$$ LANGUAGE plpgsql IMMUTABLE STRICT;

CREATE TABLE user_memories (
    id             UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id        BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    -- "profile" | "note" | "episodic" | "procedural" | "summary"
    memory_type    VARCHAR(50)  NOT NULL,
    -- Sub-grouping: "main" for singletons, thread_id for summaries, uuid for collections
    namespace      VARCHAR(255) NOT NULL DEFAULT 'main',
    -- Unique key within (user_id, memory_type, namespace)
    mem_key        VARCHAR(255) NOT NULL,
    -- JSON document holding the memory content (structure depends on memory_type)
    value          JSONB        NOT NULL,
    -- Float vector representation for semantic search; NULL if provider lacks embedding API
    embedding      float8[],
    -- Dimension of the embedding vector; needed to filter mismatched embeddings
    embedding_dims INT,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, memory_type, namespace, mem_key)
);

-- Primary lookup: fetch all memories of a given type for a user
CREATE INDEX idx_user_memories_user_type    ON user_memories(user_id, memory_type);
-- Accelerate JSONB content filtering
CREATE INDEX idx_user_memories_value_gin    ON user_memories USING GIN (value);
-- Partial index for active (non-null) embeddings to speed up similarity queries
CREATE INDEX idx_user_memories_embedding    ON user_memories(user_id, memory_type)
    WHERE embedding IS NOT NULL;
