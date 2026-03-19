-- V9: Official Marketplace — MCP tools and Agent Skills catalog.
-- Five tables: categories, items, user ratings, user installs, third-party registry links.

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ── 1. Marketplace categories ────────────────────────────────────────────
CREATE TABLE marketplace_categories (
    id           UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    item_type    VARCHAR(10)   NOT NULL CHECK (item_type IN ('MCP', 'SKILL')),
    slug         VARCHAR(50)   NOT NULL,
    display_name VARCHAR(100)  NOT NULL,
    description  VARCHAR(500),
    icon         VARCHAR(100)  NOT NULL DEFAULT 'extension',
    sort_order   INT           NOT NULL DEFAULT 0,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (item_type, slug)
);

-- ── 2. Marketplace items (the catalog) ──────────────────────────────────
CREATE TABLE marketplace_items (
    id                UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    item_type         VARCHAR(10)   NOT NULL CHECK (item_type IN ('MCP', 'SKILL')),
    name              VARCHAR(100)  NOT NULL,
    display_name      VARCHAR(200)  NOT NULL,
    short_description VARCHAR(300)  NOT NULL DEFAULT '',
    description       TEXT          NOT NULL DEFAULT '',
    category_id       UUID          REFERENCES marketplace_categories(id) ON DELETE SET NULL,
    author            VARCHAR(100)  NOT NULL DEFAULT '',
    icon_name         VARCHAR(100)  NOT NULL DEFAULT 'extension',
    -- MCP-specific
    server_url        VARCHAR(500),
    requires_auth     BOOLEAN       NOT NULL DEFAULT FALSE,
    -- Skill-specific
    skill_body        TEXT          NOT NULL DEFAULT '',
    -- Discovery
    tags              VARCHAR(500)  NOT NULL DEFAULT '',
    featured          BOOLEAN       NOT NULL DEFAULT FALSE,
    status            VARCHAR(20)   NOT NULL DEFAULT 'active'
                          CHECK (status IN ('active', 'inactive', 'deprecated')),
    -- Counters (denormalised for read performance; updated atomically)
    install_count     BIGINT        NOT NULL DEFAULT 0,
    rating_sum        BIGINT        NOT NULL DEFAULT 0,
    rating_count      BIGINT        NOT NULL DEFAULT 0,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (item_type, name)
);

-- ── 3. User ratings (1–5 stars, one per user per item) ───────────────────
CREATE TABLE marketplace_ratings (
    id          UUID      NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id     BIGINT    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    item_id     UUID      NOT NULL REFERENCES marketplace_items(id) ON DELETE CASCADE,
    rating      SMALLINT  NOT NULL CHECK (rating BETWEEN 1 AND 5),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, item_id)
);

-- ── 4. Install records (per-user, for "installed" badge and install count) ─
CREATE TABLE marketplace_installs (
    id           UUID   NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id      BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    item_id      UUID   NOT NULL REFERENCES marketplace_items(id) ON DELETE CASCADE,
    installed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, item_id)
);

-- ── 5. Third-party MCP / Skills registry links ───────────────────────────
CREATE TABLE marketplace_registries (
    id            UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    name          VARCHAR(100)  NOT NULL,
    description   VARCHAR(500),
    url           VARCHAR(500)  NOT NULL,
    icon_url      VARCHAR(500),
    registry_type VARCHAR(10)   NOT NULL DEFAULT 'BOTH'
                      CHECK (registry_type IN ('MCP', 'SKILL', 'BOTH')),
    sort_order    INT           NOT NULL DEFAULT 0,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- ── Indexes ──────────────────────────────────────────────────────────────
CREATE INDEX idx_marketplace_items_type     ON marketplace_items(item_type);
CREATE INDEX idx_marketplace_items_category ON marketplace_items(category_id);
CREATE INDEX idx_marketplace_items_featured ON marketplace_items(featured) WHERE featured = TRUE;
CREATE INDEX idx_marketplace_items_status   ON marketplace_items(status);
CREATE INDEX idx_marketplace_items_popular  ON marketplace_items(install_count DESC);
CREATE INDEX idx_marketplace_ratings_item   ON marketplace_ratings(item_id);
CREATE INDEX idx_marketplace_installs_user  ON marketplace_installs(user_id);
CREATE INDEX idx_marketplace_installs_item  ON marketplace_installs(item_id);

-- ── Seed: categories ─────────────────────────────────────────────────────
INSERT INTO marketplace_categories (item_type, slug, display_name, description, icon, sort_order) VALUES
    ('MCP',   'search-web',   '搜索与网络',  '网络搜索、信息检索工具',           'search',          10),
    ('MCP',   'code-dev',     '编程开发',    '代码生成、仓库管理、CI/CD 工具',   'code',            20),
    ('MCP',   'data-tools',   '数据工具',    '数据库查询、数据分析、BI 工具',    'storage',         30),
    ('MCP',   'file-storage', '文件存储',    '文件读写、云存储访问工具',          'folder_open',     40),
    ('MCP',   'productivity', '效率工具',    '日历、邮件、任务管理工具',          'event_available', 50),
    ('SKILL', 'code-review',  '代码审查',    '代码质量、安全审查技能',            'rate_review',     10),
    ('SKILL', 'data-analysis','数据分析',    '统计分析、可视化洞察技能',          'analytics',       20),
    ('SKILL', 'writing',      '写作辅助',    '文案创作、文档撰写技能',            'edit_note',       30),
    ('SKILL', 'productivity', '效率提升',    '流程优化、任务规划技能',            'trending_up',     40);

-- ── Seed: third-party registries ─────────────────────────────────────────
INSERT INTO marketplace_registries (name, description, url, registry_type, sort_order) VALUES
    ('Smithery', 'Discover and deploy MCP servers from the Smithery registry.',
     'https://smithery.ai', 'MCP', 10),
    ('Glama', 'Browse and evaluate MCP servers curated on Glama.ai.',
     'https://glama.ai/mcp', 'MCP', 20),
    ('mcp.run', 'Community-maintained catalog of publicly accessible MCP servers.',
     'https://mcp.run', 'MCP', 30);
