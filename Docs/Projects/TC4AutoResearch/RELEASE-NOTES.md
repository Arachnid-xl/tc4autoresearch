# TC4AutoResearch 1.0.11 — 发布说明

> 依据模板 `Docs/Templates/RELEASE-NOTES.md` 与 `Docs/RELEASE.md`。
> **没有执行的检查不得填通过。**

## 版本

| 项 | 值 |
|---|---|
| 版本 | **1.0.11** |
| 上一版本 | 1.0.10 |
| modid | `tc4auto` |
| 网络协议 | `1.2.0`（**与 1.0.10 客户端不互操作**） |
| 前置 | Thaumcraft 4 Continuation 4.3.1（`thaumcraft` `[0.4.7,)`） |
| 产物 | `build/libs/TC4AutoResearch-重构版-1.0.11.jar`，457,847 字节 |
| SHA-256 | `422509930063B5530CEC78C652375B4AA75080F948C14362D5D008E65EA73B83` |

> 注：SHA-256 随 ZIP 时间戳变化而变化（模板 `RELEASE.md`：「重新构建改变 ZIP 时间戳时，
> 整包哈希变化不必然意味着代码变化，需要逐条目检查」）。逐条目核对：242 条，
> 数据文件 3 个、自定义资源 3 个、`mods.toml` 版本 `1.0.11` —— 与上一候选一致。

## 玩家可见变化

### 修复

- **修复进游戏必崩**：研究条目 `TC4AUTO_AUTOMATIC_RESEARCH` 的 `complexity` 越界
  （本体上限 3，此前为 5），导致资源重载阶段抛
  `IllegalArgumentException: Invalid research values`。
  → 已改为 3（本体允许的最大值，6 个洞），难度改由**要素总量**表达：**96**（此前 57），
  另加 `warp: 3`，超过本体最高的基础研究条目。

> **更新日志同步修正**：`CHANGELOG.md` 与游戏内 `mods.toml` 的 1.0.11 段落原先写的是
> `complexity 5` / 要素 57 / `displayRow 4`（崩溃前的值）。已按 `BUG-POLICY.md`
> 「保留失败历史，用最新有效结果更新当前结论」修正，并保留「崩溃与修正」说明段落
> 记录原值与根因。

### 功能

- **研究门禁**：必须先完成 `TC4AUTO_AUTOMATIC_RESEARCH` 才能使用一键研究。
  门禁分级可配置：`requireAny` / `requireAll` / `requireSingle`。
- **解算目标**：新增「连通优先 / 省料优先 / 平衡」，与档位互相独立。默认**平衡**。
- **持续研究**：按住 **Shift+V** 开启，之后每放入一张新笔记自动接力解算。
- **解算轨迹回放**：解算完成后可在研究台上逐步回放摆放与要素消耗。
- **统计**：`/tc4auto stats`（总次数、成功率、平均耗时、平均要素消耗）、
  `/tc4auto stats reset`。
- **模式选择界面**优化：悬停高亮改为**该档位自己的主题色**（`theme_full` 样式），
  作用范围限于模式选择界面。

### 变更

- **解除旧前置依赖**：不再需要 1.7.10 时代的 TCAutoResearch。
- **网络协议升至 `1.2.0`**：与 1.0.10 客户端**不互操作**（旧客户端会被拒绝连接）。
  这是有意为之的破坏性变更。

## 兼容与迁移注意

| 项 | 注意 |
|---|---|
| 旧客户端 | 1.0.10 客户端无法连接 1.0.11 服务端（协议不同）。需两端同时升级。 |
| 旧存档 | 不受影响。统计数据在旧版本不存在时按缺省处理。 |
| 旧配置 | 新配置项按缺省填充，用户已有值保留。 |
| 依赖范围 | `thaumcraft` `[0.4.7,)`、`forge` `[47.4.23,48)`、`minecraft` `[1.20.1,1.20.2)` |

## 实际验证

**已执行（单元级，9/9 通过）**：

| 任务 | 覆盖 |
|---|---|
| `selfCheck` | 求解判据 |
| `selfCheckClient` | 客户端面板几何 |
| `selfCheckIndependence` | 无旧版前置依赖 |
| `selfCheckContinuous` | 持续研究状态机 |
| `selfCheckModeColors` | 档位主题色 |
| `selfCheckGate` | 研究门禁判定 |
| `selfCheckPacket` | 网络包往返 + 旧版兼容 |
| `selfCheckCatalog` | 研究目录 JSON 合法性（复刻本体构造器校验） |
| `selfCheckDataContract` | 三个数据目录字段契约（复刻本体 4 个解析器） |

- **自检有效性已做反向验证**：故意破坏 `research_pages` 的顶层字段，自检立即报错并令构建失败。
- **构建门禁**：9 个自检接入 `jar` 的 `dependsOn`，任一失败即不产出 JAR。
- **发行包核对**：242 条目；自检类**已移出**发行包（只剩 2 个业务类 `*Check`）。

**未执行**：

| 项 | 状态 | 原因 |
|---|---|---|
| 客户端渲染 / GUI 点击 / 按键路径 | `not-run` | 无 MC Pilot 或等价客户端驱动 |
| 服务端 GameTest | `not-run` | 工程未配置 GameTest run 与测试 source set |
| 真实双端网络 | `not-run` | 无隔离专服实例 |
| 独立专服类加载 | `not-run` | 无隔离专服实例 |
| 截图 / 录像审阅 | `not-run` | 同上 |
| 旧客户端被拒时的提示表现 | `not-run` | 同上 |

**玩家验收**：用户口述「实测没有任何错误」（1.0.11 前的候选）。无截图/录像，
**不覆盖**视觉验收与按键路径验收。

## 已知问题

- 本体 JAR 内**不含** `gui_researchback.png`、`misc/r_*.png`、`items/thaumonomiconcheat.png`；
  本体 `external-resources.tsv` 记录它们在运行时从 1.7.10 老版本 JAR 提取。
  我们引用的路径与本体 `legacy.json` **完全一致**，故随本体一同提取。
  **但若本体未下载老资源，研究与页面图标会显示为缺失纹理 —— 此项未验证。**
- 部分单元自检的断言偏"源码中存在某字符串"级别，强度偏弱（见 `BUGS.md` TODO-004）。
