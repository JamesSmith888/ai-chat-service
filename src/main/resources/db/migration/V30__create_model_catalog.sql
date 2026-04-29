-- V30: model_catalog 字典表 + unknown observations
-- 替换 ai-chat-agent/app/llm/context_windows.py::_TABLE 在运行时的角色;
-- Python 端的 _TABLE 降级为 offline bootstrap fallback.
--
-- 设计参见: ai-chat-service/AGENTS.md「模型字典 (model_catalog)」与
-- ai-chat-agent/docs/CODING_STANDARDS.md 约束 #57 (重写为四层解析链).
--
-- 红线:
--   * 与 user_api_configs.context_window (L1 user override) 完全正交; 该列保留.
--   * pattern_type ∈ {prefix, regex, exact}; priority 数字小者先匹配.
--   * source ∈ {official_doc, community_inferred, user_reported}; SSE 层映射回
--     ModelInfo.context_window_source 7 态.
--   * unique(provider, pattern, pattern_type) 防重复.

CREATE TABLE model_catalog (
    id              BIGSERIAL    PRIMARY KEY,
    provider        VARCHAR(64)  NOT NULL,
    pattern         VARCHAR(255) NOT NULL,
    pattern_type    VARCHAR(16)  NOT NULL DEFAULT 'prefix',
    context_window  INTEGER      NOT NULL,
    source          VARCHAR(32)  NOT NULL DEFAULT 'official_doc',
    priority        INTEGER      NOT NULL DEFAULT 100,
    notes           TEXT,
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_by      VARCHAR(128),

    CONSTRAINT model_catalog_pattern_type_chk
        CHECK (pattern_type IN ('prefix', 'regex', 'exact')),
    CONSTRAINT model_catalog_source_chk
        CHECK (source IN ('official_doc', 'community_inferred', 'user_reported')),
    CONSTRAINT model_catalog_context_window_chk
        CHECK (context_window > 0 AND context_window <= 20000000),
    CONSTRAINT model_catalog_priority_chk
        CHECK (priority >= 0 AND priority <= 10000),
    CONSTRAINT model_catalog_unique_pattern
        UNIQUE (provider, pattern, pattern_type)
);

CREATE INDEX idx_model_catalog_provider_enabled_priority
    ON model_catalog (provider, enabled, priority);

COMMENT ON TABLE  model_catalog                  IS '模型 context window 字典 (L3); 由运维通过 SQL/Admin REST 维护.';
COMMENT ON COLUMN model_catalog.provider         IS 'provider 标识, 与 LLM_PROVIDER 取值一致 (deepseek/openai/...).';
COMMENT ON COLUMN model_catalog.pattern          IS '匹配模式; pattern_type=prefix 时大小写不敏感前缀匹配; regex 时按 PCRE 编译.';
COMMENT ON COLUMN model_catalog.pattern_type     IS '匹配类型: prefix/regex/exact.';
COMMENT ON COLUMN model_catalog.context_window   IS '模型最大上下文 token 数.';
COMMENT ON COLUMN model_catalog.source           IS '数据来源: official_doc/community_inferred/user_reported.';
COMMENT ON COLUMN model_catalog.priority         IS '匹配优先级 (数字小者先): prefix 默 100, regex 默 200, exact 默 50.';
COMMENT ON COLUMN model_catalog.notes            IS '运维备注 (官方文档 URL / 决策日期等).';

-- ==========================================================================
-- unknown observations: 运行时未命中字典的 (provider, model) 上报聚合
-- ==========================================================================

CREATE TABLE model_catalog_unknown_observations (
    id                 BIGSERIAL    PRIMARY KEY,
    provider           VARCHAR(64)  NOT NULL,
    model              VARCHAR(255) NOT NULL,
    observation_count  BIGINT       NOT NULL DEFAULT 1,
    first_seen         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    last_seen          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT model_catalog_unknown_unique
        UNIQUE (provider, model)
);

