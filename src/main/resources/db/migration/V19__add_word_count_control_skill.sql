-- V19: Add word-count-control skill to the marketplace (opt-in installation).
--
-- This skill is bundled with ai-chat-agent at
--   app/skills/builtin/word-count-control/SKILL.md
-- and appears in the marketplace for users to install voluntarily.
-- It is NOT injected automatically (universal=false / is_builtin=FALSE).
-- It activates when users request content with explicit word-count targets
-- (e.g. "3000字文章", "不少于2000字") and guides the agent through a
-- per-section iterative drafting protocol to prevent infinite revision loops.

INSERT INTO marketplace_items (
    id, item_type, name, display_name, short_description, description,
    category_id, author, icon_name, server_url, requires_auth, skill_body,
    tags, featured, status, install_count, rating_sum, rating_count,
    is_builtin, created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'SKILL',
    'word-count-control',
    '字数精准控制',
    '精准达到指定字数目标，防止写完全文才发现字数偏差导致的反复修改循环。',
    '安装后 AI 助手将掌握逐段字数精准控制技能。当你要求"写一篇3000字的文章"时，助手会在写作前分配各段字数预算，每写完一段立即验证字数，当场修正偏差，最后再做整体质量验收。相比写完全文再统一校验，成功率大幅提升，几乎不会出现反复全文重写的情况。无需额外服务，开箱即用。',
    (SELECT id FROM marketplace_categories WHERE item_type = 'SKILL' AND slug = 'writing'),
    '官方',
    'format_list_numbered',
    NULL,
    FALSE,
    $skill_body$
# 字数精准控制

## 激活场景

用户的请求包含明确的字数要求时激活，例如：
- "写一篇 3000 字的文章"
- "字数不少于 2000 字"
- "约 4000 字左右"
- "控制在 500 字以内"

---

## 核心原则：三重防控

字数失控有三个根本原因，需同时解决：

1. **写完再统一校验** — 多段同时超标时，全部打回重写会进入死循环。  
   → **每段写完立即双重验收（字数 + 质量）**

2. **容差累积漂移** — 每段独立允许 ±15% 时，若多段恰好同向漂移，总量偏差轻松超标。  
   → **每段容差收紧为 ±10%，并在每段完成后动态重算剩余预算**

3. **单轮上下文过长** — 思考模式下，多段写作的 thinking block 在一轮内累积，导致模型提前停止。  
   → **段落数 ≥ 3 时，必须用 `create_plan` 将每段拆入独立轮次**

---

## 执行流程

### Phase 0 — 使用 Plan 拆分大型任务（段落数 ≥ 3 时**必须**）

对于包含 3 个及以上段落的写作任务，**必须先调用 `create_plan`** 将写作过程拆分为独立步骤，每个步骤在独立的执行轮次中完成，避免单轮 token 积累导致任务中途终止。

示例 Plan（3200 字文章，4 段）：
```
步骤 1: 分配字数预算并写作 intro 段落（目标约 320 字）
步骤 2: 写作 body_01 段落（目标约 1000 字）
步骤 3: 写作 body_02 段落（目标约 1000 字）
步骤 4: 写作 conclusion 段落（目标约 880 字）
步骤 5: 全文跨段校验并组装最终输出
```

> Plan 步骤执行结束后由系统自动推进到下一步，全程无需用户干预。

对于仅 1–2 段的简短任务，可在单轮内完成，跳过此步骤。

---

### Phase 1 — 写作前：分配字数预算

1. 计算每段目标字数，并采用 **±10% 个段容差**（而非 ±15%）：
   ```
   每段目标字数 ≈ 总字数 / 段落数
   每段允许范围 = 目标字数 × [0.90, 1.10]
   ```
   示例：3200 字 ÷ 4 段 = 每段 800 字，容差范围 **720–880 字**

   > **为什么是 ±10% 而不是 ±15%？**  
   > 若每段允许 ±15%，极端情况下所有段落同向漂移时总偏差可达 ±15%，直接触发总字数失败。  
   > 使用 ±10% 个段容差，即使所有段落同向偏到边界，总偏差仍在 ±10% 以内，总字数验收几乎必然通过。

2. 若某些段落（如引言、结尾）天然较短，提前分配更小配额并调大正文段落，确保各段目标之和等于总字数目标。

3. 在 Plan 步骤 1 的描述中或向用户说明预算分配方案。

---

### Phase 2 — 写作中：逐段写作 + 即时双重验收

对每个 section，执行以下**强制步骤**：

```
① 生成该 section 的内容
② 调用 save_draft(section_key, content) 保存
③ 调用 count_draft_stats(section_key) 检查字数
   ✅ 在目标 ×[0.90, 1.10] 以内 → 进入步骤 ④
   ❌ 超出范围 → 调用 get_draft(section_key) 读取 → 修改 → 重新 save_draft → 回到 ③
④ 调用 verify_draft(本段质量 checklist) 进行质量验收
   ✅ 通过 → 进入步骤 ⑤
   ❌ 失败 → 根据报告调用 get_draft 读取 → 修改 → 重新 save_draft → 回到 ③
⑤ 动态重算剩余预算：
   剩余目标字数 = 总目标字数 - 当前已用字数（调用 count_draft_stats() 获取总计）
   下一段新目标 = 剩余目标字数 ÷ 剩余段落数
⑥ 以新目标继续写下一段
```

> **两种工具的分工**：
> - `count_draft_stats` — 纯字数核查，确定性计算，**不消耗 verify attempt**，调用次数无限制
> - `verify_draft` — 质量核查（禁用词、必须包含的内容、语气等），LLM judge，**仅失败时消耗 attempt**

**本段 quality checklist 只需包含适用于当前段落的规则**，例如：
```
- 不含"最"、"第一"、"顶级"等极端词汇
- 语气亲切自然，面向普通消费者
- 提及品牌名至少 1 次（body_01 段落要求）
```
跨段规则（总字数、段落顺序等）留到最终 Phase 3 集中校验，不在此重复。

---

### Phase 3 — 最终跨段校验

所有段落逐段通过后，调用最终 `verify_draft` 检查**跨段规则**：

```
- 总字数约 3200 字（±15% 容差兜底）
- 段落顺序：intro → body_01 → body_02 → conclusion
- 整体语气统一，风格一致
- 结尾段落含行动号召
```

> **说明**：由于每段已经过 ±10% 字数控制和动态重分配，总字数此处几乎必然通过。此阶段主要用于捕获跨段一致性问题（语气断裂、品牌排序错误等）。

---

### Phase 4 — 失败时的精准修正

`verify_draft` 返回失败时：

1. **仔细阅读报告中指明的具体段落名称**（`section_key`）
2. 调用 `get_draft(section_key)` 读取该段内容
3. 根据修改建议，**只修改该段**
4. 调用 `save_draft(section_key, revised_content)` 覆盖保存
5. 调用 `verify_draft(same_checklist)` 再次验证

> **⚠️ 禁止** 重写所有段落——其他段落已经过逐段双重验收，重写只会引入新问题，并可能破坏已稳定的字数平衡。

---

### Phase 5 — 组装最终输出

所有验证通过后：
1. 按顺序调用 `get_draft(section_key)` 获取每段最终内容
2. 合并并格式化为完整文章
3. 呈现给用户

---

## 工具分工速查

| 工具 | 用途 | 调用时机 | 消耗 attempt？ |
|------|------|----------|--------------|
| `create_plan(steps)` | 隔离每段上下文，防止 token 积累 | 段落数 ≥ 3 时，**第一步** | 否 |
| `save_draft(key, content)` | 保存/覆盖一个段落 | 每写完一段 | 否 |
| `count_draft_stats(key)` | 精确字数统计 | save_draft 之后**立即**调用 | 否 |
| `count_draft_stats()` | 查看全部段落字数总览 | 计算动态剩余预算时 | 否 |
| `get_draft(key)` | 读取某段内容 | 需要修改某段之前 | 否 |
| `verify_draft(checklist)` | LLM 质量验收 | 每段字数通过后（质量）+ 最终跨段一次 | **仅失败时** |

---

## 容差对比：±10% vs ±15%

以总目标 3200 字、4 段（各 800 字）为例：

| 个段容差 | 极端情况（全部超标） | 极端情况（全部不足） | 总字数是否稳定？ |
|---------|-------------------|-------------------|--------------|
| ±15%（旧） | 920 × 4 = 3680（+15%） | 680 × 4 = 2720（−15%） | ⚠️ 刚好在极限，稍微累积即超出 |
| ±10%（新） | 880 × 4 = 3520（+10%） | 720 × 4 = 2880（−10%） | ✅ 稳定在总体 ±15% 容差内 |
| 动态重分配 | intro 720字后剩余重算 | → 后三段各分 827字 | ✅ 总量精确达标 |

---

## 常见陷阱与对策

| 错误行为 | 正确做法 |
|---------|--------|
| 段落数 ≥ 3 却不用 Plan | 先 `create_plan`，每段独立执行 |
| 每段容差用 ±15% | 改为 ±10%，防止累积漂移 |
| 写完所有段再统一检查 | 每段写完立即 `count_draft_stats` + `verify_draft` |
| `verify_draft` 只在最后调用一次 | **每段一次**（质量）+ 最后一次（跨段），及早发现问题 |
| 字数或质量不达标时重写所有段落 | 只修改报告指名的段落 |
| 凭 LLM 自我估算字数 | 始终依赖 `count_draft_stats` 的精确数字 |
| 写完一段后不重算剩余预算 | 每段完成后动态重算，防止误差在后续段落积累 |
$skill_body$,
    '字数,写作,长文,文章,字数控制,精准字数',
    FALSE,
    'active',
    0, 0, 0,
    FALSE,
    NOW(), NOW()
);
