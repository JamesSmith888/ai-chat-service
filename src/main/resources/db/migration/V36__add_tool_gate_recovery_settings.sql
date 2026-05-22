-- Add Tier-2 runtime knobs for generic Tool Gate Recovery.

INSERT INTO system_settings (setting_key, setting_value, category, value_type, description) VALUES
    ('tool_gate_recovery_enabled',        'true', 'agent_loop', 'bool',  'Allow the Agent to request temporary visibility for tools hidden only by soft tool-gate rules'),
    ('tool_gate_max_tools_per_request',   '3',    'agent_loop', 'int',   'Maximum hidden tools the Agent may request in one Tool Gate Recovery call (1-10)'),
    ('tool_gate_max_approvals_per_turn',  '6',    'agent_loop', 'int',   'Maximum soft-gated tool schemas that may be revealed in one Agent turn (0-30)'),
    ('tool_gate_catalog_max_results',     '12',   'agent_loop', 'int',   'Maximum entries returned by search_tool_catalog (3-50)'),
    ('tool_gate_judge_timeout_seconds',   '20.0', 'agent_loop', 'float', 'Timeout for the isolated Tool Gate judge in seconds (5-60)'),
    ('tool_gate_min_confidence',          '0.7',  'agent_loop', 'float', 'Minimum Tool Gate judge confidence required to reveal a soft-gated tool schema (0-1)')
ON CONFLICT (setting_key) DO NOTHING;