CREATE INDEX idx_model_catalog_unknown_last_seen
    ON model_catalog_unknown_observations (last_seen DESC);

COMMENT ON TABLE  model_catalog_unknown_observations IS '运行时 context window 解析 unknown 的聚合; 运维 PR 合入字典前的输入.';
COMMENT ON COLUMN model_catalog_unknown_observations.observation_count IS '原子 INSERT ... ON CONFLICT DO UPDATE 累加; 见 ai-chat-service AGENTS.md 核心约束 #9.';

-- ==========================================================================
-- Seed: 初始字典数据
-- 数据来源 (2026-04-28 联网验证):
--   * DeepSeek 官方     https://api-docs.deepseek.com/quick_start/pricing
--   * Aliyun Bailian    https://help.aliyun.com/zh/model-studio/getting-started/models
--                       (Qwen / Kimi / GLM / MiniMax / DeepSeek 转售页)
--   * Google Gemini     https://ai.google.dev/gemini-api/docs/models
--   * 公开稳定知识      OpenAI / Anthropic 主流模型 (后续单独 PR 验证 source=user_reported)
--
-- 优先级约定:
--   * exact      → 50  (精确命中最先)
--   * prefix     → 100 (默认)
--   * regex      → 200 (兜底; 含关键词推断)
-- ==========================================================================

