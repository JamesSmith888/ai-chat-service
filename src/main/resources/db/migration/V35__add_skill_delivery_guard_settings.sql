-- Add Tier-2 runtime knobs for Skill activation relevance and non-plan
-- preparation-only delivery continuation.

INSERT INTO system_settings (setting_key, setting_value, category, value_type, description) VALUES
    ('skill_activation_relevance_guard_enabled', 'true', 'agent_loop', 'bool', 'Reject domain-specific Skill activation when the current user request has no domain-term overlap'),
    ('skill_activation_relevance_min_overlap',   '1',    'agent_loop', 'int',  'Minimum current-request domain term overlap required to activate a domain-specific Skill (1-5)'),
    ('delivery_guard_max_continuations',         '1',    'draft',      'int',  'Max automatic continuation turns when a non-plan request only prepared context but did not deliver (0-5)'),
    ('delivery_guard_min_response_chars',        '200',  'draft',      'int',  'Minimum response length considered a real non-plan deliverable when no artifact was produced (50-2000)')
ON CONFLICT (setting_key) DO NOTHING;
