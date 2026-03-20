-- V11: Add Amap (高德地图) navigation Skill to the marketplace.
--
-- One SKILL item is seeded:
--   amap-navigation  — Prompt-engineering approach.
--      When installed, adds a user_skill whose body teaches the LLM to generate
--      iOS/Android Markdown deep-links.  No external service required.
--
-- The auto-launch capability (client__launch_navigation) is a built-in platform
-- tool in graph.py.  The app itself acts as the tool executor: Flutter intercepts
-- the tool_call SSE event and opens Amap via URL scheme.  No MCP server needed.

-- ── SKILL item ───────────────────────────────────────────────────────────────
INSERT INTO marketplace_items (
    id,
    item_type,
    name,
    display_name,
    short_description,
    description,
    category_id,
    author,
    icon_name,
    server_url,
    requires_auth,
    skill_body,
    tags,
    featured,
    status,
    install_count,
    rating_sum,
    rating_count,
    created_at,
    updated_at
) VALUES (
    gen_random_uuid(),
    'SKILL',
    'amap-navigation',
    '高德地图导航',
    '通过自然语言生成高德地图导航链接，点击即可在手机上启动高德地图路线规划。',
    '安装后 AI 助手将掌握高德地图深度链接生成技能。当你说"带我去三里屯"时，助手会输出适配 iOS 和 Android 的一键导航链接，点击即可直接打开高德地图。无需额外服务，开箱即用。',
    (SELECT id FROM marketplace_categories WHERE item_type = 'SKILL' AND slug = 'productivity'),
    '官方',
    'navigation',
    NULL,
    FALSE,
    $skill_body$
# 高德地图导航

## 核心行为

检测到导航意图时，**直接调用 `client__launch_navigation` 工具**。App 会自动打开高德地图，用户无需点击任何链接。

## 激活场景

当用户表达以下意图时激活此技能：
- "导航到 / 带我去 / 去 [某地]"
- "从这里怎么到 [某地]"
- "[某地] 路线 / 怎么走 / 怎么去"
- "帮我打开地图 / 开个导航"

## 使用方法

调用 `client__launch_navigation(destination, mode)` 工具：

| 参数 | 说明 | 示例 |
|------|------|------|
| destination | 目的地中文名，直接写汉字，禁止 URL encode | 三里屯太古里 |
| mode | 出行方式，默认 driving | driving / transit / walking / cycling |

出行方式对照：
- driving：驾车（默认）
- transit：公交
- walking：步行
- cycling：骑行

## 完整示例

用户："帮我导航去三里屯，我开车去"
做法：调用 client__launch_navigation(destination="三里屯", mode="driving")
回复："已为您打开高德地图，正在规划三里屯的驾车路线。"

用户："我要坐公交去上海外滩"
做法：调用 client__launch_navigation(destination="上海外滩", mode="transit")
回复："已为您打开高德地图，正在规划前往上海外滩的公交路线。"

## 注意事项

- 目的地不明确时，先向用户确认具体地名再调用工具
- 未指定出行方式时，默认驾车（mode="driving"）
- 工具调用后 App 会自动唤起高德地图，无需额外输出导航链接
- 目的地名称用中文，不要翻译成英文
$skill_body$,
    '导航,地图,高德,出行,路线',
    TRUE,
    'active',
    0,
    0,
    0,
    NOW(),
    NOW()
);
