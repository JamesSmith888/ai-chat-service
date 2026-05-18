-- V34: Global system-level admin settings.
--
-- Unlike ``user_preferences`` (V29) which stores per-user knobs,
-- ``system_settings`` stores platform-wide configuration that an admin
-- adjusts via the Flutter admin UI.  The Python agent reads these at
-- startup (and periodically) to overlay onto its env-var defaults.
--
-- Design:
--   * Single-row-per-key, no user_id dimension.
--   * ``updated_by`` tracks which admin last changed the value; nullable
--     for the seed values inserted below.
--   * ``category`` allows the Flutter UI to group settings visually and
--     the internal bulk-read endpoint to filter by category.
--   * ``value_type`` hint lets the UI render the appropriate input widget
--     (int / float / bool / enum / string).
--   * ``description`` is operator-facing documentation.

CREATE TABLE IF NOT EXISTS system_settings
(
    setting_key   VARCHAR(64)  NOT NULL PRIMARY KEY,
    setting_value VARCHAR(512) NOT NULL,
    category      VARCHAR(32)  NOT NULL DEFAULT 'general',
    value_type    VARCHAR(16)  NOT NULL DEFAULT 'string',
    description   VARCHAR(512),
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by    BIGINT       REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_system_settings_category
    ON system_settings (category);

COMMENT ON TABLE system_settings IS
    'Global admin-tunable runtime knobs. Python agent reads these to overlay onto env-var defaults.';

-- ═══════════════════════════════════════════════════════════════════════════
-- Seed default values for all Tier-2 runtime knobs.
-- These match the Python ``app/config.py`` field defaults exactly.
-- ═══════════════════════════════════════════════════════════════════════════

INSERT INTO system_settings (setting_key, setting_value, category, value_type, description) VALUES
    ('max_tool_rounds',                     '25',         'agent_loop',    'int',    'Base tool-call round limit per Agent.iter() (1-100)'),
    ('non_plan_max_tool_rounds',            '8',          'agent_loop',    'int',    'Non-plan-path tool budget, min(max_tool_rounds, this) (4-50)'),
    ('web_search_max_concurrent',           '3',          'agent_loop',    'int',    'Per-turn concurrent web_search cap (1-10)'),
    ('tool_deny_rules',                     '',           'agent_loop',    'string', 'Comma-separated tool name glob patterns to deny'),
    ('skill_context_tool_narrowing_enabled','true',       'agent_loop',    'bool',   'Suppress irrelevant tool groups when a Skill declares allowedTools'),
    ('tool_output_compression_enabled',     'true',       'tools',         'bool',   'Terminal output compression master switch'),
    ('tool_output_compression_level',       'aggressive', 'tools',         'enum',   'off | basic | aggressive'),
    ('plan_step_failed_action',             'skip',       'plan',          'enum',   'abort | skip | retry_once'),
    ('plan_step_tool_budget_simple',        '8',          'plan',          'int',    'Simple step tool budget (2-50)'),
    ('plan_step_tool_budget_medium',        '18',         'plan',          'int',    'Medium step tool budget (4-50)'),
    ('plan_step_tool_budget_complex',       '35',         'plan',          'int',    'Complex step tool budget (8-50)'),
    ('plan_end_state_eval_enabled',         'true',       'plan',          'bool',   'End-state plan summariser master switch'),
    ('draft_max_continuations',             '10',         'draft',         'int',    'Max draft-continuation turns (1-50)'),
    ('default_approval_mode',               'manual',     'approval',      'enum',   'manual | conservative | permissive'),
    ('hitl_pending_ttl_seconds',            '1800',       'approval',      'int',    'Outstanding HITL interrupt TTL seconds (60-86400)'),
    ('checkpoint_ttl_hours',                '48',         'checkpoint',    'int',    'Checkpoint data retention hours (1-8760)'),
    ('subagent_enabled',                    'true',       'subagent',      'bool',   'Research sub-agent master switch'),
    ('subagent_max_iterations',             '25',         'subagent',      'int',    'Sub-agent tool-round budget (2-40)'),
    ('subagent_timeout_seconds',            '120',        'subagent',      'int',    'Sub-agent wall-clock timeout seconds (30-600)'),
    ('context_window_slide_threshold',      '0.6',        'context',       'float',  'Tail-sliding compaction trigger fraction (0.3-0.9)'),
    ('context_window_critical_threshold',   '0.85',       'context',       'float',  'Mid-turn hard-break threshold (0.6-0.95)')
ON CONFLICT (setting_key) DO NOTHING;
