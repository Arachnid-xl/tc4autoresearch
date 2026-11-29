# TC4AutoResearch：测试计划与矩阵

> 依据模板 `Docs/Testing/TEST-PLAN.md` 与 `Docs/TESTING.md`。
> **结果状态只用** `pass / fail / blocked / not-run / deferred-by-user / not-applicable`。
> **没有执行不填 pass；没有适用性依据不填 not-applicable。**

## 1. 测试分类与工具分工

| 类型 | 定义 | 本项目使用 | 能证明 | 不能替代 |
|---|---|---|---|---|
| **单元测试** | 隔离的算法/规则/组件检查，不启动完整游戏世界 | 9 个 Gradle `selfCheck*` 任务 | 纯逻辑、解析、字段契约、编解码、边界 | 实际注册、完整 tick/事件链、专服类加载、真实网络与画面 |
| **服务端测试** | 本地隔离的真实 MC 权威逻辑环境 | **未建立** | 注册、配方、库存守恒、实体、权限、持久化 | 客户端真实输入、GUI、渲染、音效 |
| **客户端测试** | 启动有实际渲染的隔离客户端 | **未建立** | 实际输入路径、菜单、显示、模型、特效 | 只有客户端字段不能证明服务端权威状态 |

**工具**：MC Pilot 优先（尚未安装）；Forge GameTest（工程未配置 GameTest run 与测试 source set）；
电脑操作工具（仅在启动器/系统对话框等接口缺失环节使用）。

## 2. 单元测试矩阵（全部 `pass`）

| 任务 | 覆盖的行为契约 | 反例覆盖 | 结果 |
|---|---|---|---|
| `selfCheck` | 求解判据（NoteStats / ModeRecommender / AspectRouteAdvisor / PreFlightCheck） | 空输入、最小输入 | pass |
| `selfCheckClient` | 浮层面板几何 | 极小尺寸、越界 | pass |
| `selfCheckIndependence` | 不再依赖 1.7.10 旧版模组 | 扫描 `src/`、`resources/` 全文 | pass |
| `selfCheckContinuous` | 持续研究状态机（何时起解） | 真值表全组合 | pass |
| `selfCheckModeColors` | 悬停高亮 = 该档位主题色 | 全部档位 | pass |
| `selfCheckGate` | 研究门禁判定 | 全模式组合 | pass |
| `selfCheckPacket` | `RequestAutoSolvePacket` 编解码往返 | **协议 v1/v2/v3 旧版兼容** | pass |
| `selfCheckCatalog` | 研究目录 JSON 合法性（复刻本体 `ResearchDefinition` 构造器校验） | `complexity` 越界、`warp` 负值、重复 aspect、缺前置 | pass |
| `selfCheckDataContract` | 三个数据目录的字段契约（复刻本体 4 个解析器） | **已做反向验证**（见 §4） | pass |

### 自检的构建门禁地位

9 个任务全部接入 `jar` 的 `dependsOn`。**任一自检失败 → 构建失败 → 不产出 JAR**。
这把「玩家进游戏崩溃」前移成「构建失败」。

### 自检独立 source set

自检类位于 `src/selfcheck/java`，不进发行 JAR（详见 `BUGS.md` BUG-002）。

## 3. 服务端测试（`not-run`）

| 项 | 状态 | 原因 |
|---|---|---|
| GameTest 注册与执行 | `not-run` | 工程未配置 GameTest run 与测试 source set；`ForgeGameTestHooks` 的 production 启用条件未核实 |
| 研究门禁在服务端生效 | `not-run` | 无隔离专服实例 |
| 解算成本的服务端权威性 | `not-run` | 无隔离专服实例 |
| 统计写档与重载后保留 | `not-run` | 无隔离专服实例 |
| 独立专服的类加载 | `not-run` | 无隔离专服实例 |
| 旧客户端连 1.0.11 被拒的表现 | `not-run` | 无隔离专服实例 |

## 4. 客户端测试（`not-run`）

