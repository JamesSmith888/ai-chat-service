-- V32: Split structured conversation archive metadata out of generic metadata.
--
-- `metadata` is intentionally kept as a small allow-list message-state bag
-- (currently supplement fields only).  Searchable structured transcript data
-- lives in first-class JSONB columns so Python `session_search` can retrieve it
-- without receiving arbitrary client metadata.

ALTER TABLE conversation_messages
    ADD COLUMN IF NOT EXISTS citations JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS usage_metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS plan_metadata JSONB NOT NULL DEFAULT '{}'::jsonb;

UPDATE conversation_messages
SET citations = CASE
        WHEN metadata ? 'citations' AND jsonb_typeof(metadata -> 'citations') = 'array'
            THEN metadata -> 'citations'
        ELSE citations
    END,
    usage_metadata = CASE
        WHEN metadata ? 'usage' AND jsonb_typeof(metadata -> 'usage') = 'object'
            THEN metadata -> 'usage'
        ELSE usage_metadata
    END,
    plan_metadata = CASE
        WHEN metadata ? 'planMetadata' AND jsonb_typeof(metadata -> 'planMetadata') = 'object'
            THEN metadata -> 'planMetadata'
        WHEN metadata ? 'planSteps'
            THEN jsonb_build_object('planSteps', metadata -> 'planSteps')
        ELSE plan_metadata
    END,
    metadata = metadata - 'citations' - 'usage' - 'planMetadata' - 'planSteps' - 'activatedSkills' - 'totalDurationMs';

CREATE INDEX IF NOT EXISTS idx_conversation_messages_citations
    ON conversation_messages USING GIN (citations);

CREATE OR REPLACE FUNCTION trg_conversation_messages_search_vector()
RETURNS trigger AS $$
BEGIN
    NEW.search_vector := to_tsvector(
        'simple',
        COALESCE(NEW.content, '') || ' ' ||
        COALESCE(NEW.generated_images::text, '') || ' ' ||
        COALESCE(NEW.citations::text, '') || ' ' ||
        COALESCE(NEW.tool_calls_summary::text, '') || ' ' ||
        COALESCE(NEW.usage_metadata::text, '') || ' ' ||
        COALESCE(NEW.plan_metadata::text, '') || ' ' ||
        COALESCE(NEW.metadata::text, '')
    );
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trig_conversation_messages_fts ON conversation_messages;
CREATE TRIGGER trig_conversation_messages_fts
    BEFORE INSERT OR UPDATE OF content, generated_images, citations, tool_calls_summary, usage_metadata, plan_metadata, metadata
    ON conversation_messages
    FOR EACH ROW
EXECUTE FUNCTION trg_conversation_messages_search_vector();

UPDATE conversation_messages
SET search_vector = to_tsvector(
    'simple',
    COALESCE(content, '') || ' ' ||
    COALESCE(generated_images::text, '') || ' ' ||
    COALESCE(citations::text, '') || ' ' ||
    COALESCE(tool_calls_summary::text, '') || ' ' ||
    COALESCE(usage_metadata::text, '') || ' ' ||
    COALESCE(plan_metadata::text, '') || ' ' ||
    COALESCE(metadata::text, '')
);