-- ----- DeepSeek -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('deepseek', 'deepseek-v4-flash', 'prefix', 1000000, 'official_doc', 'https://api-docs.deepseek.com/quick_start/pricing 2026-04-26'),
  ('deepseek', 'deepseek-v4-pro',   'prefix', 1000000, 'official_doc', 'https://api-docs.deepseek.com/quick_start/pricing'),
  ('deepseek', 'deepseek-v4',       'prefix', 1000000, 'official_doc', 'umbrella prefix; matches v4-flash/v4-pro variants'),
  ('deepseek', 'deepseek-chat',     'prefix', 131072,  'official_doc', 'legacy alias for v4-flash non-thinking; Aliyun docs'),
  ('deepseek', 'deepseek-reasoner', 'prefix', 131072,  'official_doc', 'legacy alias for v4-flash thinking; Aliyun docs'),
  ('deepseek', 'deepseek-v3.2',     'prefix', 131072,  'official_doc', 'Aliyun Bailian DeepSeek 转售'),
  ('deepseek', 'deepseek-v3.1',     'prefix', 131072,  'official_doc', 'Aliyun Bailian'),
  ('deepseek', 'deepseek-v3',       'prefix', 131072,  'official_doc', 'Aliyun Bailian'),
  ('deepseek', 'deepseek-r1-0528',  'prefix', 131072,  'official_doc', 'Aliyun Bailian'),
  ('deepseek', 'deepseek-r1-distill', 'prefix', 32768, 'official_doc', 'distilled qwen/llama variants; Aliyun'),
  ('deepseek', 'deepseek-r1',       'prefix', 131072,  'official_doc', 'Aliyun Bailian')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- OpenAI (公开稳定知识; 建议后续逐 model 由官方文档复核) -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('openai', 'gpt-5',          'prefix', 400000, 'community_inferred', 'pending official-doc verification'),
  ('openai', 'gpt-4.1',        'prefix', 1047576, 'community_inferred', '~1M context; pending re-verification'),
  ('openai', 'gpt-4o-mini',    'prefix', 128000, 'community_inferred', 'platform.openai.com/docs/models'),
  ('openai', 'gpt-4o',         'prefix', 128000, 'community_inferred', 'platform.openai.com/docs/models'),
  ('openai', 'gpt-4-turbo',    'prefix', 128000, 'community_inferred', 'platform.openai.com/docs/models'),
  ('openai', 'gpt-4',          'prefix', 8192,   'community_inferred', 'classic gpt-4 8k'),
  ('openai', 'gpt-3.5-turbo',  'prefix', 16385,  'community_inferred', 'gpt-3.5-turbo 16k'),
  ('openai', 'o4-mini',        'prefix', 200000, 'community_inferred', 'reasoning model; pending verification'),
  ('openai', 'o3-mini',        'prefix', 200000, 'community_inferred', 'reasoning model'),
  ('openai', 'o3',             'prefix', 200000, 'community_inferred', 'reasoning model'),
  ('openai', 'o1-mini',        'prefix', 128000, 'community_inferred', 'reasoning model'),
  ('openai', 'o1',             'prefix', 200000, 'community_inferred', 'reasoning model')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- Anthropic (公开稳定知识; pending official-doc 复核) -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('anthropic', 'claude-opus-4',     'prefix', 200000, 'community_inferred', 'docs.anthropic.com/en/docs/about-claude/models'),
  ('anthropic', 'claude-sonnet-4',   'prefix', 200000, 'community_inferred', 'docs.anthropic.com'),
  ('anthropic', 'claude-haiku-4',    'prefix', 200000, 'community_inferred', 'docs.anthropic.com'),
  ('anthropic', 'claude-3-7',        'prefix', 200000, 'community_inferred', 'claude-3-7-sonnet'),
  ('anthropic', 'claude-3-5-haiku',  'prefix', 200000, 'community_inferred', ''),
  ('anthropic', 'claude-3-5-sonnet', 'prefix', 200000, 'community_inferred', ''),
  ('anthropic', 'claude-3-opus',     'prefix', 200000, 'community_inferred', ''),
  ('anthropic', 'claude-3-haiku',    'prefix', 200000, 'community_inferred', ''),
  ('anthropic', 'claude-3-sonnet',   'prefix', 200000, 'community_inferred', '')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- Google Gemini (官方页确认 1M 为 2.x/3.x 系列默认) -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('google', 'gemini-3.1-pro',      'prefix', 1048576, 'official_doc', 'ai.google.dev/gemini-api/docs/models'),
  ('google', 'gemini-3.1-flash',    'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-3-flash',      'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-3-pro',        'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-3',            'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-2.5-pro',      'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-2.5-flash',    'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-2.5',          'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-2.0-flash',    'prefix', 1048576, 'official_doc', 'deprecated 2026-Q1'),
  ('google', 'gemini-2.0',          'prefix', 1048576, 'official_doc', ''),
  ('google', 'gemini-1.5-pro',      'prefix', 2097152, 'official_doc', '2M context tier'),
  ('google', 'gemini-1.5-flash',    'prefix', 1048576, 'official_doc', '')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- Alibaba Qwen (Aliyun Bailian 官方文档; 含百炼自有 + 开源版) -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  -- Qwen3.6 旗舰
  ('alibaba', 'qwen3.6-max',        'prefix', 262144,  'official_doc', 'help.aliyun.com/zh/model-studio/getting-started/models'),
  ('alibaba', 'qwen3.6-plus',       'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen3.6-flash',      'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen3.6-35b-a3b',    'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3.6-27b',        'prefix', 262144,  'official_doc', ''),
  -- Qwen3.5
  ('alibaba', 'qwen3.5-plus',       'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen3.5-flash',      'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen3.5-omni-plus',  'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3.5-omni-flash', 'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3.5-397b',       'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3.5-122b',       'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3.5-27b',        'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3.5-35b',        'prefix', 262144,  'official_doc', ''),
  -- Qwen3
  ('alibaba', 'qwen3-max',          'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3-vl-plus',      'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3-vl-flash',     'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3-vl-235b',      'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-vl-32b',       'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-vl-30b',       'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-vl-8b',        'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-coder-plus',   'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen3-coder-flash',  'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen3-coder-next',   'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3-coder-480b',   'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3-coder-30b',    'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen3-omni-flash',   'prefix', 65536,   'official_doc', ''),
  ('alibaba', 'qwen3-omni-30b-a3b-captioner', 'prefix', 65536, 'official_doc', ''),
  ('alibaba', 'qwen3-235b',         'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-32b',          'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-30b',          'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-14b',          'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-8b',           'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-4b',           'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-1.7b',         'prefix', 32768,   'official_doc', ''),
  ('alibaba', 'qwen3-0.6b',         'prefix', 32768,   'official_doc', ''),
  ('alibaba', 'qwen3-next-80b',     'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwen3-livetranslate-flash', 'prefix', 53248, 'official_doc', ''),
  -- Qwen 旗舰 (legacy 命名)
  ('alibaba', 'qwen-plus-character', 'prefix', 32768,  'official_doc', '角色扮演专版'),
  ('alibaba', 'qwen-flash-character', 'prefix', 8192,  'official_doc', '角色扮演专版'),
  ('alibaba', 'qwen-plus',          'prefix', 1000000, 'official_doc', '当前 qwen-plus 主线 1M; 旧 snapshot 131K 由 regex 兜底'),
  ('alibaba', 'qwen-flash',         'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen-turbo',         'prefix', 1000000, 'official_doc', '非思考 1M, 思考 131K; 取上限'),
  ('alibaba', 'qwen-max',           'prefix', 32768,   'official_doc', 'qwen-max 系列默认 32K; 新版本由更细 prefix 覆盖'),
  ('alibaba', 'qwen-long',          'prefix', 10000000, 'official_doc', '10M 长上下文'),
  ('alibaba', 'qwen-deep-research', 'prefix', 1000000, 'official_doc', ''),
  ('alibaba', 'qwen-doc-turbo',     'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'qwen-mt-',           'prefix', 16384,   'official_doc', '翻译模型 plus/flash/lite/turbo'),
  ('alibaba', 'qwen-vl-ocr',        'prefix', 38192,   'official_doc', '最新版 latest/2025-11-20'),
  ('alibaba', 'qwen-math-plus',     'prefix', 4096,    'official_doc', ''),
  ('alibaba', 'qwen-math-turbo',    'prefix', 4096,    'official_doc', ''),
  ('alibaba', 'qwen-audio-turbo',   'prefix', 8192,    'official_doc', ''),
  -- QwQ / QVQ
  ('alibaba', 'qwq-plus',           'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qwq-32b-preview',    'prefix', 32768,   'official_doc', ''),
  ('alibaba', 'qwq-32b',            'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qvq-max',            'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qvq-plus',           'prefix', 131072,  'official_doc', ''),
  ('alibaba', 'qvq-72b-preview',    'prefix', 32768,   'official_doc', ''),
  -- Qwen2.5 / 2 系列 (open-source) - 大多 32K-128K
  ('alibaba', 'qwen2.5-omni-7b',    'prefix', 32768,   'official_doc', ''),
  ('alibaba', 'qwen2.5-math',       'prefix', 4096,    'official_doc', ''),
  ('alibaba', 'qwen2.5',            'prefix', 131072,  'official_doc', '默认 128K; 个别 7b/3b 可能 32K'),
  -- Tongyi 行业
  ('alibaba', 'tongyi-xiaomi-analysis', 'prefix', 32768, 'official_doc', ''),
  ('alibaba', 'tongyi-intent-detect',   'prefix', 8192,  'official_doc', ''),
  ('alibaba', 'gui-plus',           'prefix', 262144,  'official_doc', ''),
  ('alibaba', 'farui-plus',         'prefix', 12288,   'official_doc', '12k 法律垂直')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- Moonshot Kimi -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('moonshot', 'kimi-k2.6',           'prefix', 262144, 'official_doc', 'help.aliyun.com Kimi 转售页'),
  ('moonshot', 'kimi-k2.5',           'prefix', 262144, 'official_doc', ''),
  ('moonshot', 'kimi-k2-thinking',    'prefix', 262144, 'official_doc', ''),
  ('moonshot', 'kimi-k2',             'prefix', 262144, 'official_doc', 'umbrella prefix'),
  ('moonshot', 'moonshot-v1-128k',    'prefix', 131072, 'official_doc', 'platform.moonshot.cn legacy'),
  ('moonshot', 'moonshot-v1-32k',     'prefix', 32768,  'official_doc', ''),
  ('moonshot', 'moonshot-v1-8k',      'prefix', 8192,   'official_doc', ''),
  ('moonshot', 'kimi-latest',         'prefix', 131072, 'community_inferred', 'platform.moonshot.cn alias')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- Zhipu GLM (BigModel) -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('zhipu', 'glm-5.1',         'prefix', 202752, 'official_doc', 'docs.bigmodel.cn / Aliyun 转售'),
  ('zhipu', 'glm-5',           'prefix', 202752, 'official_doc', ''),
  ('zhipu', 'glm-4.7',         'prefix', 169984, 'official_doc', ''),
  ('zhipu', 'glm-4.6',         'prefix', 169984, 'official_doc', ''),
  ('zhipu', 'glm-4.5-air',     'prefix', 131072, 'official_doc', ''),
  ('zhipu', 'glm-4.5',         'prefix', 131072, 'official_doc', ''),
  ('zhipu', 'glm-4-long',      'prefix', 1000000, 'community_inferred', 'BigModel long-context tier'),
  ('zhipu', 'glm-4-plus',      'prefix', 131072, 'community_inferred', ''),
  ('zhipu', 'glm-4',           'prefix', 131072, 'community_inferred', '')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- MiniMax -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('minimax', 'MiniMax-M2.7',  'prefix', 204800, 'official_doc', 'platform.minimaxi.com / Aliyun 稀宇科技直供'),
  ('minimax', 'MiniMax-M2.5',  'prefix', 196608, 'official_doc', ''),
  ('minimax', 'MiniMax-M2.1',  'prefix', 204800, 'official_doc', ''),
  ('minimax', 'MiniMax-M2',    'prefix', 245760, 'community_inferred', 'older M2 family; needs official re-check'),
  ('minimax', 'minimax-m2.7',  'prefix', 204800, 'official_doc', 'lowercased alias'),
  ('minimax', 'minimax-m2.5',  'prefix', 196608, 'official_doc', ''),
  ('minimax', 'minimax-m2.1',  'prefix', 204800, 'official_doc', ''),
  ('minimax', 'minimax-m2-her', 'prefix', 245760, 'community_inferred', 'role-play model, OpenAI-compat route'),
  ('minimax', 'minimax-m2',    'prefix', 245760, 'community_inferred', ''),
  ('minimax', 'abab6.5s',      'prefix', 245000, 'official_doc', 'deprecated 2025'),
  ('minimax', 'abab6.5',       'prefix', 8000,   'official_doc', 'g/t variants 8K')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- Meta Llama (Aliyun deprecated 列 + 公开知识) -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('meta', 'llama-4-scout',     'prefix', 1000000, 'official_doc', 'Aliyun deprecation table'),
  ('meta', 'llama-4-maverick',  'prefix', 430000,  'official_doc', 'Aliyun deprecation table'),
  ('meta', 'llama-3.3',         'prefix', 131072,  'community_inferred', 'llama.com'),
  ('meta', 'llama-3.2',         'prefix', 131072,  'community_inferred', ''),
  ('meta', 'llama-3.1',         'prefix', 131072,  'community_inferred', ''),
  ('meta', 'llama-3',           'prefix', 8192,    'community_inferred', 'llama-3 base 8K')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ----- Mistral / xAI / Cohere (公开稳定知识; 后续 PR 由官方文档复核) -----
INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, notes) VALUES
  ('mistral', 'mistral-large',   'prefix', 131072, 'community_inferred', 'docs.mistral.ai'),
  ('mistral', 'mistral-medium',  'prefix', 131072, 'community_inferred', ''),
  ('mistral', 'mistral-small',   'prefix', 32768,  'community_inferred', ''),
  ('mistral', 'mixtral-8x22b',   'prefix', 65536,  'community_inferred', ''),
  ('mistral', 'mixtral-8x7b',    'prefix', 32768,  'community_inferred', ''),
  ('mistral', 'codestral',       'prefix', 32768,  'community_inferred', ''),

  ('xai', 'grok-4',              'prefix', 256000, 'community_inferred', 'docs.x.ai'),
  ('xai', 'grok-3',              'prefix', 131072, 'community_inferred', ''),
  ('xai', 'grok-2',              'prefix', 131072, 'community_inferred', ''),

  ('cohere', 'command-r-plus',   'prefix', 131072, 'community_inferred', 'docs.cohere.com'),
  ('cohere', 'command-r',        'prefix', 131072, 'community_inferred', ''),
  ('cohere', 'command-a',        'prefix', 256000, 'community_inferred', '')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- ==========================================================================