| 项 | 状态 | 原因 |
|---|---|---|
| 进游戏、打开模式选择界面 | `not-run` | 无 MC Pilot 或等价客户端驱动 |
| GUI 实际点击、悬停高亮、拖动 | `not-run` | 同上 |
| 一键研究（V / Shift+V）的真实按键路径 | `not-run` | 同上 |
| 真实双端网络同步 | `not-run` | 无隔离专服实例 |
| 资源加载：研究图标与页面渲染 | `not-run` | 同上（**已知风险**：本体纹理由运行时从 1.7.10 老版本提取，见 §6） |
| 截图 / 录像审阅 | `not-run` | 同上 |

### 反向验证（自检有效性证明）

> 模板 `DEVELOPMENT.md`：「避免只验证"源码中有这个字符串"」，
> `TESTING.md`：「验证测试框架确实执行并能报告失败」。

把 `research_pages/tc4auto.json` 的顶层 `"key"` 故意改成 `"id"`（模拟 BUG-001 同类的崩溃），
`selfCheckDataContract` 立即报出并令构建失败：

```
[DataContractCheck] FAIL - 2 problem(s):
  - research_pages/tc4auto.json 条目 缺少 "key"（本体会抛 NullPointerException）
  - 研究 "TC4AUTO_AUTOMATIC_RESEARCH" 的 pageCount = 1，但 research_pages 只声明了 0 页
     —— 本体 materialize 会把 pageCount 重写成 2，而 validate 期望 2，基准值对不上
        会抛 Research page count mismatch
```

恢复原文件后重跑 PASS。**这证明自检确实在执行并能报告失败，不是永远绿的摆设。**

## 5. 用户验收证据

| 项 | 状态 | 来源与范围 |
|---|---|---|
| 玩家实测「没有任何错误」 | `pass`（用户口述） | 用户在 1.0.11 前的候选上实测；**无截图/录像**，不覆盖视觉验收 |
| 玩家报告的崩溃 | `fail` → 已修 | 崩溃报告 zip；根因 `complexity: 5`，已改为 3 |

**说明**：按模板 `TESTING.md`「不得虚增测试计数」与 `BUG-POLICY.md`
「用户完成的验收可以作为注明来源和范围的证据」——
用户口述的实测只覆盖"能进游戏且不报错"，**不等于** GUI 视觉、按键路径或网络同步已验证。

## 6. 已知风险与边界

| 风险 | 说明 | 缓解 |
|---|---|---|
| 本体纹理运行时提取 | 本体 JAR 内**没有** `gui_researchback.png`、`misc/r_*.png`、`items/thaumonomiconcheat.png`；本体 `external-resources.tsv` 记录它们从 1.7.10 老版本 JAR 提取 | 我们引用的路径与本体 `legacy.json` **完全一致**，随本体一同提取；若本体未下载老资源，则研究与页面图标会显示为缺失纹理（**未验证**） |
| 分类外观一致性 | 我们的 `BASICS` 分类 icon/background 与本体 `BASICS` **完全相同** —— 本体 `ResearchDefinitions.decode` 要求同 key 分类的 icon 与 background 一致，否则抛 `Conflicting research category artwork` | 已逐字比对，一致 ✓ |
| 协议不兼容 | `1.2.0` 与 1.0.10 客户端不互操作 | 已知设计（`SPEC.md` 兼容章节）；客户端表现未验证 |
| 单元断言强度 | 部分自检偏"字符串存在"级别 | TODO-004，待客户端测试层建立后补强 |

## 7. 下一轮要做的

1. 建立客户端测试层（MC Pilot 或等价）—— 覆盖 §4 全部 `not-run` 项。
2. 建立 GameTest source set + `runGameTestServer` —— 覆盖 §3 全部 `not-run` 项。
3. 建立隔离专服实例，验证双端网络与独立专服类加载。
4. 补强 TODO-004 的单元断言强度。
5. 补 `Tools/Coordination/claims.py`，接入多 Agent 协作协议（当前单 Agent，优先级低）。
