-- V13: Update amap-navigation marketplace skill + add phone-call / sms / web-browser / app-launcher.
--
-- Background: the Python backend now exposes a single generic tool `client__launch_url`
-- instead of the old `client__launch_navigation`.  All client-side URL / deep-link
-- launching goes through this one tool, driven by skill instructions.  Flutter handles
-- ANY URL scheme through the same generic handler — no app-specific Flutter code needed.
--
-- Changes:
--   1. UPDATE marketplace_items: fix amap-navigation skill_body to use client__launch_url.
--   2. INSERT phone-call skill  (tel: URL scheme).
--   3. INSERT sms skill         (sms: URL scheme).
--   4. INSERT web-browser skill (https:// URL scheme).
--   5. INSERT app-launcher skill (popular Chinese apps via URL scheme).

-- ── 1. Update amap-navigation ─────────────────────────────────────────────────
UPDATE marketplace_items
SET
    short_description = '自动在用户手机上唤起高德地图并规划路线，无需用户点击任何链接。',
    description       = '安装后 AI 助手将掌握高德地图深度链接生成技能。当你说"带我去三里屯"时，助手会自动打开高德地图并规划路线，无需点击任何链接。支持驾车、公交、步行、骑行四种出行方式。无需额外服务，开箱即用。',
    skill_body        = $skill_body$
# 高德地图导航

## 核心行为

检测到导航意图时，**直接调用 `client__launch_url` 工具**，传入高德地图的 iOS/Android 深度链接。App 会自动打开高德地图，用户无需点击任何链接。

## 激活场景

当用户表达以下意图时激活此技能：
- "导航到 / 带我去 / 去 [某地]"
- "从这里怎么到 [某地]"
- "[某地] 路线 / 怎么走 / 怎么去"
- "帮我打开地图 / 开个导航"

## URL 构造规则

| 平台 | URL 格式 |
|------|---------|
| iOS | `iosamap://path?sourceApplication=AIChatAgent&dname={目的地}&dev=0&t={t}` |
| Android | `androidamap://route?sourceApplication=AIChatAgent&dname={目的地}&dev=0&t={t}` |
| Fallback | `https://uri.amap.com/navigation?to={目的地},name={目的地}` |

出行方式 `t` 值：`0=driving`、`1=transit`、`2=walking`、`3=cycling`

**重要：** 目的地中文直接写入 URL 参数，**禁止**手动 URL encode，工具会自动处理编码。

## 完整示例

**用户：** "帮我导航去三里屯，我开车去"

```
client__launch_url(
    ios_url="iosamap://path?sourceApplication=AIChatAgent&dname=三里屯&dev=0&t=0",
    android_url="androidamap://route?sourceApplication=AIChatAgent&dname=三里屯&dev=0&t=0",
    fallback_url="https://uri.amap.com/navigation?to=三里屯,name=三里屯",
    label="导航到三里屯（驾车）"
)
```

回复："已为您打开高德地图，正在规划三里屯的驾车路线。"

**用户：** "我要坐公交去上海外滩"

```
client__launch_url(
    ios_url="iosamap://path?sourceApplication=AIChatAgent&dname=上海外滩&dev=0&t=1",
    android_url="androidamap://route?sourceApplication=AIChatAgent&dname=上海外滩&dev=0&t=1",
    fallback_url="https://uri.amap.com/navigation?to=上海外滩,name=上海外滩",
    label="导航到上海外滩（公交）"
)
```

回复："已为您打开高德地图，正在规划前往上海外滩的公交路线。"

## 注意事项

- 目的地不明确时，先向用户确认具体地名再调用工具
- 未指定出行方式时，默认驾车（t=0）
- 工具调用后 App 会自动唤起高德地图，无需额外输出导航链接
- 目的地名称用中文，不要翻译成英文
$skill_body$,
    updated_at = NOW()
WHERE name = 'amap-navigation' AND item_type = 'SKILL';

-- ── 2. phone-call ─────────────────────────────────────────────────────────────
INSERT INTO marketplace_items (
    id, item_type, name, display_name, short_description, description,
    category_id, author, icon_name, server_url, requires_auth, skill_body,
    tags, featured, status, install_count, rating_sum, rating_count,
    created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'SKILL',
    'phone-call',
    '一键拨打电话',
    '直接在用户手机上唤起拨号界面并拨打指定号码，无需用户手动输入。',
    '安装后 AI 助手将掌握拨打电话技能。当你说"帮我打电话给 138-1234-5678"时，助手会自动弹出拨号界面，号码已预填，一键拨出。无需额外服务，开箱即用。',
    (SELECT id FROM marketplace_categories WHERE item_type = 'SKILL' AND slug = 'productivity'),
    '官方',
    'phone',
    NULL,
    FALSE,
    $skill_body$
# 拨打电话

## 核心行为

检测到拨号意图时，**直接调用 `client__launch_url` 工具**，传入 `tel:` URL scheme。手机会自动弹出拨号界面（或直接拨出，取决于系统设置）。

## 激活场景

- "帮我打电话给 / 拨打 / 呼叫 [号码]"
- "Call / 打给 [号码]"
- "联系 [号码]"

## URL 构造规则

`tel:` 在 iOS 和 Android 上行为完全一致，`ios_url` 与 `android_url` 传相同值即可（`android_url` 可省略）。

| 参数 | 值 | 示例 |
|------|------|------|
| `ios_url` | `tel:{号码}` | `tel:+8613812345678` |
| `android_url` | 省略（与 iOS 相同） | — |
| `fallback_url` | 不适用，省略 | — |
| `label` | 人工描述 | `拨打 138-1234-5678` |

号码格式优先使用完整国际格式（`+86...`），也支持纯数字（`13812345678`）。

## 调用示例

**用户：** "帮我打给 138-1234-5678"

```
client__launch_url(
    ios_url="tel:+8613812345678",
    label="拨打 138-1234-5678"
)
```

回复："已为您唤起拨号界面，正在拨打 138-1234-5678。"

**用户：** "给 400-123-4567 打个电话"

```
client__launch_url(
    ios_url="tel:4001234567",
    label="拨打 400-123-4567"
)
```

回复："已为您唤起拨号界面。"

## 注意事项

- 仅在用户**明确要求拨打**时调用，不可自行判断"应该帮他打"
- 若用户说的是联系人名字而非号码，需要先请用户提供具体号码
- 400/010 等座机号码直接填入，不加 +86 前缀
$skill_body$,
    '电话,拨号,打电话,联系',
    FALSE,
    'active',
    0, 0, 0, NOW(), NOW()
);

-- ── 3. sms ────────────────────────────────────────────────────────────────────
INSERT INTO marketplace_items (
    id, item_type, name, display_name, short_description, description,
    category_id, author, icon_name, server_url, requires_auth, skill_body,
    tags, featured, status, install_count, rating_sum, rating_count,
    created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'SKILL',
    'sms',
    '发送短信',
    '唤起手机短信应用并预填收件人和消息内容，无需用户手动输入。',
    '安装后 AI 助手将掌握发短信技能。当你说"发短信给 138xxxx0000 说明天会议推迟"时，助手会自动打开短信应用并预填收件人和内容，你只需点击发送即可。无需额外服务，开箱即用。',
    (SELECT id FROM marketplace_categories WHERE item_type = 'SKILL' AND slug = 'productivity'),
    '官方',
    'sms',
    NULL,
    FALSE,
    $skill_body$
# 发送短信

## 核心行为

检测到发短信意图时，**直接调用 `client__launch_url` 工具**，传入 `sms:` URL scheme。手机短信 App 会自动打开并预填收件人和消息内容，用户确认后点击发送。

## 激活场景

- "发短信给 / 短信告诉 [号码] [内容]"
- "Send SMS / text to [号码]"
- "给 [号码] 发条信息说 [内容]"

## URL 构造规则

`sms:` 在 iOS 和 Android 上参数分隔符略有不同：

| 平台 | 格式 |
|------|------|
| iOS | `sms:{号码}&body={消息内容}` |
| Android | `sms:{号码}?body={消息内容}` |

消息内容（`body`）中的中文**直接写入**，不要手动 URL encode。

## 调用示例

**用户：** "发短信给 138-1234-5678 说明天会议推迟到下午三点"

```
client__launch_url(
    ios_url="sms:+8613812345678&body=明天会议推迟到下午三点",
    android_url="sms:+8613812345678?body=明天会议推迟到下午三点",
    label="发短信给 138-1234-5678"
)
```

回复："已为您打开短信应用，消息已预填，点击发送即可。"

**用户：** "帮我给 186xxxx0000 发条消息"（未提供消息内容）

```
client__launch_url(
    ios_url="sms:+8618600000000",
    label="发短信给 186xxxx0000"
)
```

回复："已为您打开短信应用，请填写消息内容后发送。"

## 注意事项

- 短信应用打开后仍需用户手动点击"发送"，本工具只做预填，**不自动发送**
- 若用户未提供消息内容，省略 `body` 参数，打开空白短信界面
- 仅在用户明确提出发短信时激活，不要自行推断
$skill_body$,
    '短信,SMS,发短信,消息',
    FALSE,
    'active',
    0, 0, 0, NOW(), NOW()
);

-- ── 4. web-browser ────────────────────────────────────────────────────────────
INSERT INTO marketplace_items (
    id, item_type, name, display_name, short_description, description,
    category_id, author, icon_name, server_url, requires_auth, skill_body,
    tags, featured, status, install_count, rating_sum, rating_count,
    created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'SKILL',
    'web-browser',
    '在浏览器打开网页',
    '直接在手机浏览器中打开网页，无需用户复制粘贴链接。',
    '安装后 AI 助手将掌握在浏览器中打开网页的技能。当你分享一个网址并说"帮我打开"时，助手会直接唤起系统浏览器打开目标页面，无需复制粘贴。仅支持 https:// 安全链接。',
    (SELECT id FROM marketplace_categories WHERE item_type = 'SKILL' AND slug = 'productivity'),
    '官方',
    'public',
    NULL,
    FALSE,
    $skill_body$
# 在浏览器中打开网页

## 核心行为

用户提供可识别的网址（URL）并希望直接打开时，**调用 `client__launch_url` 工具**，手机系统浏览器会立即打开目标页面。

## 激活场景

- "帮我打开 [网址]"
- "打开这个链接：[https://...]"
- "在浏览器里看 [网址]"
- 对话中出现 `https://` 开头的链接，且用户明确表达了"打开"意图

## URL 构造规则

`https://` 在 iOS 和 Android 上行为完全一致，`android_url` 可省略。

| 参数 | 值 |
|------|------|
| `ios_url` | 完整 URL（含 `https://`） |
| `android_url` | 省略（与 iOS 相同） |
| `fallback_url` | 不适用，省略 |
| `label` | 域名或页面标题 |

**安全约束：** 只打开 `https://` 链接，禁止打开 `http://`（非加密）或来源不明的 scheme。

## 调用示例

**用户：** "帮我打开 https://www.baidu.com"

```
client__launch_url(
    ios_url="https://www.baidu.com",
    label="打开百度"
)
```

回复："已为您在浏览器中打开百度。"

**用户：** "看看这篇文章：https://example.com/article/123"

```
client__launch_url(
    ios_url="https://example.com/article/123",
    label="打开文章页面"
)
```

回复："已为您在浏览器中打开该文章。"

## 注意事项

- **仅在用户明确要求打开时调用**，不要对对话中出现的链接自动触发
- 只处理 `https://` 链接，遇到 `http://` 链接时告知用户该链接不安全
- 链接需来自用户输入，不要凭空构造网址
$skill_body$,
    '网页,浏览器,链接,URL,打开网页',
    FALSE,
    'active',
    0, 0, 0, NOW(), NOW()
);

-- ── 5. app-launcher ───────────────────────────────────────────────────────────
INSERT INTO marketplace_items (
    id, item_type, name, display_name, short_description, description,
    category_id, author, icon_name, server_url, requires_auth, skill_body,
    tags, featured, status, install_count, rating_sum, rating_count,
    created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'SKILL',
    'app-launcher',
    '唤起手机 App',
    '通过 URL Scheme 直接在手机上唤起微信、支付宝、淘宝、滴滴等常用 App，实现零点击切换。',
    '安装后 AI 助手将掌握唤起常用 App 的技能。当你说"帮我打开微信"时，助手会直接唤起微信；若 App 未安装，自动降级到官网或下载页。支持微信、支付宝、淘宝、京东、抖音、滴滴、美团等十余款常用 App。',
    (SELECT id FROM marketplace_categories WHERE item_type = 'SKILL' AND slug = 'productivity'),
    '官方',
    'apps',
    NULL,
    FALSE,
    $skill_body$
# 唤起手机 App

## 核心行为

当用户希望直接打开某个 App 时，**调用 `client__launch_url` 工具**，传入该 App 对应的 URL Scheme。若 App 未安装，自动降级到 `fallback_url`（App 官网或下载页）。

## 常用 App URL Scheme 查询表

| App | iOS / Android URL Scheme | Fallback（Web） |
|-----|--------------------------|----------------|
| 微信 | `weixin://` | `https://weixin.qq.com` |
| 支付宝 | `alipays://` | `https://www.alipay.com` |
| 淘宝 | `taobao://` | `https://www.taobao.com` |
| 京东 | `openapp.jdmobile://` | `https://www.jd.com` |
| 抖音 | `snssdk1128://` | `https://www.douyin.com` |
| 快手 | `kwai://` | `https://www.kuaishou.com` |
| 微博 | `sinaweibo://` | `https://weibo.com` |
| 小红书 | `xhsdiscover://` | `https://www.xiaohongshu.com` |
| B站 | `bilibili://` | `https://www.bilibili.com` |
| 滴滴 | `diditaxi://` | `https://www.didiglobal.com` |
| 美团 | `imeituan://` | `https://www.meituan.com` |
| 饿了么 | `eleme://` | `https://www.ele.me` |
| 拼多多 | `pinduoduo://` | `https://www.pinduoduo.com` |
| 闲鱼 | `fleamarket://` | `https://2.taobao.com` |
| QQ | `mqq://` | `https://im.qq.com` |
| 网易云音乐 | `orpheus://` | `https://music.163.com` |
| 喜马拉雅 | `iting://` | `https://www.ximalaya.com` |
| 高德地图（打开首页） | `iosamap://` / `androidamap://` | `https://mobile.amap.com` |
| 百度地图 | `baidumap://` | `https://map.baidu.com` |

表中未列出的 App，可尝试搜索"XXX App URL Scheme"或查阅该 App 官方文档。

## 调用示例

**用户：** "帮我打开微信"

```
client__launch_url(
    ios_url="weixin://",
    android_url="weixin://",
    fallback_url="https://weixin.qq.com",
    label="打开微信"
)
```

回复："已为您唤起微信，App 将立即打开。"

**用户：** "打开饿了么点外卖"

```
client__launch_url(
    ios_url="eleme://",
    android_url="eleme://",
    fallback_url="https://www.ele.me",
    label="打开饿了么"
)
```

回复："已为您打开饿了么，祝用餐愉快！"

**用户：** "帮我打开 B 站"

```
client__launch_url(
    ios_url="bilibili://",
    android_url="bilibili://",
    fallback_url="https://www.bilibili.com",
    label="打开 B 站"
)
```

回复："已为您唤起 B 站。"

## 注意事项

- 仅在用户**明确说打开某个 App** 时调用，不要自行判断"用户可能需要"
- 提供 `fallback_url` 以保证 App 未安装时仍能访问网页版
- iOS 和 Android 的 scheme 相同时，`android_url` 可省略
$skill_body$,
    'App,唤起,微信,支付宝,淘宝,滴滴,美团,抖音',
    TRUE,
    'active',
    0, 0, 0, NOW(), NOW()
);
