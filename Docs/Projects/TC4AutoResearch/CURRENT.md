# TC4AutoResearch：模块当前状态

> 依据模板 `Docs/CURRENT-STATE.md` + `Docs/Projects/<模块>/CURRENT.md` 规范。
> **只放当前可行动摘要**；详细历史进 `Docs/Projects/TC4AutoResearch/` 下的报告。

## 身份

| 项 | 值 |
|---|---|
| modid | `tc4auto` |
| 版本（当前候选） | **1.0.11** |
| 已发布版本 | 1.0.10 |
| 前置 | Thaumcraft 4 Continuation 4.3.1（`thaumcraft` `[0.4.7,)`） |
| 网络协议 | `1.2.0`（与 1.0.10 不兼容） |
| 代码位置 | `src/main/java/com/github/tc4auto/` |
| 文档位置 | `Docs/` |

## 当前候选

- 产物：`build/libs/TC4AutoResearch-重构版-1.0.11.jar`
- 变更范围：UI 优化、研究门禁（必须先研究）、一键研究难度提升、去除旧前置依赖、
  网络协议 1.2.0、新增 7 个自检任务。
- 详细清单见 `Docs/Projects/TC4AutoResearch/RELEASE-NOTES.md`。

## 已实现（1.0.11 候选）

| 系统 | 状态 |
|---|---|
| 一键研究（自动解算） | 已实现，服务端权威 |
| 研究门禁（必须先研究） | 已实现（`TC4AUTO_AUTOMATIC_RESEARCH`） |
| 门禁分级配置 | 已实现（`requireAny` / `requireAll` / `requireSingle`） |
| 模式选择界面 | 已实现（用户指定 `theme_full` 悬浮样式，mode_select_only 范围） |
| 统计与持久化 | 已实现（服务端写档） |
| 网络协议 | `1.2.0`（`RequestAutoSolvePacket` v1/v2/v3 三版兼容解码） |
| 研究目录自检 | 已实现（`selfCheckCatalog`） |
| 研究数据契约自检 | 已实现（`selfCheckDataContract`） |
| 网络包自检 | 已实现（`selfCheckPacket`） |
| 自检构建门禁 | 已实现（9 个自检接入 `jar` 的 `dependsOn`） |
| 自检独立 source set | 已实现（`src/selfcheck/java`，不进发行 JAR） |

## 已验证范围

**测试类型：仅单元级**（纯逻辑，自检任务不需要 Minecraft 运行时）。

| 自检任务 | 覆盖 | 类型 | 结果 |
|---|---|---|---|
| `selfCheck` | 求解逻辑判据 | 单元 | 通过 |
| `selfCheckClient` | 客户端面板几何 | 单元 | 通过 |
| `selfCheckIndependence` | 无旧版前置依赖 | 单元 | 通过 |
| `selfCheckContinuous` | 连续求解状态机 | 单元 | 通过 |
| `selfCheckModeColors` | 档位主题色 | 单元 | 通过 |
| `selfCheckGate` | 门禁判定 | 单元 | 通过 |
| `selfCheckPacket` | 网络包往返 + 旧版兼容 | 单元 | 通过 |
| `selfCheckCatalog` | 研究目录 JSON 合法性 | 单元 | 通过 |
| `selfCheckDataContract` | 三个数据目录的字段契约 | 单元 | 通过 |

**自检有效性已做反向验证**（非"永远绿的摆设"）：故意把 `research_pages` 顶层 `key` 改成 `id`，
自检立即报出「缺少 "key"（本体会抛 NullPointerException）」并令构建失败；恢复后重新 PASS。

**覆盖限制（重要）**：单元自检不能替代实际注册、完整 tick/事件链、专服类加载、真实网络与画面。
玩家报告的崩溃（`complexity: 5`）**正是"单元测试全绿但实际加载即崩"**的实例。
本模块目前**没有**客户端测试与服务端(GameTest)测试。

## 未测范围

| 项 | 状态 | 原因 |
|---|---|---|
| 客户端渲染 / GUI 实际点击 | `not-run` | 无 MC Pilot 或等价客户端驱动 |
| 服务端 GameTest | `not-run` | 工程未配置 GameTest run 与测试 source set |
| 真实双端网络 | `not-run` | 无隔离专服实例 |
| 独立专服类加载 | `not-run` | 无专服实例 |
| 旧版本客户端连接 1.0.11 | `not-run` | 协议 1.2.0 与 1.0.10 不兼容，旧客户端被拒 |
| 研究目录在实际游戏内加载 | `partial` | 玩家实测可用（用户反馈"没有任何错误"），但未见截图/录像证据 |

## 已知问题

- **协议 1.2.0 与 1.0.10 客户端不互操作** —— 已知且有意的设计，登记在 `SPEC.md` 兼容章节。
- 单元自检断言偏弱（多为"源码中存在某字符串"级别），需在建立客户端测试后补强。
- `selfCheck*` 任务输出 `*.log` 到项目根目录（曾污染根目录，已清理）。

## 本轮产物（2026-11-29）

- JAR：`build/libs/TC4AutoResearch-重构版-1.0.11.jar`，**457,847** 字节
- SHA-256（最近一次构建）：`422509930063B5530CEC78C652375B4AA75080F948C14362D5D008E65EA73B83`
- 相对上一候选（500,958 字节）减少 43 KB —— 自检类已移出发行包
- 条目 242 个；数据文件 3 个；自定义资源 3 个；`mods.toml` 版本 `1.0.11`
- 注：SHA-256 随 ZIP 时间戳变化（见 `RELEASE.md`），逐条目核对结果一致

## 下一步

1. 建立**客户端测试**层（按 `TESTING.md` 优先 MC Pilot 真实客户端）—— 这是当前最大缺口。
2. 按 `PITFALLS.md` 核对资源 ID 小写化 —— **已核对，全部合规**
   （`tc4auto:` / `thaumcraft:` 引用全小写；`textures/items/` 与 `textures/item/` 双路径由本体
   `external-resources.tsv` 保证，1.7.10 老资源由本体运行时提取）。
3. 把 `selfCheck*` 任务的输出重定向到 `build/` 或 `Data/` 下。
4. 补 `Tools/Coordination/claims.py` 到项目根并接入流程（当前为单 Agent，优先级低）。

## 报告指针

- `Docs/Projects/TC4AutoResearch/DELIVERY-1.0.11.md` —— 本轮交付清单
- `Docs/Projects/TC4AutoResearch/BUGS.md` —— Bug 台账
- `Docs/Projects/TC4AutoResearch/SPEC.md` —— 功能规格
- `Docs/Projects/TC4AutoResearch/TEST-PLAN.md` —— 测试计划与矩阵
- `Docs/Projects/TC4AutoResearch/RELEASE-NOTES.md` —— 发布说明
- `Docs/Archive/DELIVERY-1.0.11-2026-11-28.md` —— 上一轮交付清单（已归档）
