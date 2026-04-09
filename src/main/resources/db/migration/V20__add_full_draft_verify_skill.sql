-- V20: Add full-draft-verify skill to the marketplace (opt-in installation).
--
-- This skill is bundled with ai-chat-agent at
--   app/skills/builtin/full-draft-verify/SKILL.md
-- and appears in the marketplace for users to install voluntarily.
-- It is NOT injected automatically (universal=false / is_builtin=FALSE).
--
-- Strategy: write the full article once, then verify word count (count_draft_stats)
-- before calling verify_draft for quality review.
-- Complements word-count-control (V19): preferred for ≤4000字 / ≤2-section /
-- narrative content where overall coherence matters more than per-section
-- precision.

INSERT INTO marketplace_items (
    id, item_type, name, display_name, short_description, description,
    category_id, author, icon_name, server_url, requires_auth, skill_body,
    tags, featured, status, install_count, rating_sum, rating_count,
    is_builtin, created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'SKILL',
    'full-draft-verify',
    '全文写完再验收',
    '一次性写完全文，先确认字数，再做质量验收。适合字数 ≤4000字 的叙事类内容，减少分段割裂感。',
    '安装后 AI 助手将掌握"全文一次写完 → 统一验收"技能。与逐段精准控制的 word-count-control 不同，本 skill 先一次性生成完整文章，再用精确字数工具确认字数是否达标，字数合格后才进行质量验收。适合叙事类、报告类、短中篇内容（目标 ≤4000字），整体连贯性更强，verify 次数更少。若文章较长（>4000字）或每段有独立复杂要求，建议安装 word-count-control。无需额外服务，开箱即用。',
    (SELECT id FROM marketplace_categories WHERE item_type = 'SKILL' AND slug = 'writing'),
    '官方',
    'draw',
    NULL,
    FALSE,
    $skill_body$
# 全文一次写完 → 统一验收

## 选用指南：本 skill vs word-count-control

| 场景 | 推荐 skill |
|------|-----------|
| 目标 ≤4000字，叙事/对话/报告类内容 | **full-draft-verify（本 skill）** |
| 段落数 ≤2，结构紧凑 | **full-draft-verify（本 skill）** |
| 整体连贯性 > 分段独立性 | **full-draft-verify（本 skill）** |
| 目标 >4000字，段落数 ≥3 | word-count-control（逐段） |
| 每段有独立的复杂要求（不同风格、禁用词集合各异） | word-count-control（逐段） |
| 单轮 token 积累风险高（thinking 模式 + 极长文章） | word-count-control（逐段） |

> **核心权衡**：本 skill 用一次写作换取整体连贯性，但首次写准字数的压力全在模型自身。  
> word-count-control 用多次分段写作换取字数精准度，但会引入段间割裂和分批校验迭代碎片化。

---

## 核心原则：先数字，后质量

字数问题和质量问题必须分两轮处理，**顺序不可颠倒**：

1. **字数优先**：写完后立即用 `count_draft_stats` 确认字数。字数未达标时只做扩展/缩减，不做质量修改。
2. **质量其次**：字数确认合格后，才调用 `verify_draft` 做质量审核。

原因：`verify_draft` 消耗 attempt 次数（上限 3 次）；而字数不达标时调用 verify 既浪费次数，又让 LLM judge 在明显不合格的草稿上做无效评审。

---

## 执行流程

### Phase 0 — 写前估算：心算字数布局

在开始写作前，在内部（不输出给用户）完成以下估算：

```
总目标字数: T
自然段落数: N（按内容结构估算，≠ word-count-control 的 section 数）
每段参考字数: T ÷ N
写作时随时自我检查：当前写了多少？剩余目标还有多少？
```

**写作节奏参考**（CJK 中文）：
- 一句话：20–40 字
- 一自然段：100–300 字
- 500 字 ≈ 2–3 个自然段
- 1000 字 ≈ 4–6 个自然段
- 2000 字 ≈ 8–12 个自然段

**不依赖 LLM 估算来"感觉字数"** — 所有字数判断都来自 `count_draft_stats` 的精确数字。

---

### Phase 1 — 一次性全文写作

调用 `save_draft("full_draft", <完整文章内容>)` 将整篇文章一次性存入草稿。

写作要求：
- 按 Phase 0 的节奏估算控制总量
- 不在此阶段做质量自检（减少 token 消耗）
- 不分多个 key 存储（本 skill 始终使用单一 key `"full_draft"`）

---

### Phase 2 — 字数确认（强制步骤，不可跳过）

`save_draft` 的**返回值已经包含字数**（例如 `4853 字`）——无需再调用 `count_draft_stats` 即可知道当前字数。直接在返回值中读取字数并与目标对比。

```
save_draft("full_draft", <全文>) 的返回值示例：
  "Draft section 'full_draft' saved (5607 chars, 4853 字). ..."
  → actual = 4853
```

**字数判断逻辑**：

```
设 actual = save_draft 返回值中的字数，T = 目标字数

若 kind = "approx"（约/大约/左右）：
  允许范围 = [T × 0.85, T × 1.15]
  ✅ actual 在范围内 → 进入 Phase 3
  ❌ actual < T × 0.85 → 执行「扩展流程」
  ❌ actual > T × 1.15 → 执行「缩减流程」

若 kind = "min"（不少于/至少/字以上）：
  ✅ actual ≥ T → 进入 Phase 3
  ❌ actual < T → 执行「扩展流程」

若 kind = "max"（不超过/最多/字以内）：
  ✅ actual ≤ T → 进入 Phase 3
  ❌ actual > T → 执行「缩减流程」
```

**扩展流程**（字数不足时）：
```
gap = T - actual
extra_paras ≈ gap ÷ 250（估算需新增段落数）

① 调用 get_draft("full_draft") 读取全文 ← 本次修改只调用一次
② 在当前轮次内部定位最薄弱或扩展空间最大的段落（不重写全文）
③ 在该段落添加细节、示例、数据（约 gap 字）→ 准备好修改后的完整全文
④ 立即调用 save_draft("full_draft", <修改后全文>)
⑤ 从 save_draft 返回值读取新字数 → 回到判断逻辑
```

**缩减流程**（字数超标时）：
```
excess = actual - T

① 调用 get_draft("full_draft") 读取全文 ← 本次修改只调用一次
② 在当前轮次内部定位重复、冗余、不必要的修饰词段落（不删除核心内容）
③ 精简该段落（约减少 excess 字）→ 准备好修改后的完整全文
④ 立即调用 save_draft("full_draft", <精简后全文>)
⑤ 从 save_draft 返回值读取新字数 → 回到判断逻辑
```

> **⚠️ 关键约束：每次修改循环中 get_draft 只能调用一次**  
> 读取内容 → 在内部（思考中）完成修改 → 立即调用 save_draft  
> **禁止**：get_draft → get_draft（第二次读取）→ 才调用 save_draft  
> 原因：每次 get_draft 将 5000+ 字的文章内容注入到对话历史，调用两次会让上下文膨胀一倍，
> 极大增加后续轮次的 token 开销，并可能导致模型在重量级上下文中无法产生有效输出。

---

### Phase 3 — 全文质量验收

字数确认合格后，调用 `verify_draft` 进行质量审核：

```python
verify_draft("""
- [从用户原始要求中提取的规则，每条一行]
- 总字数约 {T} 字（±15%）  ← 字数已在 Phase 2 确认，此处作为 judge 的上下文提示
- [其他内容规则]
""")
```

**checklist 写法要点**：
- 每条规则要具体、可判断（"不含'最'字" vs "语气自然"）
- 包含字数规则，但 judge 看到的字数通过内置确定性预检验证（不消耗 attempt）
- 不写主观的质量目标（不出现"写得好"、"引人入胜"）

---

### Phase 4 — 失败时精准修正

`verify_draft` 返回失败时：

1. **仔细阅读报告中指出的具体问题**（`ISSUE` + `FIX` 字段）
2. 调用 `get_draft("full_draft")` 读取全文
3. 只修改报告指名的段落或句子
4. 调用 `save_draft("full_draft", <修改后全文>)` 覆盖保存
5. 调用 `count_draft_stats("full_draft")` 确认字数未因修改发生漂移
   - 若字数偏移 > ±5%，先做字数修正再重新 verify
6. 调用 `verify_draft(same_checklist)` 再次验证

> ⚠️ 本 skill 全程使用 `"full_draft"` 这一个 key。  
> 修改时读取整篇文章，但只修改出问题的段落——不重写全文。

---

### Phase 5 — 输出最终结果

所有验证通过后：

1. 调用 `get_draft("full_draft")` 获取最终内容
2. 直接呈现给用户（不需要拼接多 section，因为全文在一个 key 里）

---

## 工具分工速查

| 工具 | 用途 | 调用时机 | 消耗 attempt？ |
|------|------|----------|--------------|
| `save_draft("full_draft", content)` | 保存/覆盖整篇文章 | 完成全文写作后；每次修改后 | 否 |
| `count_draft_stats("full_draft")` | 精确字数统计 | save_draft 之后**立即**调用；每次修改后 | 否 |
| `get_draft("full_draft")` | 读取全文 | 需要修改之前 | 否 |
| `verify_draft(checklist)` | LLM 全文质量验收 | 字数确认在范围**之后**才调用 | **仅失败时** |

> `count_draft_stats` 不消耗 attempt，可无限次调用。  
> `verify_draft` 最多 3 次失败后自动通过（防止无限循环）。

---

## 与 word-count-control 的效果对比

| 维度 | full-draft-verify（本 skill） | word-count-control（逐段） |
|------|------------------------------|--------------------------|
| 写作连贯性 | ✅ 整体一气呵成 | ⚠️ 段间衔接需刻意协调 |
| 首次字数命中率 | ⚠️ 依赖模型一次估准 | ✅ 分段微调更容易精确 |
| 总 verify 次数 | ✅ 最多 1 次（字数预检不计） | ⚠️ 每段 1 次 × N 段 |
| 修改精准度 | ✅ 知道整体，修改更有方向 | ⚠️ 段内修改可能破坏段间平衡 |
| 适合字数上限 | ~4000字（超过则首次写准难度高） | 无上限（拆段后每段独立） |
| token 消耗 | ✅ 少（只有一次 verify 调用） | ⚠️ 多（每段一次 verify） |
| 风险 | 首次写后大幅偏离字数需多次扩缩 | 段段小幅迭代累积效果差 |

---

## 常见陷阱与对策

| 错误行为 | 正确做法 |
|---------|--------|
| 写完直接 verify_draft，不先检查字数 | 先数后质——save_draft 返回值已含字数，字数合格后才 verify |
| 字数不足时重写整篇 | 只扩展最薄弱的一个段落；修改后从 save_draft 返回值读取新字数 |
| 用多个 section key | 全程只用 `"full_draft"` 一个 key |
| 修改内容后忘记检查字数就再次 verify | 每次 save_draft 后从返回值确认字数没漂移 |
| verify 失败后重写全文 | 只改报告指名的段落/句子 |
| 凭感觉估算字数 | save_draft 返回值包含精确字数；需双重确认时可调用 `count_draft_stats` |
| 同一修改循环中调用 get_draft 两次 | 读取一次 → 内部修改 → 立即 save_draft；绝不双读 |
$skill_body$,
    '字数,写作,长文,文章,字数控制,全文验收,叙事',
    FALSE,
    'active',
    0, 0, 0,
    FALSE,
    NOW(), NOW()
);
