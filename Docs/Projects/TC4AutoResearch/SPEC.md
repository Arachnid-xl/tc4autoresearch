# TC4AutoResearch：功能规格

> 依据模板 `Docs/Templates/FEATURE-SPEC.md`。
> 当前状态：**已实现（1.0.11 候选）**。

## 身份

- 模块 / 功能 ID：`tc4auto` / `TC4AUTO_AUTOMATIC_RESEARCH`
- 用户目标与需求依据：用户要求「一键研究」功能，且必须**先完成前置研究才能使用**，
  前置研究本身要**特别难**（不能太便宜）。
- 前置依赖与目标版本：Thaumcraft 4 Continuation 4.3.1（`thaumcraft` `[0.4.7,)`），
  Minecraft 1.20.1 / Forge `[47.4.23,48)` / Java 17。

## 玩家完整流程

1. **前置**：玩家须先完成本体研究 `RESEARCHER2`（研究精通）与 `RESEARCHDUPE`（研究复制）。
   这两条研究**不在本模组范围内**，由本体提供。
2. **解锁本模组能力**：玩家完成 `TC4AUTO_AUTOMATIC_RESEARCH`（本模组注入的研究条目）后，
   「一键研究」功能才可用。
3. **获取装置**：本模组在研究台（`research_table`）上提供自动解算能力。
4. **操作**：
   - 按 **V** —— 立即解算当前研究笔记。
   - 按住 **Shift+V** —— 开启**持续研究**：之后每放入一张新笔记，装置自动接力解算，
     无需反复按键。
5. **成本**：解算消耗研究要素（aspect），成本由所选**档位**与**解算目标**共同决定。
6. **反馈**：解算完成后可在研究台上**回放解算轨迹**，逐步查看每次摆放与要素消耗。
7. **统计**：`/tc4auto stats` 查看总次数、成功率、平均耗时、平均要素消耗；
   `/tc4auto stats reset` 清空。
8. **失败反馈**：要素不足、无连通路径等情形由装置给出反馈，不静默失败。

### 档位（tier）与解算目标（goal）

| 维度 | 取值 | 说明 |
|---|---|---|
| 档位 | 算力 / 时间 | 档位越高越快越贵 |
| 目标 | 连通优先 / 省料优先 / 平衡 | 与档位**互相独立**，可自由组合 |

- **连通优先**：只要连得通就行，省不省料无所谓。
- **省料优先**：在保证连通的前提下尽量省要素与墨水。
- **平衡**：介于两者之间。**默认值。**

## 行为契约

| 场景 | 前置与输入 | 操作 | 预期结果 | 不变量 / 负例 |
|---|---|---|---|---|
| 门禁未过 | 玩家未完成 `TC4AUTO_AUTOMATIC_RESEARCH` | 按 V | 功能不可用，给出提示 | **不得**任何解算行为发生；服务端判定，客户端不可绕过 |
| 正常解算 | 门禁已过，研究笔记在研究台上 | 按 V | 自动解算出一条连通路径并摆放要素 | 成本由服务端权威计算；要素守恒 |
| 持续研究 | 门禁已过，已开启持续研究 | 放入新笔记 | 自动接力解算，无需按键 | 每次放入触发一次，不得重复触发 |
| 切换目标 | 模式选择界面 | 选「省料优先」 | 后续解算按省料优先 | 目标与档位独立，切换目标不影响档位 |
| 无连通路径 | 笔记本身无解 | 按 V | 失败并反馈 | **不得**扣要素，不得产生半成品摆放 |
| 要素不足 | 要素不足 | 按 V | 失败并反馈 | **不得**部分扣除 |
| 旧客户端连接 | 1.0.10 客户端（协议 1.0.x） | 连接 | 被拒 | 已知且有意（见「兼容与变化」） |

## 实现边界

| 层面 | 内容 |
|---|---|
| 身份与注册 | `tc4auto`，Forge `@Mod`，加载侧：客户端 + 服务端 |
| 数据格式 | 三个数据目录：`research_catalog` / `research_pages` / `research_changes` |
| 保存 | 解算统计由**服务端**写档 |
| 同步 | `RequestAutoSolvePacket`（协议 `1.2.0`） |
| 配置 | 研究门禁分级（`requireAny` / `requireAll` / `requireSingle`）、档位、解算目标 |
| GUI | 模式选择界面（用户指定 `theme_full` 悬浮样式，`mode_select_only` 范围） |
| 资源 | `assets/tc4auto/textures/misc/r_tc4auto_automatic_research.png`（自制） |
| 获取途径 | 完成 `TC4AUTO_AUTOMATIC_RESEARCH` 后解锁 |
| 联动 | 无可选依赖（刻意保持零可选依赖） |
| 扩展点 | 无公开 API 承诺 |

### 研究条目规格

`TC4AUTO_AUTOMATIC_RESEARCH`：

| 字段 | 值 | 依据 |
|---|---|---|
| 分类 | `BASICS` | 与本体 `BASICS` 分类**同 key**，故 icon/background 必须与本体**完全一致** |
| icon | `thaumcraft:textures/items/thaumonomiconcheat.png` | 与本体 `legacy.json` 的 `BASICS` 逐字相同 |
| background | `thaumcraft:textures/gui/gui_researchback.png` | 同上 |
| icon_resource | `tc4auto:textures/misc/r_tc4auto_automatic_research.png` | 自有命名空间 → 归属 `tc4auto` |
| 前置 | `RESEARCHER2`, `RESEARCHDUPE` | 本体研究 |
| **complexity** | **3** | **本体硬性上限**（`0..3`）；`holes = complexity <= 1 ? 0 : complexity * 2` → 6 洞 |
| **warp** | **3** | 本体 `warp >= 0` |
| 要素总量 | **96** | 超过本体最高的 `ROD_primal_staff`（75） |
| 坐标 | `(5, 6)` | |

**难度表达方式（重要）**：本体的 `complexity` **不是**难度旋钮 —— 它表示
研究笔记上挖的洞数，硬上限 3。难度只能靠**要素总量**与**warp**表达。
这就是 BUG-001 的教训。

## 兼容与变化

| 项 | 内容 |
|---|---|
| 旧存档兼容 | 不改动玩家存档；统计数据在旧版本不存在时按缺省处理 |
| 配置兼容 | 配置项为新增，升级后保留用户已有值 |
| **网络协议** | `1.2.0` 与 1.0.10 客户端**不互操作**（旧客户端被拒）。**已知且有意的设计** |
| 前置模组 | 1.0.9 起**解除**了 1.7.10 旧版 TCAutoResearch 前置依赖 |
| 本版本变化 | 见 `RELEASE-NOTES.md` |

**不在本任务内**：客户端测试层、GameTest、多人联机平衡、公开 API。

## 验收

| 用例 | 类型 | 状态 |
|---|---|---|
| 研究目录 JSON 合法（`complexity <= 3` 等） | 单元 | pass（`selfCheckCatalog`） |
| 三个数据目录字段契约 | 单元 | pass（`selfCheckDataContract`，含反向验证） |
| 网络包往返 + 旧版兼容 | 单元 | pass（`selfCheckPacket`） |
| 门禁判定 | 单元 | pass（`selfCheckGate`） |
| 求解判据 | 单元 | pass（`selfCheck`） |
| 发行包不含测试代码 | 构建 | pass（构建产物核对） |
| GUI 视觉、按键路径、双端同步 | 客户端 | **not-run**（见 `TEST-PLAN.md` §4） |
| 服务端权威、持久化、专服类加载 | 服务端 | **not-run**（见 `TEST-PLAN.md` §3） |

**未经执行不填验收通过。**