-- 关键词 regex 兜底 (与 Python _infer_context_window_by_name 对齐)
-- priority=200 让显式 prefix 先命中.
-- 'custom' / 'local' 只用 regex 因 model 名字完全自由.
-- ==========================================================================

INSERT INTO model_catalog (provider, pattern, pattern_type, context_window, source, priority, notes) VALUES
  ('custom', '(?i)gpt-?5',                              'regex', 400000,  'community_inferred', 200, 'OpenAI gpt-5 family fallback'),
  ('custom', '(?i)gpt-?4\.1',                           'regex', 1047576, 'community_inferred', 200, ''),
  ('custom', '(?i)gpt-?4o',                             'regex', 128000,  'community_inferred', 200, ''),
  ('custom', '(?i)claude-?(opus|sonnet|haiku)-?(3|4)',  'regex', 200000,  'community_inferred', 200, 'Claude family fallback'),
  ('custom', '(?i)gemini-?(2|3)',                       'regex', 1048576, 'community_inferred', 200, 'Gemini 2.x/3.x fallback'),
  ('custom', '(?i)kimi-?k2',                            'regex', 262144,  'community_inferred', 200, ''),
  ('custom', '(?i)qwen3?\.?[56]?-?max',                 'regex', 262144,  'community_inferred', 200, ''),
  ('custom', '(?i)qwen3?\.?[56]?-?(plus|flash)',        'regex', 1000000, 'community_inferred', 200, ''),
  ('custom', '(?i)glm-?(4\.[567]|5)',                   'regex', 200000,  'community_inferred', 200, ''),
  ('custom', '(?i)deepseek-?v[34]',                     'regex', 131072,  'community_inferred', 200, ''),
  ('custom', '(?i)llama-?3\.[123]',                     'regex', 131072,  'community_inferred', 200, ''),
  ('custom', '(?i)llama-?3([^.]|$)',                    'regex', 8192,    'community_inferred', 200, ''),
  ('custom', '(?i)mistral|mixtral|codestral',           'regex', 32768,   'community_inferred', 200, ''),
  ('custom', '(?i)grok-?[234]',                         'regex', 131072,  'community_inferred', 200, ''),
  ('custom', '(?i)gemma',                               'regex', 8192,    'community_inferred', 200, ''),
  ('custom', '(?i)phi-?[34]',                           'regex', 16384,   'community_inferred', 200, ''),
  ('custom', '(?i)nova-?(pro|lite|micro)',              'regex', 300000,  'community_inferred', 200, 'AWS Nova')
ON CONFLICT (provider, pattern, pattern_type) DO NOTHING;

-- 'local' 与 'openrouter' 复用 'custom' 的 regex (Java 端 resolver 在
-- provider miss 时兜底走 custom 通用规则); seed 时不重复插入.

-- ==========================================================================
-- 数据完整性自检 (失败将阻止 Flyway 启动)
-- ==========================================================================

DO $$
DECLARE
    expected_min_rows INTEGER := 100;
    actual_rows INTEGER;
BEGIN
    SELECT COUNT(*) INTO actual_rows FROM model_catalog;
    IF actual_rows < expected_min_rows THEN
        RAISE EXCEPTION 'V30 seed integrity check failed: expected >= % rows, got %',
            expected_min_rows, actual_rows;
    END IF;
END $$;
