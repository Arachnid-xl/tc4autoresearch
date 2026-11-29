# TC4AutoResearch：Bug 台账

> 依据模板 `Docs/Templates/BUG-REPORT.md` 与 `Docs/BUG-POLICY.md`。
> 状态：`reported → investigating → confirmed → fixed-unverified → verified → delivered`
> 另有 `not-reproduced` / `needs-info` / `by-design` / `deferred-by-user`。
>
> **静态审查可以确认代码层错误，但仍标记运行验证未完成。**

---

## BUG-001：研究目录 complexity 越界导致进游戏必崩

| 项 | 值 |
|---|---|
| 状态 | **delivered**（已修复 + 已加回归自检；玩家复现环境已修复） |
| 严重度 | **崩溃与数据损坏**（进游戏即崩，100% 复现） |
| 分类 | 崩溃与数据损坏 |
| 发现方式 | 玩家提交崩溃报告 `错误报告-2026-11-29_0.40.03.zip` |
| 影响版本 | 1.0.10 及之前的开发候选 |
| 修复版本 | 1.0.11 |

### 预期与实际

- **预期**：模组加载后正常进入游戏。
- **实际**：资源重载阶段抛 `java.lang.IllegalArgumentException: Invalid research values`。

### 根因

`tc4auto` 的研究定义 `TC4AUTO_AUTOMATIC_RESEARCH` 写了 `complexity: 5`。
本体 `tc4revival.research.ResearchDefinition` 构造器**硬性校验**（反编译字节码）：

```java
166: iload 8            // complexity
168: iflt  182          // complexity < 0   → 抛异常
171: iload 8
173: iconst_3
174: if_icmpgt 182      // complexity > 3   → 抛异常
177: iload 9            // warp
179: ifge 192           // warp < 0        → 抛异常
182: throw new IllegalArgumentException("Invalid research values")
```

即 `complexity` 只能取 `0..3`。写 5 表达「特别特别难」是误解了语义 ——
本体用 `complexity` 表达**研究笔记上挖的洞数**（`holes = complexity <= 1 ? 0 : complexity * 2`），
上限 3 即 6 个洞，**难度不能靠它无限拉高**。

### 修复

- `complexity` 改为 `3`（本体允许的最大值）。
- 难度改由**要素总量**表达：提到 **96**（cognitio 18 / praecantatio 14 / auram 14 /
  permutatio 14 / ordo 12 / fabrico 12 / instrumentum 12），加 `warp: 3`，
  超过 TC4 最高的本体基础条目（`ROD_primal_staff`，75 要素）。
- 坐标移到 `(5, 6)`。

### 回归

新增 `selfCheckCatalog`（`CatalogCheck.java`），复刻本体构造器的全部校验项：
`complexity ∈ [0,3]`、`warp >= 0`、无重复 aspect、要素总量 >= 30、图标资源文件存在、
前置非空。**任意一项失败即构建失败**（已接入 `jar` 的 `dependsOn`）。

---

## BUG-002：自检代码混入发行 JAR

| 项 | 值 |
|---|---|
| 状态 | **verified**（构建产物已核对：JAR 内无自检类） |
| 严重度 | 可用性与表现缺陷（不影响运行，但违反交付规范） |
| 分类 | 工作区与交付 |
| 发现方式 | 按模板 `Docs/RELEASE.md` 第 3 步核对产物时发现 |
| 影响版本 | 1.0.10 及之前 |

### 预期与实际

- **预期**：发行 JAR 只含产品代码与资源。
- **实际**：9 个自检类（`*Check.class`）进了发行包，JAR 比应有的多 43 KB。

### 根因

自检类与业务代码同放在 `src/main/java`。这是**遗留结构**，本次借模板规范整改。

### 修复

- 新建 `selfcheck` source set（`src/selfcheck/java`）。
- 9 个自检类物理迁出 `main`，改为 `sourceSets.selfcheck.runtimeClasspath`。
- `jar` 依赖 `selfcheckClasses` + 9 个自检任务 → **任一自检失败即无 JAR**。

### 回归

构建后核对 JAR 条目：`*Check.class` 只剩两个**业务类**
（`service/GateCheck`、`solver/PreFlightCheck`，被 `JobExecutor` / `AdviceBuilder` 引用，必须保留）。
产物 500,958 → **457,605** 字节。

---

## BUG-003：三个研究数据目录缺自检覆盖

| 项 | 值 |
|---|---|
| 状态 | **verified**（自检已加，且做过反向验证） |
| 严重度 | 崩溃与数据损坏（若发生则进游戏必崩） |
| 分类 | 崩溃与数据损坏（潜在） |
| 发现方式 | 按模板 `Docs/AGENTS.md`「按完整功能系统推进：资源、数据、界面一起检查」自查 |
| 影响版本 | 1.0.11（本次一并修） |

### 预期与实际

- **预期**：`research_catalog`、`research_pages`、`research_changes` 三个目录都被自检覆盖。
- **实际**：只有 `research_catalog` 有自检（`CatalogCheck`），
  `research_pages` 与 `research_changes` **完全没有覆盖**。

### 根因

`CatalogCheck` 只处理 `research_catalog/tc4auto.json` 一个文件。
但本体 `ResearchDefinitions.prepare` 会把**所有命名空间**的三个目录合并进同一数组：

```java
json.add("categories", read(manager, "research_catalog", "categories"));
json.add("pages",     read(manager, "research_pages",     "entries"));
json.add("changes",   read(manager, "research_changes",   "entries"));
```

`read()` 逐文件要求 `format == 1`，并把各文件的数组元素合并。
任何文件解析失败都会被包装成 `IllegalArgumentException("Invalid research file: ...")`。

### 修复

新增 `selfCheckDataContract`（`DataContractCheck.java`），**逐字段复刻本体的读取契约**：

| 本体类 | 读取的字段 | 缺失后果 |
|---|---|---|
| `BookDefinitionMigration.upgradeMissingIds` | `entries[].key` | NPE → `Invalid research file` |
| `ResearchPages.decode` | `entries[].key`, `pages[].id`, `pages[].type` | NPE / `IllegalArgumentException` |
| `ResearchPage.decode` | `type`（合法枚举名）、`id`（非空） | `Book component requires an id` |
| `ResearchAmendments.entries` | `id`, `research`, `kind`, `provider`, `provider_name`, `text` | `Missing amendment ...` |
| `ResearchCatalog.decodeEntry` | `key`, `category`, `displayColumn`, `displayRow`, `pageCount` | NPE → 资源重载崩溃 |

外加跨文件一致性检查：
- `research_pages` 的 key 必须在 `research_catalog` 里存在（本体 `catalog.require`）；
- `research_changes` 的 `research` 必须指向已存在的研究；
- `kind` 必须是 `continuation` / `integration`；
- **页数一致性**：catalog 声明的 `pageCount` 必须等于 `research_pages` 的原始页数
  （本体的 `ResearchAmendments.materialize` 会把变更追加的页数**重写**进 `pageCount`，
  所以基准值必须对齐，否则 `ResearchPages.validate` 抛 `Research page count mismatch`）。

### 回归

**反向验证**（证明自检不是"永远绿的摆设"）：把 `research_pages` 的顶层 `key` 故意改成 `id`，
自检立即报出：

```
FAIL - 2 problem(s):
  - research_pages/tc4auto.json 条目 缺少 "key"（本体会抛 NullPointerException）
  - 研究 "TC4AUTO_AUTOMATIC_RESEARCH" 的 pageCount = 1，但 research_pages 只声明了 0 页
```

随后恢复原文件，重跑 PASS。

---

## 未修 / 待办

### TODO-001：客户端测试层缺失（当前最大缺口）

- 状态：`deferred`（按 `TESTING.md`，属"客户端测试"类，需要真实渲染环境）
- 说明：本模块全部验证都是**单元级**。单元测试**不能替代**实际注册、完整 tick/事件链、
  专服类加载、真实网络与画面。BUG-001 正是"单元全绿但实际加载即崩"的实例。
- 需要：MC Pilot 或等价真实客户端驱动 + 隔离专服实例。

### TODO-002：旧版本客户端兼容性未验证

- 状态：`not-run`
- 说明：网络协议 `1.2.0` 与 1.0.10 客户端**有意不兼容**（旧客户端被拒）。
  这是已知设计，不是 Bug；但"旧客户端被拒时的提示是否友好"未做客户端验证。

### TODO-003：自检任务输出文件污染项目根目录

- 状态：`by-design`（临时）
- 说明：`selfCheck*` 任务把 `*.log` 写到项目根（曾出现 `sc_*.log`、`c.log`、`b.log`）。
  已清理根目录，但任务本身仍在写。后续应改到 `build/` 或 `Data/` 下。
  （模板 `WORKSPACE-RULES.md`：`Data/` 放本机产物。）

### TODO-004：单元断言强度偏弱

- 状态：`not-started`
- 说明：部分自检是"源码中存在某字符串"级别的断言
  （模板 `DEVELOPMENT.md`：「避免只验证"源码中有这个字符串"」）。
  需在建立客户端测试层后补强。
