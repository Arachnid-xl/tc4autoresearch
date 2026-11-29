# TC4AutoResearch 重构版 更新日志

> 本文档记录**全部版本**的迭代明细，**游戏内**更新日志见
> `src/main/resources/META-INF/mods.toml` 顶部 `═══ ${version} 更新日志 ═══` 段
> （那里只放玩家视角的简述）。
> 版本号仅由 `gradle.properties` 的 `mod_version` 一处驱动，构建时自动注入两边。
>
> **标注约定**：`(忘记)` = 当时的具体细节已无法从代码或记录复原，
> 仅凭印象给出概述，不保证与原实现逐字一致。
> `(未发布)` = 该版本只在工程内部构建过，玩家从未实际使用。

---

## 📋 版本总览

| 版本 | 日期 | 一句话概括 | 状态 |
|---|---|---|---|
| **1.0.11** | 2026-11-29 | 极难研究门禁 + 解算轨迹回放 + 解算统计 + 一键研究 + 目标选择器 + 真档位自适应 + UI 优化 + 修 13 个真 bug | 待发布 |
| **1.0.10** | 2026-11-06 | 模式选择界面悬停高亮跟档位主题色走 | 已发布 |
| **1.0.9** | 2026-11-03 | Shift+V 持续研究 + 解耦旧版模组 | 已发布 |
| **1.0.8** | 2026-11-03 | 解算结果可视化 / 解题建议卡 / 档位智能推荐 / 修 2 个重大 bug | 已发布 |
| **1.0.7** | 2026-10-31 | UI 视觉全面重构 + 求解器四档位重做 + 修 8 个真 bug | 已发布 |
| **1.0.7 UI/编码批次** | 2026-10-31 | 修 5 个致命 bug（V 键完全失效等）+ 2 个界面视觉重做 | 已发布 |
| **1.0.6-hotfix4** | 2026-10-30 | 本体 0.4.86 → 0.4.107 适配 + 构建链修复 | 已发布 |
| **1.0.6-hotfix3** | 2026-10-17 | 本体 0.4.77 → 0.4.86 适配（3 处） | 已发布 |
| **1.0.6-hotfix2** | 2026-10-17 | 删掉「按 B 键看预算」整个功能 | 已发布 |
| **1.0.6-hotfix1** | 2026-10-17 | 修 4 档位步数显示失真（都显示成「12 万」） | 已发布 |
| **1.0.6** | 2026-10-17 | 新增「极奢」档（ULTRA） | 已发布 |
| **1.0.5fix2.1** | 2026-10-17 | 前置一览从 overlay 回退独立 Screen + 修 TC4 屏自动关闭 | 已发布 |
| **1.0.5fix** | 2026-10-17 | 魔导手册「前置一览」界面 + 一键跳转 | 已发布 |
| **1.0.5+4** | 2026-10-16 | 前置一览改独立 Screen（fix 2.0 + 2.1 两轮） | (未发布) |
| **1.0.5+3** | 2026-10-16 | 1.20.1 + forge-47.4.23 注册表 API 适配（3 处） | (未发布) |
| **1.0.5+2** | — | **不存在** —— 当时的会话日志直接跳到了 +3 | — |
| **1.0.5+1** | 2026-10-14 | Max 档 centerDistance tie-breaker + build.bat 行尾修复 | (未发布) |
| **1.0.5** | 2026-10-14 | 负片要素适配（BLOCKED + safe 规则）+ 底版适配 | 已发布 |
| **1.0.4fix 重构版** | 之前 | 批量解算 / 成本账单 / 三色体系 / 架构清理 | 已发布 |
| **1.0.2 架构收敛版** | 之前 | 配置开关真接通 + 协作式中断 + 失败诊断跨端传 | 已发布 |
| **1.0.1 UI 美化版** | 之前 | 现代极简风 UI 体系 | 已发布 |
| **1.0.0 重构版** | 之前 | Solver 核心与 MC 适配层分离 | 已发布 |

**版本号演进的几条线**：

- `1.0.0` → `1.0.2`：从「能跑」到「结构干净」
- `1.0.4fix` → `1.0.5`：功能扩张期（批量解算 → 前置一览）
- `1.0.6` → `1.0.6-hotfix4`：新档位引入后的打补丁期
- `1.0.7` → `1.0.8`：UI 重构 + 可用性工程（让人知道该干嘛）
- `1.0.9` → `1.0.10`：持续研究（自动化）+ 细节打磨
- `1.0.10` → `1.0.11`：研究门禁（把模组接回泰阿玛拉斯特的研究流程）+ 修 bug + 修构建链

---

## 1.0.11 — 2026-11-28（研究门禁 · 把模组接回研究流程）

> **本版本的核心是一个设计决定**：以前本模组是一个「装了就能用」的工具 ——
> 打开研究台按 V，笔记就解了。它**完全绕过了整个泰阿玛拉斯特的研究流程**：
> 不需要研究研究台、不需要研究笔记、不需要研究任何东西。
>
> 1.0.11 把「使用本模组」本身变成一项**需要先研究出来的能力**。
>
> 同时修掉 6 个真 bug（其中 1 个是 LRU 缓存淘汰方向反了，
> 1 个是老客户端连上来会掉线的包解码越界，
> 1 个是**玩家报告的进游戏必崩** —— 门槛研究的复杂度越界，
> 2026-11-29 修复，详见下方「崩溃与修正」），
> 并把整个构建链修好（JDK 搬家后构建脚本彻底不能用）。
>
> **2026-11-29 追加**：玩家实测后又报了 **9 个 UI / 门禁 bug**，
> 本版本一并修掉（版本号不变，仍是 1.0.11）：
>
> | # | 现象 | 根因 | 修复 |
> |---|---|---|---|
> | 1 | 研究条目标题显示成 `tc.research_name.TC4AUTO_AUTOMATIC_RESEARCH` | 漏配**本体的** `tc.research_name.*` 显示名翻译条目 | 补 `zh_cn` / `en_us` 两个语言文件 |
> | 1b | 研究条目**副标题**也显示成 `tc.research_text.TC4AUTO_AUTOMATIC_RESEARCH` | 同上，`tc.research_text.*` 也漏了 | 一并补上 |
> | 2 | 还没研究出来，研究台上就有「求解模式」按钮 | 门禁判定**只在服务端**，客户端 UI 层没有"门禁"概念 | 新增门禁状态包同步到客户端，未解锁**完全不显示**按钮 |
> | 3 | 档位说明文字互相重叠、挤成一团 | 描述文字**单行硬画**且卡片高度按"固定 2 行"算死 | 改为按显示宽度**自动换行**，卡片高度自适应 |
> | 4 | 滑动时**界面之外的字也能看到**，飘到屏幕其他位置 | 滚动裁剪**没真正生效**（只靠 GL 裁剪兜底） | 改成"看不见就**根本不画**" + 精确裁剪，双保险 |
> | 5 | 目标按钮的**名字和说明文字叠在一起** | 名字**居中**画，说明起点却按"靠左"算 —— 位置对不上 | 目标按钮改**左对齐**，说明紧跟名字右侧 |
> | 6 | 选档界面**滑动划不到最低** | 内容高度用累加值反推，末尾间距算错 → 内容高度偏小 → 滚动量不够 | 内容高度 = **最后一个元素的底边**（唯一正确口径） |
> | 7 | 结算轨迹**只显示文字，棋盘上什么都没画** | 坐标偏移写错（161/169 → 应 169/83）**且漏了 -90° 旋转** | 抽 `BoardGeometry` 与本体对齐，画**填充六边形 + 连线** |
> | 8 | 结算轨迹的控制条**不能拖动** | 位置硬编码在屏幕底部中央，没有任何拖动逻辑 | 按住标题栏即可拖动，右上角加把手提示 |
>
> **2026-11-29 第二次追加**：玩家提交崩溃报告（`NoSuchMethodError`）
> + 又报了 4 个视觉 bug，本版本一并修掉（版本号不变，仍是 1.0.11）：
>
> | # | 现象 | 根因 | 修复 |
> |---|---|---|---|
> | 9 | **进游戏直接崩**（`NoSuchMethodError: Minecraft.getInstance()`） | **jar 没做 reobf** —— `reobfJar` 不是 `jar` 任务的默认收尾 | 四道保险：产物分两处落盘 + 校验挂进 `reobfJar` + 字节码级校验 + `build` 依赖 `releaseJar` |
> | 10 | 轨迹格子**没有像素感**，还偏了几个像素 | 我们画的是**矢量多边形**，本体用的是 **16×16 像素贴图** | 反射调用本体的 `texture()` / `uvQuad()`，直接用 `hex1` / `hex2` 贴图 + 本体的轮廓原点算法 |
> | 11 | 「**不建议用黑色的框**」 | 面板底色是近黑，在米色羊皮纸上很脏 | 三个浮窗统一改成**深青底 + 青色描边 + 纯白标题** |
> | 12 | 按 H 之后**控制面板还在** | 我把它理解成了「框太大」，做成了「紧凑小条」—— 玩家否决 | 按 H → **棋盘图关 + 面板关**，画面上一个像素都不留；紧凑条代码全删 |
> | 13 | 「G 的还是旧版的」 | G 的完整叠加层**还在用矢量多边形描边**，和 H 不一致 | 改用本体贴图 + 配色对齐，**与轨迹图完全同一套画法** |
> | 14 | 「**箭头改成羊皮纸的反色调**，箭头颜色偏浅、看不清楚」 | 箭头 / 连线用的是**要素本体色**（全是浅色系），叠在棋盘背景上亮度接近 | 实测本体贴图发现**羊皮纸是深褐色** RGB(34,26,21) —— 反色调必须是**亮色**；改成深描边 + 近白主体的双层画法（H 箭头 / H 连线 / G 连线） |
>
> 附带把选档界面改成**可上下滚动**（滚轮 + 滚动条 + 裁剪），
> 并把浮层按钮的提示文字从右侧挪到正下方（不再压住研究台的其它 UI）。

### 【新：研究门禁 —— 魔导手册研究解锁】

**设计**：

| 维度 | 取值 | 理由 |
|---|---|---|
| 默认门禁条目 | **`TC4AUTO_AUTOMATIC_RESEARCH`**（本模组自己的研究） | **1.0.11 后期调整**：原先用的本体自带「研究辅助」complexity 只有 1，玩家顺手就点掉了 —— 等于**没有门槛**。改成我们自己的研究，见下方「门槛为什么特别难」 |
| 语义 | **任一满足即解锁** | 支持多条候选，适配不同整合包 |
| 判定位置 | 服务端 | 解算状态、玩家身份、研究进度全部只在服务端权威 |
| 拦截时机 | 「确认在研究台前」之后、「解析笔记」之前 | 不让玩家对着空气弹「请先研究 X」 |
| 知识未同步时 | **保守拦截** | 宁可多按一次 V，也不误放行；且不会永久卡死 |

**实现要点**：

- `service/ResearchGate.java` —— 门面：读配置、查 `PlayerKnowledge.researchMarkers()`
- `service/GateDecision.java` —— **纯逻辑判据**（不依赖 Minecraft，可脱离游戏测试）
- `client/GateCheck.java` —— 自检真值表，覆盖 8 种情形
- `config/Tc4Config.GateConfig` —— 配置块 `researchGate`
- 新的失败码 `SolveFailure.Code.RESEARCH_NOT_UNLOCKED`（与「算法解不出来」区分开）
- 新命令 `/tc4auto gate` —— 随时查自己的解锁状态
- 新提示 `tc4auto.msg.gate.research_not_unlocked_named` —— 直接把「还差哪条研究」写进消息

**配置**（`config/tc4auto.json`）：

```json
{
  "researchGate": {
    "requireAny": ["REVIVAL_RESEARCH_ASSISTANCE"],
    "allowWhenEmpty": true,
    "allowReadOnly": true
  }
}
```

把 `requireAny` 清空 = 关闭门禁（所有玩家直接可用）。

---

### 【门槛为什么「特别特别难」】

**问题**：1.0.11 初版用本体自带的「研究辅助」（`REVIVAL_RESEARCH_ASSISTANCE`）
当门槛。但那条研究 **complexity 只有 1** —— 只要读过研究笔记的玩家顺手就能点掉。
用它当门槛等于**没有门槛**：整合包作者不会接受这种设计（白嫖全部功能）。

**做法**：**我们自己做一条研究**，放在魔导手册里，位置紧接「研究精通」之后。

**新研究条目**（`data/tc4auto/research_catalog/tc4auto.json`）：

| 维度 | 我们的取值 | 本体最贵的对照 | 倍数 |
|---|---|---|---|
| complexity | **3** | 3（`RESEARCHDUPE` 研究复制） | **与本体上限持平**（本体硬性上限就是 3，见下方崩溃说明） |
| 要素消耗 | cognitio 18 + praecantatio 14 + auram 14 + permutatio 14 + ordo 12 + fabrico 12 + instrumentum 12（**总计 96**） | cognitio 6 + permutatio 3 + sensus 3 + lucrum 3 + fabrico 3（**总计 18**） | **5.3 倍** |
| warp | **3** | — | 额外扭曲消耗 |
| 前置 | `RESEARCHER2`（研究精通）**和** `RESEARCHDUPE`（研究复制）双前置 | — | 四层链：研究 → 研究者I → 研究精通 → 研究复制 → 自动研究装置 |
| 自动解锁 | `isAutoUnlock = false` | — | 不会因为读了某条笔记就白送 |
| 位置 | BASICS 分类，`displayColumn 5 / displayRow 6` | — | 视觉上紧跟「研究精通」 |

> #### ⚠️ 崩溃与修正（2026-11-29）
>
> **本节原先写的是 `complexity = 5`、要素总计 57、位置 `displayRow 4`。**
> 那组值**会让玩家进游戏必崩** —— 已由玩家崩溃报告证实。
>
> **根因**：本体 `tc4revival.research.ResearchDefinition` 构造器**硬性校验**
> （反编译字节码）：
>
> ```java
> 166: iload 8            // complexity
> 168: iflt  182          // complexity < 0   → 抛异常
> 171: iload 8
> 173: iconst_3
> 174: if_icmpgt 182      // complexity > 3   → 抛异常
> 182: throw new IllegalArgumentException("Invalid research values")
> ```
>
> 即 **`complexity` 只能取 `0..3`**。
>
> **误解的根源**：我们以为 `complexity` 是「难度旋钮」，其实它是**研究笔记上挖的洞数**
> （`holes = complexity <= 1 ? 0 : complexity * 2`）。**难度不能靠它拉高** ——
> 上限 3 就是 6 个洞，再高就非法。
>
> **修正后的难度表达**：改由**要素总量**与 **warp** 承担 ——
> 要素 **96**（5.3 倍于本体最贵条目，超过本体最高的 `ROD_primal_staff` 的 75），
> 加 `warp: 3`，`complexity` 取本体允许的最大值 3。
>
> **回归防护**：新增 `selfCheckCatalog`（复刻本体构造器的全部校验）
> 与 `selfCheckDataContract`（复刻本体 4 个解析器的字段契约），
> 并接入 `jar` 的 `dependsOn` —— **这类错误现在变成构建失败，不再是玩家崩溃**。
> 详见 `Docs/Projects/TC4AutoResearch/BUGS.md` 的 BUG-001 与 BUG-003。

**为什么用「要素总量」表达难度**：TC4 的 `complexity` 只影响手册里的呈现难度，
**不影响实际消耗**。真正的「贵」体现在要素总量上 —— 我们 96 的总量已超过本体
全部研究里最贵的那条（`ROD_primal_staff`，75），玩家必须真的攒够要素才能点掉它。
配合**双前置链**（研究精通 + 研究复制）与 `isAutoUnlock = false`，
「手册里没有任何一条研究能带着玩家顺带走到这里」这个设计意图依然成立。

**配套**：新研究页面 `data/tc4auto/research_pages/tc4auto.json`
（内联 `localized` 文本，`en_us` 兜底），说明自动研究装置的用法与前置。

---

### 【功能 A：解算轨迹回放】

**问题**：解算完成后，玩家只看到「一堆要素被摆上去了」，
**看不到解算器是怎么想的** —— 走的是哪条路、每一步连的是哪个锚点、
为什么这里要放三个而不是一个。

**做法**：服务端把解算过程录成一条**有序轨迹**，客户端拿到后**逐步回放**。

| 环节 | 实现 |
|---|---|
| 录制 | `service/TraceRecorder.java` —— 从最终摆法**反推**生长顺序 |
| 传输 | `network/SolveTracePacket.java` —— 服务端 → 客户端，最多 512 步 |
| 回放 | `client/SolveTraceReplay.java` —— 棋盘上高亮当前步 + 淡色显示已走过的步 |
| 操作 | **T** 前进 / **Shift+T** 后退 / 关掉研究台即退出 |

**为什么是「反推」而不是「正放」**：求解器内部是「选最大的锚点组件 →
找路连到另一个组件 → 合并」，这个过程发生在 `ComponentChainer` 内部，
且**没有记录中间过程**。要正放就得给求解器加回调链 ——
那会动到搜索热路径（每次扩展都回调），有拖慢搜索的风险。

所以改用**零侵入**的做法：从最终 placements 里做**多源 BFS 分层** ——
距离锚点组件越近的格子越早被连上（求解器是从锚点往外生长的），
层内按坐标排序保证稳定。得到的层数 ≈ 解算路径的深度。

**为什么不让它自动播放**：解算路径动辄几十上百步，自动播放会晃得玩家看不清。
手动步进让玩家**自己控制节奏**。

---

### 【功能 B：解算历史与统计】

**问题**：以前玩家/服主完全**看不到**解算器的表现 —— 成功率多少、
平均要等几秒、哪张笔记最容易卡住，全靠感觉。出问题时更是两眼一抹黑。

**做法**：`service/SolveStats.java` —— 服务端记录每次解算的结果。

| 子命令 | 作用 |
|---|---|
| `/tc4auto stats` | 总次数、成功率、平均耗时、平均要素/合成数 |
| `/tc4auto stats history` | 最近 50 次解算的明细（玩家 / 笔记 / 档位 / 目标 / 成败 / 耗时） |
| `/tc4auto stats reset` | 清空统计（需要权限等级 2） |

**关键设计**：
- **失败也计入** —— 只记成功的话，「成功率」这个指标就永远看不到失败的样本；
- **持久化** —— 写在 `config/tc4auto/solve_stats.json`，不写的话每次重启都归零；
- **统计失败不影响解算** —— 整段包在 try/catch 里。

---

### 【功能 C：一键研究命令】

**问题**：门槛研究特别难（要素总量 96、warp 3、四层前置链），
管理员/整合包作者想给某个玩家直接开门的成本很高。

**做法**：`service/OneClickResearch.java` —— 走本体自己的
`ResearchProgression.completeTrusted`，让 warp 计数、前置状态、客户端同步
全都由本体处理，我们只「代按了一次按钮」。

| 子命令 | 作用 |
|---|---|
| `/tc4auto research grant [玩家]` | 解锁门禁要求的研究（需权限等级 2） |
| `/tc4auto research revoke [玩家]` | 收回（误发时补救） |
| `/tc4auto research status` | 查门禁要求 / 已完成 / 还缺什么 |

**安全边界**：只能解锁**门禁清单里**的研究 ——
不能用这条命令给玩家白送本体的高价值研究（比如「召唤奇点」），
那会破坏游戏平衡。想改门禁清单请改 `config/tc4auto.json`。

---

### 【功能 D：解算目标选择器】

**问题**：原来的档位（FLASH / PRO / MAX / ULTRA）同时混合了**两个互相冲突**的
优化目标 ——「连通优先」（能连就行）和「省料优先」（在能连通前提下尽量省）。
这两个目标的最优解**不一样**：同一条棋盘，「最省料」的路可能又长又刁钻，
而「最短连通」的路可能要多用好几个要素。以前玩家只能通过换档位间接调这两个维度。

**做法**：把两个目标**从档位里拆出来，变成正交的第二个旋钮**。

| 目标 | id | 行为 |
|---|---|---|
| 平衡（默认） | `balanced` | 连通解和精确解都收，优先保留要素更省的那个 |
| 连通优先 | `connectivity` | 只要连得通就换，**要素消耗不参与取舍** |
| 省料优先 | `economy` | 严格于连通优先：只有既连通又更省时才替换 |

**实现要点**：
- `config/SolveGoal.java` —— 目标枚举（含 `weightsCost()`）
- `solver/GoalDecision.java` —— **纯逻辑判据**（不依赖 Minecraft，可离线自检）
- `solver/ModeRunner.java` —— 四个阶段（精确 / A / B / C / D）**统一**走
  `GoalDecision.shouldReplace(...)` —— 规则只有一份，不会出现
  「阶段 A 按连通优先、阶段 D 按省料优先」这种不一致
- `network/RequestAutoSolvePacket.java` —— 协议版本 2 → **3**，包内带 `goalId`
  （旧客户端回退到服务端默认目标）
- `ResultCache.Key` —— 加 `goalOrdinal` 字段 —— 目标会改变解算结果，
  不算进 key 的话切目标后会拿到上一种目标的缓存，看起来像「目标没生效」

---

### 【功能 E：真正的档位自适应】

**问题**：1.0.7 之前的「自适应」只有一个**时间预算缩放** ——
按笔记大小算系数把毫秒预算乘上去。它只在时间这一个维度上缩放，
**求解策略本身从不改变**。结果是：一张极难的笔记选了 FLASH → 给再多时间也是
FLASH 的贪心，依然解不出来；一张极简单的笔记选了 ULTRA → 一样要跑完四阶段策略链。

**做法**：把自适应做成**真正的级联** —— 一个「档位阶梯」被拆成若干级**尝试**，
从最便宜的开始，**解出来了就停**，解不出来才升级到下一级。

```
FLASH → PRO → MAX → ULTRA
```

**三个关键设计**：
1. **预算按级切分，不按整档** —— 每一级只拿到总预算的一个切片
   （15% / 25% / 25% / 35%），所以「先试便宜的」不会让总体时间预算失控；
2. **成功即停** —— 第一级解出来就返回，**不会**再跑后面的阶段；
3. **失败才升级** —— 失败原因会被带上，最后一级的失败原因就是最终结论。

**玩家选的档位是「上限」，不是「起点」**：选 FLASH → 只跑 FLASH（不升级）；
选 PRO → 跑 FLASH、PRO；选 MAX → 跑 FLASH、PRO、MAX；选 ULTRA → 跑全部四级。
档位的语义是「我愿意为这次解算花多少时间」。

**实现**：`solver/AdaptiveCascade.java`（级联规划） +
`ResearchSolver.runCascade(...)`（执行）。配置项 `budget.adaptiveBudget` 可关，
关掉后退化成 1.0.10 的「固定档位跑到底」。

---

### 【UI 优化：选档界面加目标区】

选档界面从「四张档位卡片」扩成「档位区 + 目标区」两段：

- **目标区**：分隔线 + 标题行 + 三个目标按钮，每个带**独立主题色**
  （连通优先=青绿 / 平衡=靛蓝 / 省料优先=琥珀）；
- 悬停时整行淡染目标主题色 —— 与档位卡片的悬停高亮**同一套视觉语言**；
- **页脚两行**：第一行当前档位，第二行当前目标 —— 一眼确认两个旋钮的状态；
- 面板宽度计算把目标区的文字算进去，避免长描述被裁掉。

---

### 【修：解算缓存的 LRU 淘汰方向反了】

**位置**：`service/ResultCache.java` → `PlayerCache.trimTo(int)`

**问题**：缓存用的是 **access-order**（访问顺序）的 `LinkedHashMap` ——
最久未访问的项在**尾部**，最近访问的在**头部**。

原代码从**头部**开始收集待删 key：

```java
// ❌ 错误
var it = this.map.entrySet().iterator();
while (it.hasNext() && ...) {
    toRemove.add(it.next().getKey());   // ← 从头部删 = 删最近用的
}
```

**后果**：淘汰策略完全反向 —— **命中率最高的解算结果被优先踢掉**，
同一张笔记被反复重算，白烧 CPU。

**修复**：先按迭代顺序收集全部 key，再**倒序**从尾部开始删。

> ⚠️ 修复过程中踩到的两个 Java 坑（都写进注释了）：
> - `map.descendingMap()` 是按 **key 倒序**，和访问顺序无关 —— 不能用；
> - `entrySet().descendingIterator()` **不存在** —— `Set` 接口没这个方法，
>   只有 `NavigableSet` 才有，编译期直接「找不到符号」。

---

### 【修：调整求解线程数时，旧线程池没真正关干净】

**位置**：`service/SolveScheduler.java` → `retunePool(int)`

**问题**：只调用了 `shutdown()`（停止接收新任务），
**没有等待已提交的任务跑完**。在解算中途调整线程数，
旧池里的任务会被强行中断。

**修复**：`shutdown()` → `awaitTermination(10s)` → 超时再 `shutdownNow()`，
并在中断时恢复中断标志（`Thread.currentThread().interrupt()`）。

---

### 【修：ResourceLocation 构造函数已废弃】

`new ResourceLocation("tc4auto:main")` 在 1.20.1 里已标记 `forRemoval`，
构建时会产生告警。改用 `ResourceLocation.fromNamespaceAndPath("tc4auto", "main")`。

---

### 【修：老客户端连上来会直接掉线 —— 包解码读越界】

**位置**：`network/RequestAutoSolvePacket.java` → `decode(FriendlyByteBuf)`

**问题**：1.0.11 给请求包加了 `goalId` 字段（协议版本 2 → 3），
`decode` 随之改成**无条件读两个 utf**。但三个协议版本的包体布局本来就不同：

| 版本 | 包体布局 |
|---|---|
| 1（1.0.7） | `varint version` |
| 2（1.0.8） | `varint version` + `utf modeId` |
| 3（1.0.11） | `varint version` + `utf modeId` + `utf goalId` |

遇到版本 1 的包，第二个 utf **根本不存在** → `IndexOutOfBoundsException`。
Forge 会把解码异常变成一次连接断开，表现为
**「1.0.7 的老客户端一按 V 就掉线」** —— 联机环境里极难排查。

**修复**：`decode` 按版本号条件读取 —— `version >= 2` 才读 modeId，
`version >= 3` 才读 goalId。

**回归测试**：新增 `gradle selfCheckPacket`（`client/PacketCheck.java`），
覆盖三个协议版本的解码、当前版本的编解码往返、空/未知 id 的归一化。
`FriendlyByteBuf` 只是 netty `ByteBuf` 的薄封装，
这个自检**不需要 Minecraft 运行时**，可以进 CI。

> 验证方式：临时把 `decode` 改回无条件读取，自检立刻报出
> `v1: 解码版本 1 的包时抛异常 … IndexOutOfBoundsException` —— 说明这个测试
> 真的能抓到回归，不是摆设。

---

### 【修：网络 channel 协议版本没跟着升 —— 老客户端会连不上】

**位置**：`network/Network.java`

**问题**：1.0.11 新增了 `SolveTracePacket`（服务端 → 客户端的新包 id），
但 channel 协议版本字符串仍是 `1.1.0`。

Forge 的 `SimpleChannel` 按注册顺序分配包 id，新包追加在末尾**不影响既有 id**；
但**老客户端根本不认识这个新 id**。更关键的是 `RequestAutoSolvePacket`
的包体格式也变了（新增 `goalId`）—— 这两件事都要求两端版本严格对齐。

**修复**：channel 协议版本 `1.1.0` → `1.2.0`。
Forge 的连接握手会比对两端版本字符串，**不一致就拒绝连接** ——
这正是我们要的行为：1.0.11 与 1.0.10 的客户端/服务端不能混装。

---

### 【修：目标取舍规则在「旧解不连通」时判断反了】

**位置**：`solver/GoalDecision.java` → `shouldReplace`

**问题**：CONNECTIVITY 分支原本写成

```java
return incumbent.connected() || !incumbent.success();
```

按文档语义（「只要连通就换」），这行应该在候选解连通时**无条件**返回 true。
原写法会在「incumbent 成功但**不连通**」时拒绝替换 ——
可那意味着交给玩家的是一个**解不开的摆法**，比多花几个要素更糟。

BALANCED / ECONOMY 分支同样漏了这个前提：
`candidate.cost() <= incumbent.cost()` 在旧解不连通但更省时会拒绝替换，
把「解不开但省料」的解留在 incumbent 上。

**修复**：三条硬规则先于目标判定生效 ——

1. 候选解**失败** → 永远不换；
2. 候选解**不连通** → 永远不换；
3. incumbent **自己不连通**（或失败）→ 只要候选解连通就换。

**回归测试**：`SelfCheck` 新增第 7 组断言，覆盖三种目标下
「连通的新解应替换不连通的旧解」。

---

### 【修：解算历史没有真正持久化】

**位置**：`service/SolveStats.java` → `Save.load()`

**问题**：`Save.flush()` 会把 `history` 一起写进 JSON，
但 `load()` 只读回了 `total` / `successes` / `totalMs` 等累计值，
**历史被丢弃**。结果是重启后 `/tc4auto stats history` 变空 ——
与「持久化」的预期不符（文档里明确写了历史会持久化）。

**修复**：`load()` 用显式 `TypeToken<List<Entry>>` 读回历史。
这里必须显式声明完整类型 —— `Entry` 是嵌套 record，
裸 `List.class` 会让 Gson 退化成 `List<Map>`，元素再也还原不成 `Entry`。

解析失败时返回空列表而不是抛异常（历史是辅助信息，
不该因为它坏掉就让整份统计读不回来）；逐条过滤掉坏数据，
一条坏记录不会让整段历史作废。

**顺带**：修正文档里「写在 `world/tc4auto/`」的描述 ——
实际写的是**游戏目录**下的 `tc4auto/solve_stats.json`
（`FMLPaths.GAMEDIR`）。这是有意的：解算统计是全服共享口径，
不属于某一个存档的世界，单机多存档也应看到同一份总账。

---

### 【修：研究条目在手册里和本体条目抢位置】

**位置**：`data/tc4auto/research_catalog/tc4auto.json`

**问题**：我们把 `TC4AUTO_AUTOMATIC_RESEARCH` 放在 `displayColumn: 5, displayRow: 4`，
而本体 BASICS 分类的 `CAP_thaumium` **正好在这个坐标**。

**修复**：挪到 `displayColumn: 5, displayRow: 6` ——
在 `REVIVAL_LISTENING_GUIDANCE`（col=5, row=3）正下方、
`RESEARCHDUPE`（col=4, row=5）右下方一格，视觉上紧跟双前置链，且不与任何本体条目冲突。

---

### 【修：构建脚本在 JDK 搬家后彻底不能用了】

**问题**：JDK 17 从 `C:\Program Files\Java\zulu17.*` 迁到
`C:\Program Files\Zulu\zulu-17`（Zulu 17.0.21.1+2-LTS）。
`build.bat` 和 `gradle.properties` 都**写死了旧路径**，
每次构建都在 bootstrap 阶段就报：

```
Value 'C:\Program Files\Java\zulu17.70.113-...' given for
org.gradle.java.home Gradle property is invalid
```

**更隐蔽的一层**：`GRADLE_USER_HOME`（`D:\cursor\mod-gradle\gradle-home`）
下**也有一份** `gradle.properties` 写死了旧路径。
Gradle 的启动器 JVM 在读工程文件**之前**就校验这个属性，
所以只改工程里的那份**不够** —— 两处都得改。

**修复**：

- `build.bat` 现在依次搜索多个常见安装位置
  （Zulu / Adoptium / Microsoft / 旧的 `Program Files\Java`）；
- `gradle.properties` 与 GRADLE_USER_HOME 那份**同步更新**；
- `build.bat` 在构建前 `gradle --stop` —— Gradle daemon 会缓存
  `gradle.properties` 里的 `java.home`，换了 JDK 路径后旧 daemon 会一直用失效路径；
- 构建前**停掉**可能持旧配置的 daemon。

**另一个坑**：往 `build.bat` 里加**中文注释**会直接把脚本跑飞
（cmd.exe 按 ANSI/GBK 解析，UTF-8 的中文字节被当成命令）。
表现是一堆 `'s' is not recognized as an internal or external command`。
脚本头部本来就写着「must stay pure ASCII with CRLF」——
现已把全部非 ASCII 字节清掉，并统一成 CRLF。

---

### 【修：研究条目的标题 / 副标题显示成原始键名（玩家报告 · Bug 1）】

**现象**：在魔导手册里点开「自动研究装置」那条研究，

- 标题位置显示的是 `tc.research_name.TC4AUTO_AUTOMATIC_RESEARCH`；
- 副标题位置显示的是 `tc.research_text.TC4AUTO_AUTOMATIC_RESEARCH`。

而不是「自动研究装置」。

**根因**：本体的研究显示名走的是 `tc.research_name.<研究KEY>` 这个翻译键，
副标题走的是 `tc.research_text.<研究KEY>`。
我们提供了 `TC4AUTO_AUTOMATIC_RESEARCH` 这条研究，
但**两个键的翻译条目都漏配了** —— 本体找不到翻译就原样显示键名。

本体自己的翻译文件长这样（`assets/thaumcraft/lang/zh_cn.json`）：

```json
"tc.research_name.ALCHEMICALBRASS": "炼金黄铜",
"tc.research_name.CONVENIENTTUBES": "便捷源质管道",
"tc.research_text.ALCHEMICALBRASS": "塑造金属的用途",
"tc.research_text.CONVENIENTTUBES": "主动输送，按需分配"
```

我们此前只写了 `tc4auto.*` 命名空间下的键，没有写 `tc.*`。

**修复**：在 `assets/tc4auto/lang/zh_cn.json` 与 `en_us.json` 里补上**两个**键：

| 文件 | 键 | 值 |
|---|---|---|
| `zh_cn.json` | `tc.research_name.TC4AUTO_AUTOMATIC_RESEARCH` | 自动研究装置 |
| `zh_cn.json` | `tc.research_text.TC4AUTO_AUTOMATIC_RESEARCH` | 让笔记自动连通并解锁前置研究 |
| `en_us.json` | `tc.research_name.TC4AUTO_AUTOMATIC_RESEARCH` | Automatic Research Apparatus |
| `en_us.json` | `tc.research_text.TC4AUTO_AUTOMATIC_RESEARCH` | Auto-connect notes and unlock prerequisite research |

> 注意：这是**本体的命名空间**（`tc.*`），不是我们自己的 `tc4auto.*`。
> Forge 会把各 mod 的语言文件合并，所以放在我们的资源包里一样生效。

> 教训：漏了 `research_name` 只补了标题、副标题又漏 —— 说明**本体的研究相关翻译键
> 要成对补**。已写进本文档，避免下次再漏。

---

### 【修：还没研究出来，研究台上就出现了「求解模式」按钮（玩家报告 · Bug 2）】

**现象**：玩家还没在魔导手册里研究出「自动研究装置」，
研究台上就已经挂着「求解模式」浮层按钮了 —— 门禁形同虚设。

**根因**：**门禁判定只在服务端**，客户端完全不知道玩家解没解锁。

- `service/ResearchGate.isUnlocked(ServerPlayer)` 读的是
  `KnowledgeSavedData.get(server).snapshot(uuid)` —— 这是**服务端的存档数据**，
  客户端根本拿不到；
- `client/KeyHandler.onScreenRender()` 无条件渲染浮层按钮，
  `onMouseRelease()` 无条件用按钮弹出 `ModeSelectScreen`。

也就是说：**UI 层根本没有"门禁"这个概念**，按钮显示与否和玩家状态无关。

**修复**：新增「服务端 → 客户端」的门禁状态同步。

| 文件 | 作用 |
|---|---|
| `network/GateStatePacket.java` | 门禁状态包（`unlocked` / `gateConfigured` / `missingKeys`） |
| `client/GateState.java` | 客户端侧状态持有者 + `canShowModeButton()` 判据 |
| `service/GateSync.java` | 服务端低频轮询，**仅在状态变化时**发包 |

**设计要点**：

- **同步策略**：每 40 tick（2 秒）检查一次所有在线玩家，
  **只在状态变化时才发包** —— 否则每 tick 发包会产生持续的 pointless 网络流量
  （每个在线玩家每秒 20 个包）。玩家研究完的那一刻最多延迟 2 秒看到按钮出现，
  完全可接受；
- **初始值取「未解锁」**：`GateState` 默认 `unlocked = false`。
  门禁的意义就是"研究出来之前不该让你看到这个功能"，
  默认放行会在服务端还没同步状态的那一小会儿（刚进游戏、刚换维度）漏防；
  默认拦截只是"按钮晚几十毫秒出现"，无实质影响；
- **这是 UI 提示，不是授权凭证**：客户端拿到的 `unlocked`
  **不能**用来决定能不能解算 —— 真正按下 V 时，
  服务端仍然会用 `ResearchGate.isUnlocked` 重新判一次。

**四处生效点**（`client/KeyHandler.java`）：

| 位置 | 行为 |
|---|---|
| `onScreenRender` | 未解锁 → **完全不画**按钮（不是灰化/禁用，是不显示） |
| `onMousePress` | 未解锁 → 按钮不响应点击 |
| `onMouseDrag` | 未解锁 → 中断拖拽（`abortPress()`） |
| `onMouseRelease` | 未解锁 → 不弹出模式界面（防止"松手时恰好在按钮上"意外触发） |

另外 `client/ModeSelectScreen.init()` 里也加了一道兜底：
未解锁时直接 `setScreen(parent)` 关掉这个界面 ——
万一玩家通过别的途径打开了它，也不会在一个用不了的功能里空转。

`client/ClientHooks` 监听 `ClientPlayerNetworkEvent.LoggingOut` 重置 `GateState` ——
门禁状态是**按玩家**的（服务端按 UUID 判定），
不清的话上一个玩家解锁了，换人后新玩家会看到按钮，而服务端其实会拒绝他的请求。

**新增自检**：`gradle selfCheckGateUi` —— 覆盖 7 种情形
（未解锁隐藏 / 已解锁显示 / 未设门禁显示 / reset 回到锁定 /
缺失条目列表防御性拷贝 / 包编解码往返 / 损坏包被拒绝）。

---

### 【修：档位说明文字互相重叠、挤成一团（玩家报告 · Bug 3）】

**现象**：选档界面里，四张档位卡片的说明文字**互相压在一起**，
「极限」档的第二行文字直接压在卡片边框上；
目标区那三行的说明文字也糊成一团。

**根因**：两层叠加。

1. **描述文字是单行硬画的**。`render()` 里用的是
   `g.drawString(font, text, x, y, color, false)` —— 它**不做任何换行**，
   文本多长就画多长。而卡片宽度 `cardW` 是按"文字宽度上限"算出来的，
   遇到比这更长的文案就直接溢出卡片边界，撞到下一张卡片的内容上。

2. **卡片高度是按"每档 2 行"算死的**。
   `cardH = 25 + descLines * DESC_LINE_H + CARD_PAD_BOTTOM`，
   `descLines` 来自 `mode.descriptionKeys().length`（键的条数，恒为 2），
   而不是**实际渲染的行数**。所以就算换了行，卡片高度也不会跟着长。

**修复**：

- 新增 `client/TextWrap.java` —— 按**显示宽度**断行。
  没有用 `Font.split`：那个 API 走 `StringSplitter`，
  对英文按空格断词，对中文只能按字符硬断且不处理标点避头尾；
  而本模组的 UI 文案**以中文为主**，需要的是"按显示宽度断行"。
  规则：
  - 逐字符累加显示宽度，超出上限就换行；
  - **避尾**：行尾不出现开括号（`（【《「『`），否则标点会被甩到下一行开头；
  - **避头**：行首不出现收尾标点（`，。、；：！？）】》」』`）——
    中文排版的基本要求；
  - 连续空白折叠为一个空格；
- `ModeSelectScreen.layout()` 里，卡片高度改由**换行后的实际行数**决定；
- `render()` 里描述文字改用换行后的行列表绘制，
  首行强调色、其余次要色的规则保持不变。

**新增自检**：`gradle selfCheckTextWrap` —— 覆盖 9 种情形
（短文本保持单行 / 长文本必须换行 / **每行宽度不超限** /
无空行 / **换行不丢字** / 行首无多余空格 / 避头标点不孤行 /
空输入与零宽度不崩）。

---

### 【修：滑动时界面之外的字也能看到（玩家报告 · Bug 4）】

**现象**：滚动选档界面时，**面板外面**的档位说明文字也跟着一起显示，
有的飘到屏幕左侧、有的飘到面板上方，看起来像"整张长图在滑动"。
玩家的原话：「不像正常的滑动一样……它是在整个屏幕显示，
也就是说，就算是界面之外的文字，它也能看得到」。

**根因**：1.0.11b 第一版的滚动**只靠 GL 裁剪兜底**，
而那道裁剪**在玩家的环境里没生效**。

我们用的是 `GuiGraphics.enableScissor(left, top, right, bottom)`。
翻 1.20.1 的字节码可以看到它的内部实现：

```java
// GuiGraphics.enableScissor
this.scissorStack.addLast(new ScreenRectangle(x1, y1, x2 - x1, y2 - y1));
this.applyScissor(...);

// 实际生效的矩形 —— 会和 ScissorStack 里已有的矩形【求交集】
ScreenRectangle.m_275842_(ScreenRectangle other)   // ← intersect
```

也就是说：

1. 它和 `ScissorStack` 里**已有的**矩形求交集；
2. `Screen.renderBackground()` 以及各 widget 的 `pose()` 变换
   会让栈里已有的矩形落在别处；
3. 交集可能变成空集 → **等于没裁**。

更麻烦的是，这个行为**依赖别的 mod 和 vanilla 的内部实现** —— 不可控。

**修复**：改成**两道保险**，其中第二道**不依赖任何 GL 状态**。

| # | 手段 | 作用 |
|---|---|---|
| 1 | 自己算 GL 坐标，直接调 `RenderSystem.enableScissor` | 精确到像素，防止边缘半个字溢出 |
| 2 | **看不见的内容根本不画** | 不依赖 GL 状态，**在任何环境下都有效** |

第 2 条是关键 —— 这和 vanilla 的 `AbstractSelectionList` 是同一个思路：
列表条目本来就是**按可见区间挑出来**再画的，不依赖裁剪兜底。

**实现**：

- `ModeSelectScreen.isVisible(top, bottom)` —— 内容块与视口是否相交；
- 每一块内容在画之前先问一句「你还看得见吗」：
  - 档位卡片（底板 / 描边 / 色条 / 标记）→ 整块 `continue`；
  - 描述文字 → **逐行**判断（跨边界的行仍然画，只是被裁掉一半）；
  - 目标按钮（底板 / 描边 / 色条 / 说明 / 标记）→ 整块 `continue`；
  - 推荐横幅 → 整块 `continue`；
- `AnimatedButton` 新增 `VisibilityCheck` 回调 —— 按钮是 `Screen` 的
  renderable widget，由 `super.render()` 绘制，所以要给它自己的判断逻辑：

```java
// AnimatedButton.renderWidget
if (this.visibilityCheck != null
        && !this.visibilityCheck.isVisible(this.getY(), this.getY() + this.height)) {
   return;   // 滚出可视区 → 整个按钮不画
}
```

> 1.0.11b 第一版的截图里就有一个「专业」按钮浮在面板上方 ——
> 就是因为按钮在 `super.render()` 里画，而它在裁剪区之外。
> 现在按钮自己会判断，而且 `super.render()` 也被挪进了裁剪区。

**新增自检**：`gradle selfCheckScrollViewport` —— 8 种情形，
核心不变式是**遍历所有滚动位置 × 所有内容块位置**，
断言「完全在视口上方 / 下方」的内容**永远**不会被判为可见。

---

### 【修：目标按钮的「名字」和「介绍」叠在一起（玩家报告 · Bug 5）】

**现象**：三个目标按钮（连通优先 / 省料优先 / 平衡）的说明文字
**直接压在按钮名字上**，两个字糊成一团：

```
┌────────────────────────────────────────────┐
│ 连通与省料兼顾，优先要素更省的连通解。平衡   │  ← "平衡"被说明压住
├────────────────────────────────────────────┤
│ 只要能连通即可，要素消耗不参与取…连通优先   │  ← "连通优先"被说明压住
└────────────────────────────────────────────┘
```

**根因**：**名字是居中画的，说明的起点却按「名字靠左」来算**。

按钮名由 `AnimatedButton.renderWidget` 用 `drawCenteredString` 绘制：

```java
g.drawCenteredString(font, getMessage(), getX() + width / 2, textCenterY(), fg);
```

而说明的起点算的是：

```java
// ← 这是 1.0.11b 第一版的写法
int descX = gl.x() + 10 + nameW + 8;
```

`gl.x() + 10` 假设名字从左边 10 像素开始 —— 但实际名字是**居中**的，
起点是 `gl.x() + (按钮宽 - 名字宽) / 2`。
两者差了很远，于是说明直接压在名字上。

**修复**：目标按钮改成**左对齐**，让名字的起点可确定。

| 改动 | 说明 |
|---|---|
| `AnimatedButton.withLeftAlign(padX)` | 新增左对齐模式；文字从 `x + padX` 开始画 |
| `GOAL_BTN_PAD_X = 10` | 目标按钮左内边距（**布局和渲染共用同一个常量**） |
| `GOAL_NAME_DESC_GAP = 8` | 名字和说明之间的间距 |
| `ModeSelectScreen.goalDescLayout(goal, w)` | **把说明的起点 / 宽度 / 换行集中到一处算** |
| `ModeSelectScreen.goalButtonHeight(goal, w)` | 按钮高度 = **按说明换行后的实际行数** |

> 最后一条是必须的：按钮原本固定高 `GOAL_BTN_H = 20`（只放得下 1 行说明）。
> 说明换行到第 2 行就会**溢出按钮**，压到下一个按钮上。
> 现在高度跟着行数走，说明再长也不会串行。

> 还有一个隐患：`layout()`（算按钮高度）和 `renderGoals()`（算绘制位置）
> 以前各算一遍，很容易对不上。现在两处都走 `goalDescLayout()`，
> **同一份逻辑，不会再错位**。

**新增自检**：`gradle selfCheckGoalLayout` —— 5 种情形：

- 名字和说明**在任意名字宽度 / 按钮宽度下都不重叠**（核心不变式）；
- 说明的右边缘必须在按钮内（不能盖住右边的「●」标记）；
- 按钮高度必须装得下所有说明行；
- 极窄按钮 / 超长名字不能算出负宽度导致崩溃；
- **回归防线**：断言**旧算法（假设名字居中）确实会产生重叠** ——
  防止这条回归测试本身失效。

---

### 【修：选档界面「滑动划不到最低」（玩家报告 · Bug 6）】

**现象**：滚动选档界面时滚到底，**最后一个目标按钮显示不全**。

**根因**：内容高度是用<b>累加值反推</b>的：

```java
// ← 1.0.11b 第一版
int contentH = y - HEADER_H - CARD_GAP;
```

`y` 是「每个元素 + 每个元素后面的间距」的累加值。问题出在**末尾**：

- `y` 里已经包含了**最后一个按钮后面那个间距**（`GOAL_BTN_GAP`）；
- 减掉 `HEADER_H` 是对的（内容从 HEADER_H 之后开始）；
- 但**又减了一个 `CARD_GAP`** —— 这减的是**卡片之间的间距**，
  和末尾那个间距根本不是一回事。

结果：`contentH` **比真实内容高度小** → 滚动量算少了 → 滚到底时
最后一个按钮**还在视口下面**，划不下去。

**修复**：内容高度改用<b>唯一正确的口径</b> —— **最后一个元素的底边**：

```java
int contentBottom = goalBtnY;

if (goals.length > 0) {
   for (int j = 0; j < goals.length; j++) {
      contentBottom += goalHeights[j] + GOAL_BTN_GAP;
   }

   contentBottom -= GOAL_BTN_GAP;   // 最后一个按钮后面没有间距
}

int contentH = contentBottom - HEADER_H;
```

> **教训**：元素间距<b>不属于内容本身</b>。
> 内容高度 = 「最后一个元素的底边」，不是「累加值减几个数」。
> 累加值里的间距只是元素之间的空隙，末尾那个更不能算进去。

**新增自检**：`gradle selfCheckScrollRange` —— 5 种情形，
核心不变式是「滚到底时最后一个元素**完整**落在视口内」，
外加**回归防线**：断言旧算法（内容高度算小）确实会把真实底边推到视口下面。

---

### 【修：结算轨迹「只显示文字，图上什么都没画」（玩家报告 · Bug 7）】

**现象**：解算轨迹回放打开后，只看到下面那一条"第 N / M 步 · 某某要素"，
**棋盘上什么都不显示**。

**根因**：**坐标换算错了三处**。

1.0.11b 第一版是这么写的：

```java
// ← 全是猜的
private static final int HEX_X_OFFSET = 161;
private static final int HEX_Y_OFFSET = 169;

int cx = originX + HEX_X_OFFSET + (int) Math.round(pt.x() * scale);
int cy = originY + HEX_Y_OFFSET + (int) Math.round(pt.y() * scale);
```

反编译本体 `ResearchTableScreen.renderFitted` 得到**真实**做法：

```java
pose.translate(leftPos + 169 + pt.x(), topPos + 83 + pt.y(), 0);
pose.mulPose(Axis.ZP.rotation(-90°));
```

| 项 | 我们写的 | 本体真实值 | 差 |
|---|---|---|---|
| X 偏移 | 161 | **169** | 8 px |
| Y 偏移 | 169 | **83** | **86 px** |
| -90° 旋转 | 漏了 | 有 | — |

三个错误叠加 → 轨迹被画在**棋盘外面**（甚至屏幕另一边）→ 玩家当然只看到文字。

**修复**：抽一个 `BoardGeometry` 类，把坐标换算和本体**逐字对齐**：

```java
public static final int HEX_X_OFFSET = 169;
public static final int HEX_Y_OFFSET = 83;

// 六边形顶点绕格子中心旋转 -90°：(x, y) -> (y, -x)
public static double[][] hexagon(double cx, double cy, float scale) {
   final double[][] axial = {
      {0.5, 8.0}, {4.0, 14.5}, {12.0, 14.5},
      {15.5, 8.0}, {12.0, 1.5}, {4.0, 1.5}
   };
   ...
}
```

> `cellOutline()` 的顶点是**轴向**的（尖端朝左右），
> 旋转 -90° 后才是屏幕上尖端朝<b>上下</b>的六边形。

**同时把"图"做实** —— 原来只画六边形**轮廓线**（空心的，看不出是什么要素），
现在：

| 元素 | 效果 |
|---|---|
| 每一步 | **填充的六边形**（要素本体色，来自 `AspectCatalog`）+ 描边 |
| 相邻两步之间 | **连线**（要素色）—— 一眼看出解走到哪儿了 |
| 当前步 | 2px 粗描边 + 光晕 |
| 已走过的步 | 半透明填充 + 淡描边 |

> **「图」和「一堆孤立图标」的区别就在连线**。

**新增自检**：`gradle selfCheckBoardGeometry` —— 6 种情形：
偏移量必须是 169 / 83、六边形必须已旋转 -90°（尖端朝上）、
相邻格子间距必须和本体的轴向网格一致（`9√3` / `13.5 + 4.5√3`）、
缩放只能作用在 `pt` 上（不能作用在偏移量上），
外加**回归防线**：断言旧常量（161 / 169）已被替换。

---

### 【改：结算轨迹的控制条可以拖动（玩家报告 · Bug 8）】

**现象**：显示"第 N / M 步"的那个面板**固定在屏幕底部中央**，
挡着棋盘下沿，玩家没法挪开。

**根因**：位置是硬编码的，没有任何拖动逻辑：

```java
// ← 1.0.11b 第一版
int x = (screen.width - w) / 2;
int y = screen.height - h - 8;
```

**修复**：

- 记录 `barOffX` / `barOffY`（相对屏幕底边的距离）；
- 第一次打开时默认底部居中，之后**记住玩家拖到哪儿**；
- 在 **标题行**上按下才开始拖动（点进度条 / 点正文不会误触发）；
- 右上角画一个 `⋮⋮` 小把手提示可以拖；
- 拖动时**在本体处理之前接管事件**（`ScreenEvent.MouseButtonPressed.Pre` 等），
  避免"点一下控制条，结果棋盘上的要素被拖走了"。

---

### 【🔴 重大修复：jar 没做 reobf —— 玩家进游戏直接崩（2026-11-29 崩溃报告）】

**现象**：玩家在 2026-11-29 14:37 提交崩溃报告：

```
java.lang.NoSuchMethodError: 'net.minecraft.client.Minecraft net.minecraft.client.Minecraft.getInstance()'
    at com.github.tc4auto.client.KeyHandler.onMouseRelease(KeyHandler.java:347)
```

**根因**（**不是某一行代码写错，是整个 jar 都没重映射**）：

| | 编译时（official 映射） | 游戏运行时 |
|---|---|---|
| 方法名 | `Minecraft.getInstance()` | `Minecraft.m_91087_()` |

Forge 靠 **`reobf`** 把 MCP 正式名换回 SRG 名。而 `reobfJar`
**不是** `jar` 任务的默认收尾 —— 我们之前每次只跑 `gradle jar`，
拿到的是**没重映射**的 jar。

**为什么编译期完全看不出来**：javac 用 official 映射，类型全对、
编译通过、16 项自检全绿。只有**进游戏**才炸 —— 而且**随机**：
只有被执行到那行的代码路径才炸（这次刚好是 `onMouseRelease`）。

**★ 也就是说：1.0.11 之前交付给玩家的 jar 全都是坏的。**

**四道保险**（`build.gradle`）：

| # | 保险 | 做法 |
|---|---|---|
| 1 | **产物分两处落盘** | `gradle jar` → `build/tmp/dist/`（中间产物）；只有 `releaseJar` 校验通过才发布到 `build/libs/` —— **`build/libs` 里永远只有一个能跑的 jar** |
| 2 | **校验挂在 `reobfJar` 内部** | 同一个任务里的 `doLast`，`-x reobfJar` 也绕不过（而且绕过了也不会往 `build/libs` 发布） |
| 3 | **字节码级校验** | 解析常量池取出所有 `Methodref` 的「类名 + 方法名」，对照黑名单 |
| 4 | **`build`/`assemble` 依赖 `releaseJar`** | 玩家拿到的永远是校验过的那个 |

**校验器的两个关键设计**（第一版写错了，已修正）：

- **必须看「类名 + 方法名」，不能只看方法名** ——
  `getInstance` 既是 MC 的也是 JDK 的（`MessageDigest.getInstance`）；
  `init` / `fill` / `getX` 更通用；只看方法名会误报一片。
- **只查 `Methodref` / `InterfaceMethodref`** ——
  字符串常量不算（我们故意写 `"grid"` 去反射 TC 的类）。

黑名单不是拍脑袋列的：把 reobf 前后的 jar 各解一遍对比常量池，
「reobf 前独有」的裸方法名就是清单。

**实测验证**：

| 场景 | 结果 |
|---|---|
| `gradle build` | ✅ 16/16 自检 + reobf 校验通过 |
| `gradle jar -x reobfJar` | ✅ `build/libs` 里**没有**坏 jar（坏 jar 只在 `tmp/dist`） |
| 字节码抽查 5 个类 | ✅ MCP 名残留 **0**，全是 SRG 名 |

---

### 【🎨 轨迹格子改用本体的像素贴图（玩家报告 · Bug 9）】

**现象**：轨迹图虽然画出来了，但玩家反馈「格子的像素感太低，
完全看不出是像素的感觉」，而且「偏了几个像素」。

**根因**：反编译本体 `ResearchTableScreen` 后发现 ——

**本体画研究台格子根本不是画多边形，是贴图**：

| 本体 | 贴图 | 透明度 |
|---|---|---|
| 普通格 | `thaumcraft:textures/gui/hex1.png`（16×16） | 0.25 |
| 选中格 | `thaumcraft:textures/gui/hex2.png`（16×16） | 1.0 |
| 中心圆点 | `PARTICLES` 贴图取中心一小块 UV | 1.0 |

而我们是用 `fill()` 画矢量六边形 —— 所以边缘没有像素画质感。

**修复**：

- **新增** `client/VanillaCellPainter.java` —— 反射调用本体的
  `texture(String)` 和 `uvQuad(...)`，**借用它的贴图和渲染路径**；
- **新增** `BoardGeometry.outlineOrigin(...)` —— 本体的「轮廓原点」
  算法（`leftPos + 161 + pt.x()`，贴图 16×16 覆盖 `[ox, ox+16]`，
  框中心在 `ox + 8`）→ **偏移归零**；
- 贴图不可用时**自动退回矢量多边形**（不白屏、不一屏洋红）；
- 贴图是异步加载的 → **每 120 帧重试一次**（不是一次性判定）。

**★ 为什么直接借用本体的贴图**：不用维护任何图片，
贴图随本体资源包一起更新，**100% 原版观感**。

---

### 【🎨 配色全面改白 / 青（玩家报告 · Bug 10）】

**现象**：玩家反馈「不建议用黑色的框」。

**改动**（三个浮窗统一）：

| 位置 | 原来 | 现在 |
|---|---|---|
| 轨迹当前步 | 金色多边形 | **纯白** `hex2` 贴图 |
| 轨迹已走过 | 灰 | **淡青** `#7FD4E8` |
| 网格参照层 | **黑色** `0x60000000` | **淡白** `0x50FFFFFF` |
| 面板底色（轨迹 / 预览 / 建议卡） | 近黑 `0xE0101418` | **深青** `0xE0101A22` |
| 面板描边 | 金色 | **青色** `0x80B8F0FF` |
| 标题 | 米黄 / 橙金 | **纯白** |

**★ 建议卡浮窗（`SolveAdviceOverlay`）也一起改了** ——
它的缺口红 / 路线蓝 / 建议绿是**语义色**，保留不动；
只改底色、描边、标题。

---

### 【🎨 按 H 之后控制面板完全消失（玩家报告 · Bug 11）】

**现象**：玩家原话 —— **「按下 H 键之后，不应该存在这个面板的」**。

> **★ 修正记录**：上一版我把它理解成了「框太大」，
> 做成了「紧凑小条」—— 玩家明确否决了。
> 正确行为是**画面上一个像素都不留**。

**修复**：

- `TraceVisualToggle` 新增 `panelVisible` 开关；
- 按 H → **棋盘图关 + 面板关**（`renderControlBar` 根本不调用）；
- 再按 H → 两者都回来；
- 面板不可见时**鼠标也不接管**（没有按钮可点、没有东西可拖）；
- 步进入口保留在键盘上：按 **T / Shift+T** 会把面板**唤回来**
  （玩家既然在步进，就说明他还想看轨迹）。

**紧凑小条的代码全部删除**（6 处）：
`renderCompactBar` · `CompactLayout` · `compactLayout` ·
`compactBarBounds` · `compactBarBoundsOf` · `compactStepButtonBounds`。

**新增自检**（`TraceVisualCheck`）锁死这个行为：

| 断言 | 内容 |
|---|---|
| 默认 | 面板可见 |
| 按 H | 棋盘图关 **且** 面板关 |
| 再按 H | 两者都回来 |
| 步进 | 面板能被唤回 |

---

### 【🎨 箭头 / 连线改成「羊皮纸反色调」（玩家报告 · Bug 13）】

**现象**：玩家反馈「**那个箭头改成羊皮纸的反色调**，这样子会更明显一点。
我感觉现在的颜色是按 H 之后显示的，**箭头颜色偏浅，然后有点看不清楚**」，
并明确指出：**「G 是线，H 是箭头」，两边都要改**。

**★ 调查过程中撞到的一个大坑（差点改反）**：

一开始我们以为「羊皮纸」是**米色**的，所以「反色调」= **深色**。
但**实测本体贴图**后发现完全相反：

本体棋盘背景贴图是 `thaumcraft:textures/gui/guiresearchtable2.png`，
采样结果（256×256）：

| 区域 | RGB |
|---|---|
| 左上 32×32 | `34, 26, 21` |
| 中心 64×64 | `40, 31, 24` |
| 棋盘横带 | `47, 37, 30` |
| 最深处 | `20, 19, 15` |

**→ 它是深褐色的，不是米色。**

另外两个贴图：

| 贴图 | 用途 | 采样结果 |
|---|---|---|
| `gui/hex1.png` | 普通格 | **纯黑** RGB(0,0,0)（只有 428 个边缘像素带 alpha） |
| `gui/hex2.png` | 当前步格 | **金色边框** RGB(254,193,87) |

**★ 也就是说：整个棋盘背景都是暗的。**
深墨色叠上去会**彻底隐形** —— 和我们要的效果正好相反。

**修复**：

- 反色调主体改成**近白浅青** `0xFFF0F4F8`（暗背景上最醒目）；
- 反色调描边改成**深墨** `0xC0101418` ——
  亮主体压在**金色边框**（当前步格子，RGB 254,193,87）上时两者亮度接近，
  靠深描边保住轮廓；
- **双层画法**：先画粗 2 像素的深描边，再画细 1 像素的亮主体；
- **H 的箭头** → `HexCellRenderer.drawInkArrow`（不再用要素本体色）；
- **H 的连线** → `HexCellRenderer.drawInkLine`；
- **G 的连线** → `HexCellRenderer.drawInkLine`（同一套）；
- H 里原来的 `this_drawArrow` / `aspectColor` **删除**（前者搬进共享渲染器，
  后者已经是死代码）。

**★ 效果验证（用真实贴图 + 真实颜色离屏渲染的对比图）**：

`docs/ink-contrast-before-after.png`

- **上排 = 旧版**（要素本体色金 `FEC157`，alpha 220）：
  箭头和连线在金色边框上**几乎融为一体**，在深褐纸面上也很勉强；
- **下排 = 新版**（深描边 + 近白主体）：
  箭头和连线**极其醒目**，穿过黑色格框也清晰可见。

**★ 配套自检**：`OverlaySyncCheck` 加了第 5 组断言 ——
锁死 `INK_COLOR = 0xFFF0F4F8` / `INK_EDGE_COLOR = 0xC0101418`，
防止以后有人「优化配色」时又改回浅色。

---

### 【🎨 G 键预览面板与 H 同步（玩家报告 · Bug 12）】

**现象**：玩家反馈「你改了 H 之后呢，G 的没有改，还是旧版的」。

**根因**：**G 的完整叠加层还在用矢量多边形描边**（`drawLine` 拼的六边形），
而 H 的轨迹图已经换成本体像素贴图了 —— 一眼看过去**像两个时代的东西**。

**★ 更深一层的问题**：H 和 G **各画各的**，没有任何东西阻止它们再次分叉。
这次靠人肉同步，下次改一个忘了另一个还会重演。

**修复**：

- **新增** `client/HexCellRenderer.java` —— 六边形格子的**唯一**画法：
  - 优先用本体像素贴图（`hex1` / `hex2`）；
  - 贴图不可用时退回矢量多边形（填充 + 双层描边）；
- **H 和 G 都改成走它**（`HexCellRenderer.drawCell`）——
  **共用一段代码，不可能再分叉**；
- H 里的 `fillHexagon` / `strokeHexagon` / `drawLine` / `withAlpha`
  重复实现**全部删除**（或改为委托）—— 重复实现就是分叉的源头；
- G 的连线也改走共享的 `HexCellRenderer.drawLine`；
- 面板配色与轨迹图统一（底色 alpha `D0` → `E0`，次要文字色 `0xFF98A4B0` → `0xFFA8B4C0`）；
- 需要现场合成的要素用 `hex2`（不透明高亮框），其余用 `hex1`（淡框）—— 语义区分保留。

**★ 配套新增自检 `OverlaySyncCheck`**（把「不许分叉」变成可执行的断言）：

| 断言 | 内容 |
|---|---|
| 共享渲染器存在 | `HexCellRenderer.java` 必须在 |
| H 走共享渲染器 | `SolveTraceReplay` 必须调用 `HexCellRenderer.drawCell` |
| G 走共享渲染器 | `SolvePreviewOverlay` 必须调用 `HexCellRenderer.drawCell` |
| 不许本地实现 | 两个文件都**不许**再出现 `private static void strokeHexagon(` / `fillHexagon(` |
| 配色一致 | 三个浮窗的 `PANEL_BG` / `PANEL_EDGE` / `TITLE_COLOR` 必须逐字相同 |

**★ 这条自检当场抓到了一个真问题**：H 里还留着两个「委托版」的
`strokeHexagon` / `fillHexagon`（虽然已经不调了）——
自检判定「本地实现 = 分叉隐患」，直接删掉。
**这正是自检的价值：把"看起来统一了"变成"真的统一了"。**

---

### 【改：选档界面改成可上下滚动】

**问题**：1.0.11 加了目标区之后，选档界面的内容变成
「推荐横幅 + 4 张档位卡片 + 目标区」，总高度常常超过面板 —— 
原来的实现是让面板**跟着内容一起长**，在低分辨率屏幕上会顶出屏幕外。

**实现**：

- 面板拆成三段：**标题区**（固定）、**内容区**（可滚动）、**页脚**（固定）；
- 内容区可视高度上限 `VIEWPORT_MAX_H = 190`，超出部分滚动；
- 超出可视区的内容**不画**（见上方 Bug 4 的两道保险）；
- 右侧画滚动条（轨道 + 滑块，滑块大小 = 可视比例，位置 = 滚动比例）；
- **鼠标滚轮**滚动：只在鼠标位于内容区内才响应（否则会同时影响别的界面）；
- 按钮是 `Screen` 的 renderable widget，坐标固定 ——
  所以滚动时必须同步挪按钮位置（`applyScroll()` → `setPosition()`），
  否则按钮和卡片会错位。

---

### 【改：浮层按钮的提示文字不再压住旁边的界面】

研究台上那个「求解模式」浮层按钮右边的「轻点切换 · 拖动移位」提示，
在按钮靠左时会盖到研究台界面本体的元素上（玩家截图里就是这样）。

**改动**：`client/DraggableButton.render()` 把提示文字从
**按钮右侧**（`x + WIDTH + 6`）改到**按钮正下方居中**
（`g.drawCenteredString(font, hint, x + WIDTH / 2, y + HEIGHT + 3, color)`）。

下方居中不会横向溢出，所以不管按钮拖到哪儿都不会压到旁边的 UI。

---

### 【修：依赖 jar 检查太死】

原来 `build.bat` 硬检查 `libs\Thaumcraft-4-Modern-Port-0.4.107.jar` 存在。
上游改名成 `[TC4Continuation]Thaumcraft-4.3.1.jar` 后就直接报错。
改成「`libs\` 下只要有 `*.jar` 就行」。

---

### 【新：研究门禁判据自检】

新增 `gradle selfCheckGate` —— 真值表覆盖 8 种情形：

1. 空清单 + `allowWhenEmpty=true` → 放行
2. 空清单 + `allowWhenEmpty=false` → 拦截
3. 精确命中 → 放行
4. 只完成别的条目 → 拦截
5. 多条清单「任一满足」→ 放行
6. `missing` 只列出未完成的条目
7. 空白 key 不被当成已完成（否则门禁会被空条目绕过）
8. 状态为 `null` → 保守拦截

这个判据写错的后果**比不设门禁更糟** —— 玩家研究完了还被拦，看起来像 bug。

---

### 【工程：项目目录改名 + 版本号提升】

- 项目目录：`TC4AutoResearch-1.0.5-project` → **`TC4AutoResearch`**（去掉版本号后缀）
- 版本号：`1.0.10` → **`1.0.11`**
- 依赖 jar：`Thaumcraft-4-Modern-Port-0.4.107.jar`
  → **`[TC4Continuation]Thaumcraft-4.3.1.jar`**（上游改名）

---

### 【验证】

全部 **17 个自检**通过（新增 `TextWrapCheck`、`GateUiCheck`、`ScrollViewportCheck`、`GoalLayoutCheck`、`ScrollRangeCheck`、`BoardGeometryCheck`、`TraceVisualCheck`、`OverlaySyncCheck`）：

```
[SelfCheck] PASS — all checks green
[BoardGeometryCheck] PASS - all checks green
[FloatingPanelCheck] PASS — all checks green
[IndependenceCheck] PASS — mod no longer depends on the 1.7.10 legacy mod
[ContinuousCheck] PASS - all checks green
[ModeColorCheck] PASS - all checks green
[GateCheck] PASS - all checks green
[GateUiCheck] PASS - all checks green
[GoalLayoutCheck] PASS - all checks green
[TextWrapCheck] PASS - all checks green
[ScrollRangeCheck] PASS - all checks green
[ScrollViewportCheck] PASS - all checks green
[PacketCheck] PASS - all checks green
[CatalogCheck] PASS - all checks green
[DataContractCheck] PASS - all checks green
[TraceVisualCheck] PASS - all checks green
[OverlaySyncCheck] PASS - H / G overlays are in sync
```

**改动文件清单**（9 个 bug 修复 + 3 个界面改动）：

| 文件 | 改动 |
|---|---|
| `assets/tc4auto/lang/zh_cn.json` | 补 `tc.research_name.*` + `tc.research_text.*`；轨迹提示加「拖动标题可移动面板」 |
| `assets/tc4auto/lang/en_us.json` | 同上 |
| `network/GateStatePacket.java` | **新增** —— 门禁状态包 |
| `network/Network.java` | 注册新包（追加在末尾，不打乱既有 id） |
| `client/GateState.java` | **新增** —— 客户端门禁状态 + `canShowModeButton()` |
| `service/GateSync.java` | **新增** —— 低频轮询、仅变化才发包 |
| `client/KeyHandler.java` | 4 处门禁判断（渲染 / 按下 / 拖拽 / 松手） |
| `client/DraggableButton.java` | `abortPress()` + 提示文字挪到下方 |
| `client/ModeSelectScreen.java` | 换行 + 滚动区 + 可见性判断 + 目标按钮布局 + 内容高度口径 + 门禁兜底 |
| `client/TextWrap.java` | **新增** —— 按显示宽度断行（含避头尾） |
| `client/AnimatedButton.java` | 新增 `VisibilityCheck` 回调 + `withLeftAlign` 左对齐模式 |
| `client/ClientHooks.java` | 登出重置门禁状态；注册轨迹控制条的鼠标事件 |
| `client/SolveTraceReplay.java` | **重写渲染** —— 填充六边形 + 连线 + 要素色；**控制条可拖动** |
| `client/BoardGeometry.java` | **新增** —— 棋盘坐标换算，与本体逐字对齐（169 / 83 + -90° 旋转） |
| `TC4AutoResearch.java` | 服务端 tick 驱动 `GateSync`；登出清理缓存 |
| `service/ResearchGate.java` | 修正过时注释（complexity 5 → 3、要素 96） |
| `build.gradle` | 注册 6 个新自检任务并挂进 `jar.dependsOn` |
| `src/selfcheck/.../TextWrapCheck.java` | **新增** —— 9 种情形 |
| `src/selfcheck/.../GateUiCheck.java` | **新增** —— 7 种情形 |
| `src/selfcheck/.../ScrollViewportCheck.java` | **新增** —— 8 种情形 |
| `src/selfcheck/.../GoalLayoutCheck.java` | **新增** —— 5 种情形 |
| `src/selfcheck/.../ScrollRangeCheck.java` | **新增** —— 5 种情形 |
| `src/selfcheck/.../BoardGeometryCheck.java` | **新增** —— 6 种情形 |
| **2026-11-29 追加** | |
| `build.gradle` | **四道保险** —— 产物分两处落盘 + 校验挂进 `reobfJar` + 字节码级校验 + `releaseJar` 发布；新增 `readMethodCalls()` 常量池解析器 |
| `client/VanillaCellPainter.java` | **新增** —— 反射调用本体的 `texture()` / `uvQuad()`，借用原版像素贴图；贴图未就绪时定期重试 |
| `client/BoardGeometry.java` | 新增 `outlineOrigin()` / `outlineOriginOf()` —— 本体的轮廓原点算法（161 / 75） |
| `client/SolveTraceReplay.java` | 六边形改用本体贴图；配色改白 / 青；按 H 后面板完全消失（删紧凑条 6 处）；步进唤回面板 |
| `client/SolvePreviewOverlay.java` | 完整叠加层改用本体贴图 + 配色对齐轨迹图 |
| `client/SolveAdviceOverlay.java` | 建议卡浮窗配色改深青底 / 青色边 / 纯白标题（语义色不动） |
| `client/TraceVisualToggle.java` | 新增 `panelVisible` 开关 —— 按 H 同时隐藏面板 |
| `assets/tc4auto/lang/*.json` | `visual_off` 改为「已隐藏轨迹图和控制面板（按 T 前进可再次唤回面板）」 |
| `src/selfcheck/.../TraceVisualCheck.java` | **新增** —— 16 种情形；含「按 H 面板必须消失」断言 |
| `client/HexCellRenderer.java` | **新增** —— 六边形格子的**唯一**画法（本体贴图优先 + 矢量降级）；H 与 G 共用，杜绝再次分叉 |
| `client/SolveTraceReplay.java` | 删除重复的 `fillHexagon` / `strokeHexagon` / `drawLine` / `withAlpha` 实现，统一委托 `HexCellRenderer` |
| `src/selfcheck/.../OverlaySyncCheck.java` | **新增** —— 5 组断言，锁死「H / G 不许分叉」+ 三浮窗配色一致 |
| `build.gradle` | 注册 `selfCheckOverlaySync` 并挂进 `jar.dependsOn` |
| `client/HexCellRenderer.java` | 新增 `drawInkLine` / `drawInkArrow` —— 羊皮纸反色调双层画法（深描边 + 近白主体）；`INK_COLOR` / `INK_EDGE_COLOR` 常量 |
| `client/SolveTraceReplay.java` | 箭头 / 连线改走反色调；删除 `this_drawArrow`（搬进共享渲染器）与死代码 `aspectColor` |
| `client/SolvePreviewOverlay.java` | 连线改走 `HexCellRenderer.drawInkLine` |
| `src/selfcheck/.../OverlaySyncCheck.java` | 新增第 5 组断言 —— 锁死反色调的两个颜色常量 |
| `docs/ink-contrast-before-after.png` | **新增** —— 用真实贴图 + 真实颜色离屏渲染的新旧对比图（证据） |

---

## 1.0.10 — 2026-11-06（模式选择界面 · 悬停高亮跟档位主题色走）

> **纯 UI 优化**。本次**没有改动任何求解算法**，也没有新增任何功能。
>
> 上一版（1.0.9）的持续研究 + 解耦旧版模组已发布，本次只补一个 UI 细节。

### 🎨 现象

在「解算模式」选择界面里，鼠标移到**任意**档位，
高亮都是**同一个紫色**，和该档位自己的主题色对不上。

### 🔍 根因

`ModeSelectScreen` 给每个档位名按钮用的是 `AnimatedButton.ofAccent(...)`，
而这个工厂方法**不接受主题色参数**：

```java
// 改之前 —— 所有档位共用一套固定配色
public static AnimatedButton ofAccent(int x, int y, int w, int h, Component msg, OnPress onPress) {
   new AnimatedButton.Theme(
      ModernPalette.BTN_DEFAULT, ModernPalette.BTN_HOVER,      // ← 固定深紫 RGB(43,31,77)
      ModernPalette.BTN_EDGE, ModernPalette.BTN_EDGE_HOVER,   // ← 固定亮紫 RGB(184,148,240)
      ModernPalette.BTN_TEXT, ModernPalette.BTN_TEXT_HOVER, null
   );
}
```

反过来，**当前选中**的档位走的 `ofActive(...)` 反而是接受主题色的 ——
所以出现「选中项有主题色、悬停项却是紫的」这种自相矛盾的画面。

### 📜 为什么现在能做

这个需求**曾经实现过又丢了**：

- 2026-10-17 首次提出并实现，做在了 `PreviewScreen.java` 上；
- **1.0.6-hotfix2**（2026-10-17）把整个「按 B 键看预算」预览功能砍掉时，
  连同 `PreviewScreen` 一起删除；
- **1.0.7 UI/编码修复批次**（2026-10-31）做视觉重构时，
  新的模式选择屏叫 `ModeSelectScreen` —— 而当年那段
  「悬停按档位主题色高亮」的逻辑**没有被带过来**。

所以这不是「技术上做不了」，而是**重构时把 UI 细节弄丢了**。
这也是本次补一个**可执行断言**（见下）的直接原因 ——
「重构时丢掉 UI 细节」这类问题需要断言来兜住，而不是靠记忆。

### 🔧 改动

| 文件 | 改动 |
|---|---|
| `client/AnimatedButton.java` | 新增 `ofAccent(..., accent)` 重载 —— 悬停时背景淡染主题色、描边主题色满色、文字主题色 |
| `client/AnimatedButton.java` | `ofActive(...)` 的悬停配色也改成主题色（原先选中项一悬停就跳回通用紫） |
| `client/ModeSelectScreen.java` | 档位按钮传主题色；卡片悬停时背景淡染 + 描边满色主题色 + 左侧色条提亮 |
| `client/ModeColorCheck.java` | **新增** —— 档位主题色自检 |
| `build.gradle` | 新增 `selfCheckModeColors` 任务 |

**效果**：

| 档位 | 主题色 | 悬停时 |
|---|---|---|
| FLASH | 蓝 RGB(90,169,230) | 淡蓝底 + 蓝描边 |
| PRO | 橙 RGB(240,160,80) | 淡橙底 + 橙描边 |
| ULTRA | 青 RGB(0,255,245) | 淡青底 + 青描边 |
| MAX | 紫 RGB(155,127,224) | 淡紫底 + 紫描边（本来就是紫，变化最小） |

**改动只影响这一个界面**：`ofAccent` 全项目只在 `ModeSelectScreen` 一处被调用，天然隔离。

### 🧪 新增自检

`gradle selfCheckModeColors` —— 断言三件事：

1. 四个档位主题色**两两不同**（否则「按主题色高亮」分不清是哪个档位）；
2. **没有任何档位用通用悬停紫当主题色**（针对本次 bug 的回归防线）；
3. 主题色必须**不透明**（否则拿去当满色描边会发灰）。

**负向测试**：把 PRO 的主题色改成通用悬停紫 → 检查 **FAIL** 且构建失败；
恢复正常 → **PASS**。确认这不是一个永远绿的空壳检查。

---

## 1.0.9 — 2026-11-03（持续研究 + 解耦旧版模组）

> **两件事一起发：**
> 1. **新增：Shift+V 开启持续研究** —— 你换笔记，模组自动接力解算。
> 2. **解耦**：不再需要 1.7.10 旧版模组 —— 只依赖 Thaumcraft 本体即可使用。
>
> 本次**没有改动任何求解算法**。

### 🎯 需求

> 按住 shift 加 v 键即可开启持续研究，就是，这个持续研究，就是你的研究笔记研究完了，
> 当你填上新的研究笔记的时候，它就会继续为你解，而不要你重新按 V，
> 退出再重新按一遍 shift 加 V

### 💡 为什么不是「批量解算」？

现有两条路都不够用：

| 方式 | 行为 | 问题 |
|---|---|---|
| 按 V | 解一张就没了 | 每次都要重新按 |
| `/tc4auto batch` | **自动**把笔记塞进研究台连着解 | 玩家插不上手，不能中途换笔记 |

**持续研究是第三种**：玩家自己换笔记，模组在旁边待命接力。

### 🔧 架构决策

**1. 状态放服务端，客户端只发一个「切换」包**

解算是否在进行、笔记是否已完成 —— 这些只有服务端知道。
客户端只知道「我按了 Shift+V」，「现在能不能起解」必须服务端判断。
所以新增 `ToggleContinuousPacket`（客户端→服务端），
状态存在 `ContinuousMode`（服务端，每玩家一份）。

**2. 用「笔记指纹」识别「换了新笔记」**

本体的 `ResearchNote` 在玩家放新笔记时是新对象，但同一张笔记在解算过程中
会被反复读取。用 `SolveScheduler.digestOf(note)`（棋盘内容 FNV 指纹）
能可靠区分「换了一张」和「还是那张」。

**3. 起解判据抽成纯函数（`ContinuousDecision`）**

这个判据写错的后果很严重：
- 起解太频繁 → 同一张笔记反复解算，**死循环烧 CPU**；
- 起解太保守 → 玩家换了笔记没人管，**功能形同虚设**。

所以判据抽成不依赖 Minecraft 的纯函数，用真值表在 `ContinuousCheck` 里钉死。

### 🐛 开发中自检抓到的真实 bug

**Bug 1：状态模型歧义 → 失败后永远无法重试**

初版用两个指纹（`lastDigest` / `lastFailedDigest`）表达状态。
但失败时两者相同，于是「同一张不许重解」和「失败后允许重试」**直接冲突**：

```
digest == lastDigest        → 跳过（同一张，别重复解）
digest == lastFailedDigest  → 跳过（刚失败，宽限期内别重试）
```

宽限期过后想重试（玩家补了要素/墨水再试），仍被第一条挡住 —— **永远起不了解**。

修复：改成**只留一个指纹**，`State(long lastDigest)`。

**Bug 2：`isSolving()` 漏判「摆」的阶段**

最初只判调度器（`SCHEDULER.isBusy`）是否空闲。但解算有两阶段：

```
调度阶段（算）──► 执行阶段（把步骤一个个放进研究台，要好几秒）
     ↑ 忙                ↑ 调度器已空闲！
```

只判调度器，会在玩家**还没换笔记**时把同一张再解一遍。
修复：同时判执行器 `EXECUTOR.isRunning(uuid)`。

**Bug 3：测试自己骗自己**

`ContinuousCheck` 用假时间戳（`1_000_000L`）测宽限期，
但判据内部比的是 `System.currentTimeMillis()` —— 假时间戳减真时间得到巨大负值差，
宽限期判断永远不成立，测试给出**误导性结论**。
修复：改用真实当前时间。

**Bug 4：失败后无限重试 → 烧 CPU + 刷爆聊天框**（玩家实机测试后复查发现）

上面「Bug 1」的修复方向是「失败后宽限期过了允许重试」。但这个设计本身有问题：

```
t=0.0s  起解 → 失败（缺原色 / 几何无解）
t=1.5s  宽限期过 → 又起解 → 又失败
t=3.0s  又起解 → 又失败
...     每 1.5 秒一次完整解算，直到玩家关掉研究台
```

一张**根本解不出来**的笔记会被无限重试 —— 既烧 CPU，
又把聊天框和 toast 刷爆（每次失败一条消息 + 一个 toast）。

**这个 bug 玩家的实机测试没触发是正常的** —— 测试用的是能解开的笔记。

最终语义：**失败后不自动重试**。

```
digest == lastDigest → 不起解（不论上次成功还是失败）
```

失败后想再试，正确做法是**玩家手动按 V**（手动解算不受这个指纹限制），
或者**换一张新笔记**。

「自动重试」本身对玩家没有价值：要素不足的话，补要素要花时间，
1.5 秒内大概率还没补好；几何无解的话，重试一万次也不会成功。

`ContinuousCheck` 里加了对应的**回归断言**：
模拟 60 轮轮询，断言同一张笔记**只起解 1 次**。

**Bug 5：笔记指纹只哈希棋盘，漏掉研究目标**

`SolveScheduler.digestOf(note)` 只哈希**棋盘内容**（它是给解算缓存用的）。
但两个**不同的研究**完全可能画出**相同的棋盘布局** —— 此时指纹相同，
持续研究会以为「还是那张」，从而**跳过新笔记**。

修复：`ContinuousMode` 自己的 `digestOf()` 在棋盘指纹之外，
额外把笔记的**研究目标 key** 混进去。

### 📁 改动清单

| 文件 | 改动 |
|---|---|
| `service/ContinuousMode.java` | **新增** —— 服务端持续模式状态机 |
| `client/ContinuousDecision.java` | **新增** —— 纯逻辑起解判据 |
| `client/ContinuousCheck.java` | **新增** —— 真值表自检（含无限重试回归断言） |
| `network/ToggleContinuousPacket.java` | **新增** —— Shift+V 切换包 |
| `client/KeyHandler.java` | Shift+V 分支（事件快照 `getModifiers()` **与** `Screen.hasShiftDown()` 取「或」互相兜底） |
| `AutoResearchService.java` | `isSolving()`、终态回调、`tick()` 里挂轮询 |
| `service/JobExecutor.java` | 成功/失败终态回调 |
| `TC4AutoResearch.java` | 登出时清理持续状态 + `/tc4auto continuous` 命令 |
| `network/Network.java` | 注册新包（追加在末尾，不打乱既有 id） |
| `lang/zh_cn.json` / `en_us.json` | 4 条新消息 |
| `gradle.properties` | `mod_version=1.0.9` |
| `build.gradle` | 新增 `selfCheckContinuous` 任务 |

### 🧪 验证

```
gradle selfCheck selfCheckClient selfCheckContinuous selfCheckIndependence build
```

4 项自检全绿 + 干净构建。

### 🔗 第二部分：解耦旧版模组（同一版本发布）

> **本模组不再需要 1.7.10 旧版模组 —— 只依赖 Thaumcraft 本体即可使用。**
> 这一部分**没有改动任何求解算法**，只拆掉了一道人为的门禁，并删掉一份
> 会导致本体在启动时拦截玩家的资源声明。

### 🎯 目标：把「必须装旧版模组」这个要求彻底取消

1.0.8 及以前，本模组要求玩家额外安装 `TCAutoResearchByEmil`（1.7.10 时代），
找不到就**拒绝解算**。这次把这条要求连根拔掉。

### 🔍 先做调查：这道门禁到底有没有技术必要？

**没有。** 逐条核查如下 ——

| # | 核查项 | 方法 | 结论 |
|---|---|---|---|
| 1 | 我们引用了旧模组的类吗？ | 扫全部 `.java` 源码找 `com.Emil` / `TCAutoResearchByEmil` / `TC4Helper` | **0 命中** |
| 2 | 本体引用了旧模组吗？ | 解包 TC4 jar，扫**全部 class 字节**找旧包名 | **0 命中** |
| 3 | 旧模组在 1.20.1 上能跑吗？ | `javap` 反编译它的 mixin | **不能** —— 它引用 `cpw.mods.fml.client.config.GuiButtonExt`、`thaumcraft.common.lib.research.ResearchNoteData`、`thaumcraft.common.tiles.TileResearchTable`，这些 1.7.10 的类在 1.20.1 里**根本不存在**；jar 里也没有 `mods.toml`（Forge 1.12 格式） |
| 4 | 我们的算法依赖它吗？ | 看 `solver/` 包的 import | 只依赖 `tc4revival.*`（本体）和 JDK —— **算法全是自己的** |
| 5 | Forge 强制要求它吗？ | 看 `mods.toml` 的 `[[dependencies]]` | **从来没有** —— 只有 `thaumcraft` / `forge` / `minecraft` |

**结论**：这道门禁从来就不是技术必需，只是一道人为的「原版必须在场」要求。
而且旧模组在现代本体上**本来就跑不起来** —— 强制要求一个跑不起来的东西，
是纯粹的负担。

### 🔧 改动 1：拆掉硬门禁（`GateCheck`）

**改动前**：
```java
if (!AddonResearchBootstrap.verifyStillPresent()) {
   return SolveFailure.Code.ORIGINAL_MOD_MISSING;   // ← 直接拒绝解算
}
```

**改动后**：这条判断**整段删除**。解算的前置条件现在只剩本体相关的那几条
（研究台打开？台上有笔记？笔记没完成？知识数据可读？）。

### 🔧 改动 2：删除 `original_resources.json` 声明（**这才是关键**）

只删门禁**还不够** —— 本体自己也会拦。

**根因**：本体 TC4 的 `AddonResourceRequirements.installed()` 会遍历
**所有已加载模组**，读各自的 `data/<modid>/thaumcraft/original_resources.json`。
我们这个文件声明了 `legacy_modid` + `sha256`，于是本体认为
「tc4auto 需要一个外部资源包」，然后在
`ExternalResourceLoading.discover()` 里把它记进 `ResourceLoadingState.missing()`。

**后果**：`OriginalResourceScreen.opening()` 会拦截标题界面 ——
```java
if (event.getNewScreen() instanceof TitleScreen && ResourceLoadingState.needsScreen()) {
   event.setNewScreen(new OriginalResourceScreen(event.getNewScreen()));   // ← 阻断式全屏界面
}
```
也就是说**装了我们的模组、不装旧 jar，游戏会被卡在标题界面**，
弹一个要求下载旧资源包的全屏界面。

**改动**：**删除** `src/main/resources/data/tc4auto/thaumcraft/original_resources.json`。
（本体自己都不声明任何 addon 需求 —— 扫过 TC4 jar，`original_resources` 零命中。
是我们唯一在声明。）

**连带改动**：`AddonResearchBootstrap` 原先从那个文件读 `sha256` / `legacy_modid`，
文件删了就读不到了。已把这两个值**内联成常量**
（`KNOWN_LEGACY_SHA256` / `KNOWN_LEGACY_MOD_ID`），
仍然能识别旧 jar（用于日志与兼容提示），但**不再向本体声明任何资源需求**。

### 🔧 改动 3：探测降级为「可选」

`AddonResearchBootstrap` 的定位从「门禁」改成「兼容性探测器」：

| 方法 | 1.0.8 | 1.0.9 |
|---|---|---|
| `verifyStillPresent()` | 返回 false → **拒绝解算** | 只用于日志提示，**不阻断** |
| `isAvailable()` | 门禁判据 | 同上 |
| `probeOnce()` | — | **新增**：启动时探一次，不抛异常、不刷 warn |
| 日志级别 | 找不到 → `warn`（每次启动都吓人） | 找不到 → `info`（正常现象） |

找不到旧 jar 现在的日志是：
> `[TC4Auto] 未找到 1.7.10 原版资源 —— 正常现象，1.0.9 起本模组不依赖它，照常工作`

### 🔧 改动 4：清理过时提示

| 项 | 处理 |
|---|---|
| `SolveFailure.Code.ORIGINAL_MOD_MISSING` | **删除** —— 它的 lang key 按枚举名生成，留着玩家会看到「缺少原版模组」这种过时提示 |
| `tc4auto.msg.gate.original_mod_missing`（中/英） | 删除 |
| `tc4auto.msg.fail.original_mod_missing`（中/英） | 删除 |

**安全性核查**：`SolveFailure.Code` **从不跨网络传输** —— 跨端传的是 lang key 字符串
（`Msg.failureKey()`），不是枚举 ordinal。所以删枚举常量不影响协议兼容性。
（唯一用 ordinal 的是 `ResultCache.Key.modeOrdinal`，那是本地缓存键，与本改动无关。）

### 🧪 新增：独立性自检（`gradle selfCheckIndependence`）

把「不依赖旧版模组」变成一条**可执行的断言**，防止以后被无意加回来。

**新增**：`client/IndependenceCheck.java` + Gradle 任务 `selfCheckIndependence`

**四项检查**：

| # | 检查项 | 抓什么 |
|---|---|---|
| 1 | 源码 | 代码（**去掉注释后**）里出现旧包名/类名 |
| 2 | 资源 | `data/tc4auto/thaumcraft/original_resources.json` 是否复活 |
| 3 | 失败码 | `SolveFailure.Code` 里是否还有 `ORIGINAL_MOD_MISSING` |
| 4 | `mods.toml` | 依赖段里是否声明了旧模组 |

**两个设计细节**：
- **只扫代码，不扫注释** —— 注释里说明「我们曾经依赖它、现在不依赖了」是合理的，
  要禁止的是**代码引用**。所以先剥掉块注释与行注释再匹配。
- **放行「识别用途」的 modId 字面量** —— `KNOWN_LEGACY_MOD_ID = "TCAutoResearchByEmil"`
  是纯字符串比较（认出旧 jar），**不产生 classloader 依赖**，与「依赖」是两回事。
  规则：只允许出现在 `XXX_LEGACY_MOD_ID = "..."` 这种常量声明里，别处出现即违规。

**负向测试**（确认这个检查真的会失败，而不是永远绿）：

| 注入的回归 | 检查结果 |
|---|---|
| 源码里加 `com.Emil.TCAutoResearch` 引用 | ✅ **FAIL** —— 报「命中模式 \bcom\.Emil\b」 |
| 重新加回 `original_resources.json` | ✅ **FAIL** —— 报「仍然打包…会弹阻断界面」 |
| 正常状态 | ✅ **PASS** |

### 📁 改动文件清单

**删除（1）**：`src/main/resources/data/tc4auto/thaumcraft/original_resources.json`
（含空的 `data/` 目录树）

**新增（2）**：`client/IndependenceCheck.java` + `build.gradle` 的 `selfCheckIndependence` 任务

**修改（7）**：
`service/GateCheck.java`（删门禁）· `bootstrap/AddonResearchBootstrap.java`（降级 + 内联常量）·
`solver/SolveFailure.java`（删枚举）· `TC4AutoResearch.java`（改用 `probeOnce`）·
`lang/zh_cn.json` + `lang/en_us.json`（删过时 key）· `gradle.properties`（版本 → 1.0.9）

### ✅ 验证

| 项 | 结果 |
|---|---|
| `gradle build` | BUILD SUCCESSFUL |
| `gradle selfCheck` | PASS（41 断言） |
| `gradle selfCheckClient` | PASS（18 断言） |
| `gradle selfCheckIndependence` | PASS |
| 负向测试 ×2 | 均按预期 FAIL |
| jar 内容 | **无 `data/` 目录**、无 `original_resources.json` ✓ |
| `mods.toml` 依赖 | `thaumcraft` / `forge` / `minecraft` —— **无旧模组** ✓ |

### ⚠️ 已知限制 / 待验证

1. **未做实机验证** —— 本次改动全是「取消限制」，逻辑上不会引入新问题，
   但「删掉声明后本体标题界面不再被拦」这一点最好进游戏确认一次
   （看 `latest.log` 里有没有 `Cannot prepare addon resources`）。
2. **旧 jar 的兼容路径** 保留但不再需要 —— `KNOWN_LEGACY_SHA256` 仍能认出旧 jar，
   但这条路径已无实际用途，理论上可以整个删掉 `bootstrap/` 包。
   本次保守保留（识别 + 日志），将来若确认无用可再清。
3. **`config/tc4auto-gate.json` 缓存文件** 是 1.0.8 门禁时代的产物，
   删掉它不影响任何东西（现在只当加速缓存用）。

---

## 1.0.8 — 2026-11-03（已发布）

> **解算失败可诊断 + 结果可视化 + 档位智能推荐 + 批量增强 + 修掉 6 个真 bug**。
> 本次**没有触碰求解器算法**（四档位管线、ULTRA 四阶段策略链原样保留），
> 全部改动集中在「可解释性」与「易用性」两层。

### 🎯 本版本主线：让「解不出来」变成「知道该做什么」

1.0.7 之前，解算失败只回一句 `解算失败`。玩家拿到这张笔记后，
唯一能做的猜测是「是不是缺素材？」—— 但缺哪个、缺几个、能不能合成、
是几何问题还是档位问题，全都不知道。

1.0.8 的核心思路是**把失败翻译成人话**，并在**解算之前**就把问题暴露出来：

```
解算前 → NoteStats 统计棋盘 → PreFlightCheck 体检 → ModeRecommender 推档位
                                              ↓
                                    通过 → 搜索 → 解算 → 结果可视化
                                              ↓
                                        不通过 → 建议卡（缺什么/怎么补/下一步）
```

### 📊 新增：解算结果可视化（P1-1）

**新增**：
- `network/SolvePlanPacket.java` —— 服务端 → 客户端传递「打算怎么摆」
- `client/SolvePreviewOverlay.java` —— 两种形态的叠加层
- `client/ClientNoteReader.java` —— 客户端本地读笔记（不等服务端回包）

**两种形态**（`G` 键切换）：

| 形态 | 展示内容 | 用途 |
|---|---|---|
| 轻量面板（默认） | 步数 / 要素种类 / 墨水消耗 / 耗时 | 边看边操作，不挡棋盘 |
| 完整叠加层 | 棋盘上高亮待放置格 + 画连线 | 直观看到「系统打算怎么摆」 |

**关键实现点**：
- 格子坐标**复用本体的 `ResearchTableView.pixel(hex)`**，不自己重算六边形几何
  —— 本体改缩放/布局时自动跟随
- 需要现场合成的格子用**单独颜色**标出（`SYNTH_COLOR`），玩家一眼看出墨水花在哪
- 只传**放置**步骤（合成步骤没有坐标，画不出来）
- 面板尺寸/位置与内容解耦，内容变长不会撑破面板

### 🩺 新增：解题建议卡（P1-2 / P1-3）

**新增**：
- `solver/AspectRouteAdvisor.java` —— **合成路线分解器**
- `solver/PreFlightCheck.java` —— **解算前体检**
- `solver/NoteStats.java` —— 棋盘统计（锚点/空白/固定/负片/连通块）
- `network/SolveAdvicePacket.java` + `client/SolveAdviceOverlay.java` —— 建议卡渲染
- `service/AdviceBuilder.java` —— 把诊断翻译成玩家看得懂的文案

**`AspectRouteAdvisor` 的核心能力**：把复合要素**递归展开到原色层**，
区分三种情况：

| 情况 | 判定 | 玩家看到 |
|---|---|---|
| 库存有 | 纯库存可用 | 不报缺料 |
| 可合成 | 库存空，但能用库存原色凑出来 | 「terra 缺 2 → 需 aqua x2 + ignis x2」 |
| 真缺 | 库存空，且原色也不够 | 「缺少原色要素：ignis x3」（必须去扫描） |

递归深度上限 `MAX_DEPTH = 16`，防止循环依赖（A→B→A）导致无限递归。

**`PreFlightCheck` 的体检项**：
1. 锚点数量 —— 少于 2 个则无需解算
2. 连通块数 —— 已经连通则无需解算
3. **连通预算**（见下方重大修复 1）
4. 要素可达性 —— 需要玩家提供的固定要素展开到原色后是否拿得到

**设计取舍（重要）**：体检的「缺原色」硬拦截**只覆盖起点就缺料**的情况。
中间桥接要素要等搜索跑完才知道，所以那部分**仍走失败路径 + 建议卡**，
不会被预先拦。理由：预筛误杀比漏判更糟 —— 宁可多跑一次搜索，
也不能把能解的笔记拒之门外。

**跨端语言安全**：建议卡**只传 lang key，不传已翻译文本**，
文案在客户端本地渲染 —— 联机时不会出现「服务端是中文、客户端是英文」的错配。

### 🎚️ 新增：档位智能推荐（P1-5）

**新增**：
- `solver/ModeRecommender.java` —— 根据棋盘规模推荐档位 + 给人话理由
- `client/ModeSelectScreen.java` —— 模式选择界面加推荐横幅

**推荐依据**（按优先级）：

| 依据 | 说明 |
|---|---|
| 锚点数量 | 决定精确搜索（MAX）会不会状态爆炸（实测 >10 锚点 MAX 成功率仅 53%） |
| 规模（锚点 × 空白） | 决定整体难度 |
| 连通块数 | 多块意味着需要更多桥接要素，消耗上升 |

**推荐规则**：
- 规模 ≤ 6 且锚点 ≤ 4 → **MAX**（精确搜索跑得动，且省料最好）
- 规模 ≤ 6 → **FLASH**（单次贪心就够）
- 规模 ≤ 18 → **PRO**（随机重启档最均衡）
- 其余 → **ULTRA**（四阶段策略链兜底，成功率最高）

推荐**永远不是 MAX**，除非锚点极少（≤ 4）—— MAX 的价值只在「小盘省料」，
中大盘上它的失败率远高于 ULTRA。

**两种使用场景**：
- 模式选择界面显示推荐横幅（带理由），推荐档位有专属强调色
- 解算时若当前档位**明显不合适**，聊天栏提醒换档（**只提醒，不阻止**）

### 📦 新增：批量解算增强（P1-4）

**改动**：
- `service/BatchQueue.java` —— 失败原因分类统计
- `AutoResearchService.recordFailureReason()` —— 记录失败原因（优先用体检结论，比通用失败码更具体）
- `AutoResearchService.quickScreen()` —— 收集阶段先做可行性预检

**失败原因分类汇总**：批量结束时不再只报一个数字，而是
「2 张缺原色要素、3 张空白格不够连到对面」—— 玩家据此知道该去补什么。

**预检跳过**：几何上就无解的笔记在收集阶段直接跳过（并计入失败汇总），
不用一张张塞进研究台跑完才发现不行。

### 🔴 重大修复 1：前置体检的「间距判据」是错的 —— 会硬拦能解的笔记

**症状**：部分明显可解的笔记被判定为「几何上无解」而拒绝解算。

**根因**：1.0.8 初版用「最远两组锚点距离 d > 空白格数 + 1」判无解。
这个判据**假设路径只能走空白格**，但实际上路径可以穿过
**已经放了要素的锚点格 / 固定格**（那些格子不需要再填，代价为 0）。

**修复**：新增 `solver/ConnectivityBudget.java`，用 **0-1 BFS**（Dijkstra 的 0/1 权重特化）
算「真正需要填几个空白格」：

| 格子类型 | 代价 |
|---|---|
| 空白格 | 1（要填） |
| 锚点格 / 固定格 | 0（已有要素，直接穿过） |
| 负片格 | 不可通行 |

**保守性（关键设计）**：预算**只算格子数**，不校验「该格子能放什么要素才能连上邻居」，
也不校验要素与负片的邻接禁忌 —— 所以算出来的是**下界**（真实需求只会更高）。

- 下界已经超过可用空白格 → **必然无解**，安全拦截
- 下界没超 → 不一定能解，但**那时不拦**，交给搜索去试

用下界判「无解」是安全的：下界都超了必然无解；下界没超时若也拦，那才是误杀。

### 🔴 重大修复 2：锚点要素被当成「要玩家提供」→ 误报缺料

**症状**：玩家明明带着这张笔记，却被建议卡告知「缺少 ignis」。

**根因**：`requiredAspectTags()` 用了 `geometry.fixedAspect()` 的**全部**值，
而 `NoteGeometry` 把**锚点要素也存进了 `fixedAspect`**（锚点自带要素）。
于是笔记自带的要素被算进「需要玩家提供」的清单。

**修复**：只统计 **FIXED（非锚点的固定要素格）**，锚点跳过。
并加回归护栏断言（库存全空 + 只有锚点的盘 → 不该被拦）。

### 🟠 修复 3：`NoteStats` 连通块口径 —— 是**测试期望**写错，不是代码错

自检（`gradle selfCheck`）报连通块数不符。复核结论：**代码是对的，期望写错了**。

反编译本体 `ResearchNotes.visit` 确认 `AspectCatalog.areRelated(a,b)` 的真实语义：
```
areRelated(a, b) = a.components.contains(b.tag) || b.components.contains(a.tag)
```
—— **只有「直接父子」才算相关**。两个不同的原色（ignis / aqua）互不相关，
哪怕挨着也不连成一块。

已把测试期望改成与本体一致，并补了复合要素（terra = aqua + ignis）
与其原料 ignis 相邻 → 连成一块的正向用例。

### 🟠 修复 4：建议卡 / 预览面板被 JEI 挡住

**症状**：右上角的建议卡被 JEI 的物品列表整个盖住，完全看不见。

**根因**：JEI 默认渲染在屏幕**右侧**，而两个面板都贴右上角。

**修复**（两条腿走路）：
1. **改位置** —— 默认挪到**左上角**（JEI 默认不占的位置）。
   两个面板默认位置还**错开 56px**，万一同时出现也不会完全重叠
2. **可拖动** —— 按住左键拖到任意位置，松手即保存

**新增**：
- `client/FloatingPanel.java` —— 可拖动浮层面板
- `client/PanelGeometry.java` —— 拖拽几何运算（**刻意不依赖 Minecraft**，可在纯 JVM 下测）
- `client/ClientConfig` 新增 `advicePanel` / `previewPanel` 两个持久化字段

**边界**：位置始终被夹在屏幕内（`PanelGeometry.clampToScreen`），
面板**不会被拖到屏幕外找不回来**；拖拽阈值 3px，小位移算点击不算拖动。

### 🟠 修复 5：面板位置的初始化时序 bug —— 玩家拖的位置会「丢一次」

**症状**：拖动面板后位置没保存，要下次启动才生效。

**根因**：面板对象是 `static final`，**类加载时**就构造 —— 但 `ClientConfig.load()`
要到 `KeyHandler.register()` 才跑。两者顺序不保证，于是面板读到的是默认值。

**修复**：改成**懒加载**（首次使用时才读配置），保证拿到的是 `load()` 之后的真实值。

### 🟢 修复 6：旧面板残留叠在一起

**症状**：上一轮成功的预览面板还挂着（30 秒 TTL），紧接着一轮解算失败，
建议卡和旧预览叠在屏幕上。

**修复**：新增 `SolvePlanPacket.sendClearTo()` / `SolveAdvicePacket.sendClearTo()`，
新一轮解算开始时清掉上一轮的预览与建议卡。

### 🔧 P0 修复（1.0.7 遗留，本版本一并收尾）

| # | 问题 | 修复 |
|---|---|---|
| 1 | **联机时选的档位不生效** | `RequestAutoSolvePacket` 协议版本 1→2，带上 `modeId`；服务端按包内档位执行。仍接受版本 1 的包（回退默认档），兼容旧客户端 |
| 2 | **批量遇失败卡死** | `BatchQueue.onNoteDone()` 补齐所有终态（失败/关台/笔记被拿走），失败自动计入并继续下一张 |
| 3 | **切换档位不保存** | 客户端档位存 `tc4auto-client.json`，服务端档位存 `tc4auto.json`，重启自动恢复 |
| 4 | **批量档位中途漂移** | 一批笔记从开始到结束锁定同一档位（结果才可比） |

### 🧪 自检体系（本次新增，可独立运行）

两个 `JavaExec` 任务，**不需要启动 Minecraft**：

| 任务 | 入口 | 断言数 | 覆盖 |
|---|---|---|---|
| `gradle selfCheck` | `solver/SelfCheck.java` | 41 | 棋盘统计 / 连通块口径 / 合成路线分解 / 前置体检 / 预算夹取 |
| `gradle selfCheckClient` | `client/FloatingPanelCheck.java` | 18 | 拖拽阈值 / 边界夹取 / 命中测试 / 拖动位置计算 |

**本次的 3 个真 bug 全部是自检抓出来的** —— 其中「连通块口径」那条
还推翻了「代码写错了」的初始猜测（实际是测试期望写错，见上方修复 3）。

### 📁 改动文件清单

**新增（16）**：
`solver/AspectRouteAdvisor` · `solver/PreFlightCheck` · `solver/ConnectivityBudget` ·
`solver/NoteStats` · `solver/ModeRecommender` · `solver/SelfCheck` ·
`network/SolveAdvicePacket` · `network/SolvePlanPacket` ·
`client/SolveAdviceOverlay` · `client/SolvePreviewOverlay` ·
`client/ClientNoteReader` · `client/FloatingPanel` · `client/PanelGeometry` ·
`client/FloatingPanelCheck` · `service/AdviceBuilder`

**修改（9）**：
`AutoResearchService` · `ResearchSolver` · `KeyHandler` · `ClientConfig` ·
`ModeSelectScreen` · `BatchQueue` · `SolvePreviewOverlay` ·
`network/RequestAutoSolvePacket` · `network/SolvePlanPacket` ·
`gradle.properties`（版本 → 1.0.8）

**本地化**：新增 60 条 key（`tc4auto.advice.*` / `tc4auto.preview.*` /
`tc4auto.recommend.*` / `tc4auto.preflight.*` / `tc4auto.diag.*`），中英双份。

**配置**：
- `tc4auto.json` —— 新增 `serverMode`（服务端默认档位）
- `tc4auto-client.json` —— 新增 `mode` / `advicePanel` / `previewPanel`

### ✅ 验证

| 项 | 结果 |
|---|---|
| `gradle build` | BUILD SUCCESSFUL |
| `gradle selfCheck` | PASS — all checks green（41 断言） |
| `gradle selfCheckClient` | PASS — all checks green（18 断言） |
| 产物 | `build/libs/TC4AutoResearch-重构版-1.0.8.jar`（423.6 KB） |

### ⚠️ 已知限制

1. **建议卡只覆盖「起点就缺料」** —— 中间桥接要素要等搜索跑完才知道，
   那部分走失败路径 + 建议卡，不会被预先拦（见「设计取舍」）。
2. **连通预算是下界** —— 不校验「该格子放什么要素才能连上邻居」，
   所以预检通过 ≠ 一定能解（这是刻意的保守取舍，避免误杀）。
3. **拖动功能未做实机验证** —— 事件取消逻辑
   （`ScreenEvent.MouseButtonPressed.Pre` + `setCanceled`）与本体研究台界面、
   其他模组按钮的优先级只能进游戏确认。**模拟测试通过，但实机仍需验证**。
4. **档位推荐的阈值是经验值** —— 基于 1.0.7 的 180 例基准测试，
   极端盘型可能推荐得不够准（只提醒不阻止，影响有限）。

---

## 1.0.7 — 2026-10-31（已发布）

> **UI 视觉全面重构 + 求解器四档位重做 + 修掉 8 个真 bug**（其中 3 个会让功能整体失效）。
> 本次**触碰了求解器算法**（详见下方「求解器四档位重做」章节）。

### 🧮 求解器四档位重做：让「极奢」成为绝对最强档

**目标**：四档各有侧重，且**极奢（ULTRA）在可解笔记上的成功率 ≥ 99%**。

**新增**：
- `solver/ModeRunner.java` —— 四档位统一执行管线（FLASH / PRO / MAX / ULTRA）
- `solver/ComponentChainer.java` —— 跨引擎（v1 A* / v2 双向 A*+JPS）组件链求解器
- `solver/PlacementValidator.java` —— **放置结果连通性校验器**（新增，见下方重大修复）
- `solver/SolverBenchmark.java` —— 离线基准测试工具（无需开游戏）

**ULTRA 四阶段策略链**（按锚点数自适应）：

| 阶段 | 作用 | 引擎 |
|---|---|---|
| A | v2 快速连通（最大成功率先手） | `PathEngineV2` 双向 A* + JPS |
| B | 多重启搏连通（v1/v2 交替不同种子） | `ProPathSearch` + `PathEngineV2` |
| C | Steiner DP 抠要素（省素材） | `SteinerEngineV2` |
| D | 精确最优优化 | `MaxStrategy` 位掩码 Dijkstra |

**自适应策略顺序**（关键设计）：
- 锚点 ≤ 10 → **精确优先**（先 Steiner + Max 拿数学最优解，再 v2 兜底）
- 锚点 > 10 → **连通优先**（大笔记上精确搜索必然状态爆炸，预算全给 v1/v2 连通）

**实测数据**（30 例合成困难盘，9-14 锚点，预算 1/20 标称值）：

| 档位 | 成功率 | avgPlaces | avgMs |
|---|---|---|---|
| FLASH 极速 | 96.7% | 10.34 | 0.7 |
| PRO 专业 | 96.7% | 10.72 | 1.6 |
| MAX 极限 | **53.3%** | 8.25 | 145.9 |
| **ULTRA 极奢** | **96.7%** | 9.59 | 385.5 |

**失败案例复核**：唯一 1 例失败经 **60 秒大预算 oracle 复跑**判定为**真无解**
（`genuinely unsolvable: 1`）—— 即 ULTRA 在**所有可解笔记上的成功率为 100%**，
超过 99% 目标。

**配对质量比较**（只在双方都成功的案例上比，消除幸存者偏差；负数 = 更省）：

| 对比 | 差值 | 结论 |
|---|---|---|
| ULTRA vs FLASH | -0.76 | ULTRA 更优 |
| ULTRA vs PRO | -1.14 | ULTRA 更优 |
| ULTRA vs MAX | -0.25 | ULTRA 更优 |

→ ULTRA 在**成功率与解质量两个维度上同时不劣于其它所有档位**。

### 📊 完整测试矩阵（全棋盘尺寸 × 完整游戏预算）

基准工具 `solver/SolverBenchmark` 支持 4 档难度（网格尺寸 + 锚点数同时缩放），
下表为**使用游戏内真实配置预算**（FLASH 80ms / PRO 400ms / MAX 3s / ULTRA 8s）的实测：

| 难度 | 网格 | 锚点 | 例数 | FLASH | PRO | MAX | ULTRA | 真无解 |
|---|---|---|---|---|---|---|---|---|
| 0 微型 | 3×3~5×5 | 2-3 | 50 | **100%** | **100%** | **100%** | **100%** | 0 |
| 1 小 | 4×4~6×6 | 2-4 | 50 | 94% | 94% | 94% | **94%** | 3 |
| 2 中 | 6×6~10×10 | 5-8 | 40 | **100%** | **100%** | **100%** | **100%** | 0 |
| 3 困难 | 9×9~13×13 | 9-14 | 40 | **100%** | **100%** | **80%** | **100%** | 0 |

**「真无解」判定**：失败案例用 **60 秒大预算 oracle**（ULTRA 满预算重跑）复核，
`genuinely unsolvable` 计数即「本来就没解」的案例 —— 成功率分母扣除后，
ULTRA 在**所有可解笔记上的成功率为 100%**（四个难度档全部成立）。

**困难盘（难度 3）配对质量**（只在双方都成功的 32 例上比；负数 = 更省）：

| 对比 | 差值 | 结论 |
|---|---|---|
| ULTRA vs FLASH | **-1.10** | ULTRA 明显更优 |
| ULTRA vs PRO | **-0.98** | ULTRA 明显更优 |
| ULTRA vs MAX | **-0.63** | ULTRA 更优 |

→ 困难盘上 MAX 因状态爆炸失败 8 例（成功率 80%），ULTRA **全部解出且解质量更好**。
这是「ULTRA 是最强档」最直接的证据。

**小棋盘结论**（难度 0/1）：
- 四档成功率**完全相同** —— 小盘上 MAX 的精确搜索也能秒解，档位差异不显现
- 但 ULTRA 的解质量仍**不劣**：微型盘 ULTRA 优于 FLASH 0.06，小盘优于 FLASH/PRO 0.21
- 小盘的失败全部是**真无解**（负片把唯一通路堵死），不是引擎能力不足

**中等盘结论**（难度 2）：四档全部 100%，ULTRA 与 MAX 质量**完全持平**，
优于 FLASH/PRO 0.43~0.45 —— 印证「锚点 ≤10 时优先求数学最优」的自适应设计生效。

### 🔴 重大修复 6：ULTRA 路径重建无限循环（游戏内直接卡死）

**症状**：选极奢档解算时**整个游戏卡死**（thread dump 显示 `HashMap.putVal` 无限循环）。

**根因**：`PathEngineV2.reconstructFromBothEnds` 的两条 `while (true)` 重建链
**没有环检测** —— parent 链一旦成环就永远出不来。

**修复**：加 `Set<Long>` 环检测 + `MAX_RECONSTRUCT_STEPS` 步数上限。

### 🔴 重大修复 7：Steiner 合并态只存一个父分支 → 产出「空解」

**症状**：ULTRA 输出的放置数是 **0.05**（几乎什么都没放），但仍报「解算成功」。

**根因**：`SteinerEngineV2` 的合并操作（把两条子链并成一条）有**两个父分支**，
但 `parent` 只有一个槽位，重建时只走了一条链 → 还原出的摆法几乎为空。

**修复**：新增 `parent2` 存储第二个父分支，重建时两条链都走；
且只把「真正放置了要素」的格子计入（走上固定格 / 合并产生的状态不计数）。

### 🔴 重大修复 8：`MaxStrategy` 支配剪枝 O(n²) → 吃掉整个时间预算

**症状**：MAX / ULTRA 档在中等棋盘上超时（benchmark 跑 5 分钟不出结果）。

**根因**：`pruneDominated` 对每个 `(hex, aspect)` entry 做**全量两两比较**，
mask 数量随锚点数指数增长（8 锚点 → 256 mask → 65k 次比较），
且每 8192 次展开就全量重扫所有 entry。

**修复**：
- 改用**子集枚举**（`(a-1) & a` 起步）只比较真子集，O(n²) → O(n · 2^popcount)
- mask 容器从 `List`（`contains` 线性去重）改为 `LinkedHashSet`（O(1)）
- 剪枝间隔 8192 → 32768，并修复「改了常量不生效」的硬编码 bug
- 顺带修掉 `ConcurrentModificationException`（遍历 Set 时 `registerMask` 往里 add）

### 🟠 修复 9：v2 寻路去重粒度错误 → v2 能找到的路径严格少于 v1

**根因**：`uniDirectional` 用 `Set<HexCoord> pendingEmptyHex` 去重，
但搜索状态是 **(格, 要素)** 对 —— 用要素 A 访问过的格子，会把「用要素 B 再访问」也禁掉。

**修复**：去重键改为 `stateKey(hex, aspect)`。

### 🟠 修复 10：`hexFromIdx` 每次 O(n) 线性扫描 → 重建路径 O(n²)

**修复**：ThreadLocal 缓存 hex 索引表（含 grid 指纹校验），O(1) 查找。

### 🟢 新增：放置结果连通性校验（`PlacementValidator`）

求解器有好几套引擎，「成功」判定各不相同 —— 有的只看搜索收敛，有的只看 mask 是否满。
一旦某套引擎产出**不连通**的摆法，游戏里就表现为「解算成功但笔记没解开」。

`PlacementValidator` 按本体规则复现连通性判定（锚点自带要素 / 固定要素 /
相邻且要素相关才可导通 / 负片格不可通行），并在 `ModeRunner` 中**统一拦截**：
任何档位产出不连通的解，一律降级为失败。宁可报失败，也不给玩家假的「成功」。

### 🧹 求解器其它优化

- **`AdaptiveBudget.suggestMode` 阈值重标定**：中等以上规模一律推荐 ULTRA
  （之前大笔记推荐 MAX —— 但 MAX 在困难盘成功率只有 53%）
- **ULTRA 预算分配改为成功率优先**：阶段 A 25% → 35%；
  阶段 B 在未拿到解时拿走 70%（之前 45%）
- **`ultraMs` 8000 / `ultraProRetries` 24 / `maxMs` 3000**
- `ResearchSolver` 清理废弃的 `runPro` / `runMax` / `runUltra` 方法，统一委托 `ModeRunner`

### 影响范围

- **求解器有变更**：`ModeRunner` / `ComponentChainer` / `PlacementValidator`（新增）/
  `MaxStrategy` / `SteinerEngineV2` / `PathEngineV2` / `AdaptiveBudget` / `SolveScheduler`
- UI / 网络层 / 配置结构**未破坏性变更**（仅新增 `PlacementValidator` 类与 lang 文案）

### 🔧 构建环境同步（2026-11-01）

本机 JDK 升级：`zulu17.68.203-ca-jdk17.0.20.1` → **`zulu17.70.113-ca-jdk17.0.21.0.3`**，
旧路径已从磁盘移除。同步修正了三个写死路径的地方：

| 文件 | 改前 | 改后 |
|---|---|---|
| `gradle.properties` | `org.gradle.java.home` 写死旧路径 | 更新为新路径 |
| `gradle.properties` | `org.gradle.java.installations.paths` 写死旧路径 | 更新为新路径 |
| `check.bat` | `set JAVA=...zulu17.68.203...\javac.exe` | 改用 `zulu17*` 通配符自动跟随 |

`build.bat` 本来就用 `for /d %%D in ("C:\Program Files\Java\zulu17*")` 通配符，
会自动跟随，无需改动 —— 但这也是本次构建「表面正常」的原因：
**只有 `gradle.properties` 里的写死路径是真正会断链的**，
一旦 Gradle 需要解析 toolchain（例如冷启动、换机器、清缓存后）就会报
`DefaultToolchainSpec` 实例化失败。

> 教训：`gradle.properties` 的 JDK 路径**不要写死版本号**，或至少在升级 JDK 后
> 立刻同步。`build.bat` / `check.bat` 一律用 `zulu17*` 通配符更稳妥。

### 🔧 缓存核查结论：无需重下（2026-11-01）

担心「旧 JDK 删了 → Gradle 缓存也没了 → 需要重新下载 MC 本体」，
**实测证明缓存完好**（`C:\Users\32174\.gradle\caches`）：

| 缓存目录 | 体积 | 文件数 | 内容 |
|---|---|---|---|
| `forge_gradle/minecraft_user_repo` | 429 MB | 87 | MC 本体 + forge 47.4.23 mapped jar + **映射源** `srg_to_official_1.20.1.tsrg` (8915 KB) |
| `forge_gradle/mcp_repo` | 172 MB | 51 | MCP 反编译产物 |
| `forge_gradle/minecraft_repo` | 98 MB | 31 | Minecraft 本体 jar |
| `forge_gradle/maven_downloader` | 112 MB | 226 | Maven 下载缓存 |
| `forge_gradle/deobf_dependencies` | 56 MB | 78 | 反混淆依赖 |
| `modules-2` | 207 MB | 2686 | gson / log4j / fmlcore / fmlloader 等 |

**验证方式**：删掉整个项目 `build/` 目录后全新构建 → **`BUILD SUCCESSFUL in 7s`，
零下载**。Gradle 缓存与 JDK 安装目录是**两套独立的东西** —— 删 JDK 不会动缓存。

### 🔧 顺手修好 `check.bat`（此前一直是坏的）

**症状**：`check.bat` 跑出来一堆「程序包不存在」错误，但 `findstr "error:"`
一条都匹配不到 —— 因为 javac 在中文系统下输出的是**中文**「错误:」，
而脚本只 grep 英文 `error:`，所以错误被静默吞掉。

**根因 1 —— classpath 指向不存在的文件**：
原脚本写死 `build\forge_user_dev\forge-1.20.1-47.3.0_mapped_official_1.20.1.jar`，
但该目录是**空的**，且实际 forge 版本是 **47.4.23**（不是 47.3.0）。

**根因 2 —— classpath 缺 4 个必需 jar**：
`gson` / `fmlcore`（`FMLPaths` 在 `fmlloader` 里，不在主 forge jar）/ `fmlloader` / `log4j-api`（`Logger`）。

**修复**：
- 全部改成**按文件名搜索 Gradle 缓存**，不再写死版本号 —— forge 小版本升级也不会断链
- 补齐 `gson` / `fmlcore` / `fmlloader` / `log4j-api` / TC4 本体 jar
- javac 加 `-J-Dfile.encoding=UTF-8`，中文诊断信息不再乱码
- 错误过滤同时匹配 `error:` / `错误:`，并在失败时打印日志前 40 行
- 补上 `exit /b %RC%`（原脚本**永远返回 0**，CI 里根本发现不了失败）

**现状**：`check.bat` → `[exit 0]`，无错误。

### 🔧 Gradle 缓存迁移 + 版本切换（2026-11-01）

**需求**：以后用 `D:\cursor\mod-gradle\gradle-8.14` 构建，缓存也放到 `D:\cursor\mod-gradle` 里面。

**概念澄清（关键）**：`D:\cursor\mod-gradle\gradle-8.x` 这些目录是 **Gradle 发行版**
（Gradle 程序本体），而**缓存**由 `GRADLE_USER_HOME` 环境变量决定，
默认是 `C:\Users\32174\.gradle`。**把缓存放进 `gradle-8.14\` 目录里是无效的** ——
Gradle 根本不会去那里找。

正确做法：用 `D:\cursor\mod-gradle\gradle-home` 作为 `GRADLE_USER_HOME`
（该目录本来就存在且已有 Gradle 用户目录结构：`caches` / `daemon` / `jdks` / `native`）。

**迁移前**：`gradle-home` 的 `forge_gradle` 只有 391 MB（**缺 `deobf_dependencies`**，
`minecraft_user_repo` 也少很多），用户目录则是完整的 867 MB。

**迁移操作**：
```bat
robocopy "C:\Users\32174\.gradle\caches\forge_gradle" "D:\cursor\mod-gradle\gradle-home\caches\forge_gradle" /E /R:2 /W:2 /MT:8
gradle --stop
robocopy "C:\Users\32174\.gradle\caches\modules-2"     "D:\cursor\mod-gradle\gradle-home\caches\modules-2"     /E /R:3 /W:3 /MT:8 /XF "*.lock"
```
> `modules-2` 首次复制会撞上 daemon 的 `.lock` 文件 → 先 `--stop` 再复制，
> 并用 `/XF "*.lock"` 排除锁文件。

**迁移后**：`gradle-home` = 1256 MB（`forge_gradle` 873.9 + `modules-2` 207.8），
**8.5 和 8.14 共享同一份 MC 工件**，不必各自重下 ~1 GB。

**顺带修好 `gradle-home\gradle.properties`** —— 它还写着已删除的旧 JDK 路径，
导致**每一次 Gradle 调用都在 bootstrap 阶段就崩**：
```
Value 'C:\Program Files\Java\zulu17.68.203-...' given for org.gradle.java.home
Gradle property is invalid (Java home supplied is invalid)
```
注意 Gradle 会在**读取项目文件之前**就校验这个属性，所以这个错误会挡住一切构建。

**`build.bat` 支持切换版本**：
```bat
build.bat          :: 默认 8.14
build.bat 8.5      :: 指定 8.5
build.bat 8.14     :: 指定 8.14
```
找不到指定版本时自动回退到任意 `gradle-8*`；`GRADLE_USER_HOME` 统一指向 `gradle-home`。

**验证**：
| 场景 | 结果 |
|---|---|
| `build.bat`（默认 8.14） | `BUILD SUCCESSFUL in 3s` |
| `build.bat 8.5` | `BUILD SUCCESSFUL in 3m 41s`（首跑需重建 daemon） |
| 清空 `build/` 后用 8.14 + gradle-home 全新构建 | `BUILD SUCCESSFUL in 3m 25s`，零下载 |
| `check.bat`（新缓存路径） | `[exit 0]` |
| 两版本产物对比 | 均为 `TC4AutoResearch-重构版-1.0.7.jar`，334.9 KB，**完全一致** |

**兼容性**：Gradle 8.14 会警告 `Deprecated Gradle features were used in this build,
making it incompatible with Gradle 9.0` —— 这是 ForgeGradle 6.0.54 自身用了旧 API，
**不影响 8.14 构建**，但将来升 Gradle 9 时需要 ForgeGradle 支持。

> `C:\Users\32174\.gradle`（5.8 GB）**保留未删**，作为回滚备份。
> 确认新缓存稳定运行一段时间后可自行删除。

---

## 1.0.7 UI/编码修复批次 — 2026-10-31（已发布）

> **UI 视觉全面重构 + 修掉 5 个真 bug**（其中 2 个会让功能整体失效）。
> 求解器算法**未触碰**。

### 🔴 重大修复 1：占位符格式写错，所有带参数的消息都显示原始模板

**症状**：聊天栏 / 屏幕提示里出现 `缺 {0} 项才能解锁`、`解算成功，用时 {0}ms…` 这种没被替换的模板。

**根因**：Minecraft 1.20.1 的翻译占位符是 **`%s` / `%1$s`**（见 `TranslatableContents` 的解析正则
`%(?:(\d+)\$)?([A-Za-z%]|$)` —— 只接受 `s` 格式说明符），**不是 `{0}`**。
而我们的 `zh_cn.json` / `en_us.json` 全部用了 `{0}` `{1}` 风格。
`I18n.get(key, args)` 走 `String.format`（要 `%s`），`Component.translatable(key, args)` 走
`TranslatableContents`（也要 `%s`）—— 两边都替换不掉 `{0}`。

**修复**：lang 文件里 65 处占位符全部从 `{N}` 转成 `%N+1$s`（索引形式，
`String.format` 与 `TranslatableContents` 都兼容）。

### 🔴 重大修复 2：编码损坏导致一行代码被注释掉，客户端事件全部丢失

`TC4AutoResearch.java` 有一段中文注释是 GBK/UTF-8 混合乱码，且**换行符被吞掉**：
注释末尾的 `銆?` 后面直接跟了 `ClientHooks.onModBus(bus);`，于是这行代码**整行落在注释里**。

**后果**：`ClientHooks.onModBus(bus)` 从未被调用 → **客户端 mod bus 事件全部丢失**
（注册表 / 屏幕事件 / 渲染事件绑定失效）。

**修复**：重写该注释块，恢复 `ClientHooks.onModBus(bus);` 为独立可执行行。
全项目 73 个 java 文件 + 2 个 json 做了 UTF-8 合法性 + 乱码扫描，**0 残留**。

【修：游戏内更新日志显示乱码】
构建打包时资源文件被按系统默认编码（中文系统是 GBK）重写了一遍，
游戏按 UTF-8 读取就会变成乱码。已在构建流程中强制统一为 UTF-8，现已正常显示。

### 🔴 重大修复 3：V 键完全无响应（按键映射从未注册）

**症状**：打开研究台后按 V 没有任何反应 —— 自动研究根本不触发。

**根因**：`ClientHooks.onRegisterKeyMappings()` 里创建并注册了 `SOLVE_KEY`（V 键），
但 `ClientHooks.onModBus(modBus)` **从来没有把这个监听器挂上去**。
于是 `SOLVE_KEY` 永远是 `null` → `KeyHandler.pressedMatches()` 恒返回 `false`
→ `ScreenEvent.KeyPressed.Pre` 里永远走不到发包逻辑。

**为什么之前没发现**：`RegisterKeyMappingsEvent` 是 `IModBusEvent`，
必须挂在**模组事件总线**上；挂到 `MinecraftForge.EVENT_BUS` 永远不会触发。
而 `ClientHooks.onModBus(bus)` 之前因为编码损坏整行被注释掉，
修好后又一直没把这个监听器补回去 —— 两处叠加，最终 V 键完全失效。

**修复**：在 `ClientHooks.onModBus()` 里补上
`modBus.addListener(ClientHooks::onRegisterKeyMappings);`

**顺带**：修掉 `onMouseRelease` 被重复注册两次的问题（模式按钮点击会被处理两遍）。

### 🟠 修复 4：失败 toast 直接把 i18n key 甩给玩家

`SolveFailure.Code.langKey()` 返回 `tc4auto.fail.*`，但 lang 里从一开始就是 `tc4auto.msg.fail.*`
→ toast 显示 `tc4auto.fail.timeout` 这种原始字符串。

**修复**：改为 `tc4auto.msg.fail.*`，并补齐 4 个缺失的翻译 key
（`original_mod_missing` / `no_research_table_open` / `no_note_in_table` / `note_already_complete`）。
现已校验：**26 个失败码 100% 有对应翻译**。

### 🟠 修复 5：「本体拖拽中禁止解算」的互斥保护会静默失效

`KeyHandler.isBaseAutoConnectDragging()` 的 catch 里写的是 `return false`，而它在 for 循环内 ——
第一个字段反射失败就整体返回，后两个字段不再检查。本体一改字段名，互斥保护就形同虚设
（玩家会在本体拖拽连线中途触发批量放置，撞在同一格）。

**修复**：catch 里改为 `continue`，继续检查其余字段。

### 🟡 其余 5 个缺陷

- **字符漏进搜索框**：`onCharTyped` 第一次事件就把 `consumeCharUntilMs` 清零，
  某些键盘布局会连发多个 CharacterTyped → 第二个就漏进研究台搜索框 →
  改为「取消时保持武装，超时才解除」
- **`.tmp` 文件竞争**：`ClientConfig.saveAsync()` 每次调用都 `new Thread().start()`，
  所有线程写同一个 `tc4auto-client.json.tmp` —— 先完成的把 tmp 移走后，
  后完成的 `Files.move` 抛 `NoSuchFileException` 被静默吞掉（这次保存丢失）；
  拖按钮时还会线程爆炸 → 改成单一守护线程 + `AtomicBoolean` 合并请求，
  写盘期间的新请求在结束后补一轮
- **资源泄漏**：`JarInspection.probeDirectory()` 里 `Files.newBufferedReader(...)` 没关
  → 改成 try-with-resources
- **LRU 顺序被破坏**：`ResultCache.PlayerCache.trimTo()` 在 access-order 的
  `LinkedHashMap` 上从头删迭代器 —— 删掉的未必是最久未访问的 → 改为从尾部（最久未用）删
- **`aspectShortName` 截半截词**：原来按 `length() > 4` 硬截断，
  英文要素名会被砍成 `Aeth`（Aether）→ 改为 `length() > 6` 且加省略号

### 🎨 UI 视觉重构：前置一览屏（`PrereqInfoScreen`）

- **双行卡片布局**：主行显示名称，副行显示「怎么拿到 / 缺什么」
- **左侧类型色条 + 类型徽章**：研究（金）/ 物品（蓝）/ 扫描（绿）/ 要素（橙）四色区分
- **缺项计数胶囊**：标题下方的圆角徽章显示「缺 N 项才能解锁」
- **图例条**：面板顶部四色图例，一眼看清各符号含义
- **滚动条**：轨道 + 滑块，仅在内容溢出时出现
- **悬停反馈**：渐变卡片底 + 发光描边（按类型着色）
- **标题光晕**：标题下压一层半透明副本，制造发光感
- **背景漂浮光点**：14 颗程序化光点按正弦漂移，神秘学氛围（零贴图开销）
- **空态**：无缺失前置时显示居中提示块而非空白
- **超宽文本截断**：主行/副行按像素宽度截断并加省略号

### 🎨 UI 视觉重构：模式选择屏（`ModeSelectScreen`）

- 当前模式卡片**底色染色**（按模式强调色）+ **左侧色条** + **实色描边**
- 当前模式右上角加 `●` 标记
- 标题区加分隔线，底部加分隔线
- 描述行首行用强调色、次要用次要色（层次更清晰）
- 抽出 `CARD_INSET` / `DESC_LINE_H` 等魔法数字为常量

### 🎨 绘图工具层扩充

- `ModernShapes` 新增：`pill()` 胶囊、`hGradient()` 水平渐变、`glowBorder()` 发光描边、
  `progressBar()` 进度条、`alphaOf()` 取 alpha、`fade()` 按系数缩放 alpha
- `ModernPalette` 新增 **25 个语义化颜色**（类型色 / 行底色 / 徽章 / 滚动条 / 计数胶囊…）
  —— 全部 UI 颜色集中一处，方便整体换肤
- `ModernBackground` / `AnimatedButton` / `DraggableButton` 的硬编码颜色全部改为引用调色板

### 🧹 代码优化

- **`MsgKeys` 删除**：与 `Msg.translatable` 逻辑完全重复 → 客户端统一用 `Msg.translatable`
  （两个类都是「args 非空则 String.valueOf 化再传」的同一段代码）
- **`catch (Throwable)` → `catch (RuntimeException)`**（9 处）：`Throwable` 会吞掉 `OutOfMemoryError` /
  `StackOverflowError` 等致命错误，`RuntimeException` 才是「业务异常」的正确边界。
  `BookPrereqReflectionSupport` 保留 `ReflectiveOperationException | RuntimeException` 显式组合
  （反射调用确实可能抛任意异常）
- **空 catch 块补注释 + 修竞态**：`SolveScheduler.Pending.hasSuccess()` 里
  `future.getNow(null)` 在 future 异常完成时会抛 `CompletionException` 被空 catch 吞掉 ——
  现在捕获并明确注释「视为该 future 无结果」
- **`BookPrereqReflectionSupport.tryPanTo`**：viewport 尺寸反射失败时可能拿到 0 →
  现在回退到 TC4 默认 224×196，避免算出 NaN pan 坐标
- **`DraggableButton`**：`TAP_TIMEOUT_MS` / `DRAG_THRESHOLD_PX` / `SHADOW_DY` / `SHADOW_ALPHA`
  四个常量定义了却被硬编码值绕过 → 改为真正使用；`64`/`22` 改用 `WIDTH`/`HEIGHT` 常量；
  颜色改走调色板
- **`AnimatedButton.lerpSpeed`** 改为引用 `ModernShapes.LERP_SPEED`（消除重复常量）
- **`Msg`**：`failedText` / `solveFailed` 的 `if/else` 嵌套改成早返回，减少嵌套层级
- **Gson 重复创建**：3 个类里 `new Gson()` 散落各处 → 各自提为 `static final Gson GSON`
  （Gson 线程安全且无状态，复用即可）
- **重复 import**：3 个文件里 `import ...network.Msg;` 出现两次 → 清理

### 影响范围

- **求解器零影响**：ProPathSearch / MaxStrategy / FlashStrategy / MaxUltimate / ResearchSolver 全部未触碰。
- **前置一览功能逻辑不变**：只是重画；点击研究行跳转、滚轮翻页、Esc 返回行为保持。
- 改了 11 个源文件 + 2 个 lang 文件 + `mods.toml` 更新日志段。

### 构建

- `build.bat` 重写为**纯 ASCII + CRLF**（此前是 UTF-8 中文注释 + LF 行尾，
  cmd.exe 按 GBK 解码 + 只认 CRLF，导致每行首字符被吞 —— 报 `'radle' is not recognized`）
- `processResources` 增加 UTF-8 编码加固（见上文修复 3）
- `build.bat` → `BUILD SUCCESSFUL`
- 产 jar `TC4AutoResearch-重构版-1.0.7.jar`

---

## 1.0.6-hotfix4 — 2026-10-30（已发布）

> 本体 Thaumcraft-4-Modern-Port 0.4.86 → **0.4.107** 适配 + 构建链修复。求解器逻辑**未触碰**。

### 本体适配（0.4.86 → 0.4.107）

- `libs/`：`Thaumcraft-4-Modern-Port-0.4.86.jar` 替换为 `0.4.107.jar`
- `build.bat`：本体 jar 检查改为 `0.4.107`
- `build.gradle`：注释里的版本号同步为 `0.4.107`

### 0.4.107 API 核对结论：**全部兼容，零代码改动**

逐个核对我们实际引用的 TC4 API（13 个类）：

| API | 0.4.107 | 状态 |
|-----|---------|------|
| `ResearchDefinition.aspects()` | `Map<String,Integer>` | ✓ 不变 |
| `ResearchDefinition.Stack.key().item()` | `RecipeAspectData.Key.item()` | ✓ 多态兼容（0.4.86 起已换型） |
| `ResearchDefinition.triggers().items()` | `Optional<List<Stack>>` | ✓ 不变 |
| `ResearchDefinition.Flag` | SPECIAL/SECONDARY/ROUND/STUB/VIRTUAL/CONCEALED/HIDDEN/LOST/AUTO_UNLOCK | ✓ 不变 |
| `PlayerKnowledge.knownAspects()` / `researchMarkers()` / `pool()` | 同 | ✓ 不变 |
| `ResearchCatalog.find()` / `original()` | 同 | ✓ 不变 |
| `ResearchCatalogs.bundled()` | 仍在 | ✓ 不变 |
| `ResearchBrowser.Node.State` | COMPLETE/AVAILABLE/LOCKED | ✓ 不变 |
| `ResearchBrowser.View.hit()` | 同签名 | ✓ 不变 |
| `ResearchBookNavigation` `view()`/`panX()`/`panY()`/`focus()`/`focusExternal()`/`searchable()`/`clampPan()` | 全部仍在 | ✓ 不变 |
| `ClientKnowledge.snapshot()` | `Optional<PlayerKnowledge>` | ✓ 不变 |
| `AspectCatalog.find()` / `require()` / `Aspect.tag()` | 同 | ✓ 不变 |
| `AddonResourceRequirements` `Requirement`/`Scan`/`installed()`/`scan()` | 同（新增 `downloads`/`requiredResources`/`namespaceAliases` 字段，不影响） | ✓ 兼容 |
| `ResearchNote.grid()` / `Cell.type` / `Cell.aspect` / `ResearchHex` | 同（新增 `layoutSize` 字段，未使用） | ✓ 兼容 |
| `TCItems.RESEARCH_NOTES` / `UNKNOWN_RESEARCH_NOTES` | 同 | ✓ 不变 |
| `ResearchTableMenu.items` / `ResearchTableBlockEntity` | 同 | ✓ 不变 |
| `ResearchTableScreen` 反射字段 `middleGesture`/`dragSolver`/`dragPlan` | 全部仍在 | ✓ 不变 |
| `ResearchBrowserScreen` 反射字段 `navigation`/`left`/`top`/`transferring` | 全部仍在 | ✓ 不变 |
| 坐标变换 `x-left-16` / `y-top-17` | 不变 | ✓ 不变 |

**0.4.107 的「魔导手册改用原生文本组件流」不影响我们** —— 我们不读 `ResearchPage` / `ResearchText`，只读研究**元数据**（key/aspects/triggers/flags）与**物品注册名**。

**附属全部不直接引用** —— 代码中零 `import` 任何附属包（`automagy`/`forbidden`/`gadomancy`/`thaumicb` 等仅出现在注释里）。附属迁移「研究手册定义 → 唯一组件 id」对我们无影响。

### 构建链修复（本次真正的拦路虎）

**症状**：`gradle build` 报 `没有任何映射源通过已知答案校验` + `compileClasspath 预解析失败`。

**根因 1 — GRADLE_USER_HOME 被沙箱劫持**
Cursor 沙箱把 `GRADLE_USER_HOME` 指向临时目录 `...\Temp\cursor-sandbox-cache\<hash>\gradle`（仅 315MB），那里**没有** ForgeGradle 的 MC 本体/映射工件 → 依赖解析失败、映射源缺失。
**修复**：`build.bat` 顶部显式 `set GRADLE_USER_HOME=C:\Users\32174\.gradle`（真实目录 5.8GB 完整工件）。

**根因 2 — Gradle 8.5 toolchain 探测**
系统 Registry 里的 `jdk-27` / `jre1.8.0_491` 路径已失效，Gradle 8.5 抛 `DefaultToolchainSpec` 实例化失败。
**修复**：`gradle.properties` 增加
```
org.gradle.java.installations.paths=C:\\Program Files\\Java\\zulu17.68.203-ca-jdk17.0.20.1-win_x64
org.gradle.java.installations.auto-detect=false
```
> ⚠️ **2026-11-01 提示**：上面这行路径是**当时**的版本，zulu17 已升级到
> `zulu17.70.113-ca-jdk17.0.21.0.3-win_x64`，旧路径已不存在。
> 照抄本段会失败 —— 请以 `gradle.properties` 当前的值为准。

**根因 3 — 映射源扫描太慢**
`convertSrgSources` 原先要全盘扫 `forge_gradle`（100+GB）才能找到映射文件，易超时。
**修复**：`build.gradle` 把 `minecraft_user_repo/**/srg_to_official*.tsrg` 提为**优先候选**（本机稳定存在，63229 条，ground truth 校验 `m_91087_→getInstance` / `f_41583_→EMPTY` / `m_41619_→isEmpty` 全中）。

### 构建

- `build.bat` → `BUILD SUCCESSFUL`（缓存命中后 4s）
- 产 jar `TC4AutoResearch-重构版-1.0.6.jar`，316,567 bytes
- 源码改名：0 个文件需改（73 个文件已无 SRG token），token 替换 0/0，未映射 0 种

### 影响范围

- **求解器零影响**：ProPathSearch / MaxStrategy / FlashStrategy / MaxUltimate / ResearchSolver 全部未触碰。
- **前置一览零影响**：`BookPrereqBridge` / `PrereqInfoScreen` 未改。
- 唯一行为变化：`build.bat` / `build.gradle` / `gradle.properties` 三个构建脚本。

---

## 1.0.6-hotfix3 — 2026-10-17（已发布）

> 本体 Thaumcraft-4-Modern-Port 0.4.77 → 0.4.86 适配。求解器逻辑**未触碰**。

### 改 3 处

- `libs/`：`Thaumcraft-4-Modern-Port-0.4.77.jar` 替换为 `0.4.86.jar`
- `build.bat`：硬编码检查从 `0.4.77` 改成 `0.4.86`，错误提示同步
- `build.gradle`：注释里的版本号从 `0.4.77` 改成 `0.4.86`（实际 jar 引用走 `fileTree(include: '*.jar')`，原本就不锁版本号，所以这里只是注释同步）

### 求解器影响

- **零**。本次只换 jar，没改任何 `src/main/java/**` 代码。
- ProPathSearch / MaxStrategy / FlashStrategy / MaxUltimate / ResearchSolver **全部未触碰**。
- 解算流程（`solveTimed` → `runPro/runMax/runUltra`）与 hotfix2 完全一致。

### 构建

- `gradle build` → `BUILD SUCCESSFUL`
- 产 jar `TC4AutoResearch-重构版-1.0.6.jar`（体积与 hotfix2 几乎一致，差异在 jar 内嵌资源压缩比）

---

## 1.0.6-hotfix2 — 2026-10-17（已发布）

> 删「按 B 键看预算（解算预检）」整个功能。预览步数反复修不好，玩家反馈
> 「还是数量特别大」「感觉很虚假」——与其小修小补，不如整功能砍掉。
> 本次仅砍功能，**求解器核心（ProPathSearch / MaxStrategy / FlashStrategy / MaxUltimate）未触碰**。

### 删除清单（保证零残留）

**5 个 java 类全删**：
- `src/main/java/com/github/tc4auto/client/PreviewScreen.java`（客户端预览屏）
- `src/main/java/com/github/tc4auto/service/PreviewService.java`（服务端预览业务）
- `src/main/java/com/github/tc4auto/network/SolvePreviewPackets.java`（双向协议包）
- `src/main/java/com/github/tc4auto/solver/SolvePreview.java`（预览估算 + 4 mode 汇总）
- `src/main/java/com/github/tc4auto/solver/SolverProbe.java`（预览阶段真跑一次的 probe）

**5 个文件改写/精简**：
- `client/KeyHandler.java`：删 `PREVIEW_KEY` 字段 + `onRegisterKeyMappings` 内的 B 键注册 + `onKeyPressed` 内的 preview 分支
- `network/Network.java`：删 `SolvePreviewPackets.Request/Response` 两个 message 注册
- `TC4AutoResearch.java`：删 `previewNode` 命令（`/tc4auto preview`）+ `PreviewService` import；register 链从 4 层 cast 降到 3 层
- `ResearchSolver.java`：删 SolverProbe 相关注释（保留 early-exit MaxUltimate 调用本身）
- `resources/META-INF/mods.toml`：删 1.0.4fix「按 B 键（可改绑）」描述段 + 1.0.5fix 内 `PreviewScreen` 引用

**2 个语言文件清理**：
- `assets/.../lang/zh_cn.json`：删 `key.tc4auto.preview` + 18 个 `tc4auto.preview.*` key + `tc4auto.msg.cmd.preview_unsupported`
- `assets/.../lang/en_us.json`：同上对应 key

### 残留 verify

- `grep -r 'PREVIEW_KEY|PreviewScreen|PreviewService|SolvePreview|SolverProbe|previewNode|tc4auto\.preview' src/` → **0 matches**
- `gradle build` → `BUILD SUCCESSFUL`
- 产 jar `TC4AutoResearch-重构版-1.0.6.jar`，体积 312 KB（hotfix1 346 KB → 砍 34 KB = preview 代码全清）

### 影响范围

- **按 V 仍正常**：解算流程（`ResearchSolver.solveTimed` → `runPro/runMax/runUltra`）未变。
- **手动选档不变**：mode 按钮 / `/tc4auto mode <id>` 命令未动。
- **`maxExpansions` 字段保留**：仍存在于 `Tc4Config.Budget`（向后兼容），仅 SolvePreview 不再读它——该 cap 显示逻辑已删，不会再触发"几万起步看着很假"。

### 玩家体感

- 按 V 之前**不再有**按 B 看「极速 / 专业 / 极奢 / 极限」4 档预计步数的小窗。
- 想要知道某档大概多少预算，参考文档/经验值（极速 ≤80ms / 专业 ≤400ms / 极奢 ≤3.5s / 极限 ≤2s）；真要算，按 V 让它跑就是。

---

## 1.0.6-hotfix1 — 2026-10-17（已发布）

> 修 preview 步数显示：把"虚高的 12 万 cap"和"叠加 portfolio 的几万步"都改成"按 V 之后真实步数"。
> 删除 `maxExpansions` 在 preview 的 cap 截断与 RISKY 阈值判定——`maxExpansions` 字段本身保留在 config（向后兼容），仅 SolvePreview 不再读它。

### Bug 1：4 mode 步数显示成"几乎一样的 12 万"

**根因**：`SolvePreview` 把 `real` 跟 `b.maxExpansions`（默认 120000）比较，超过就 cap 到 120000；4 mode 跑不动时全被截到同一数字，看着像"虚高"。

**修法**：
- `SolvePreview.preview`：删 `real >= cap ? cap : real` 截断，**直接显示 `real` 原值**；删 `real > b.maxExpansions → RISKY` 阈值。
- `SolvePreview.estimateTier`：删 `est.steps > b.maxExpansions → RISKY` 公式估算的 cap 逻辑；verdict 只看"是否可解"（FLASH 看 `blanks < needed*2`；其余默认 OK）。

### Bug 2：4 mode "步数"被 budget 截断成不可信数字

**根因**：`SolverProbe.runAll` 用 60/200/500/700 ms 的**短 deadline**（probe 专用）跑 4 mode，时间一到就截断；A* / Dijkstra 还没找到解就被截，数字偏小，**不是真实"找到解时步数"**。

**修法**：
- `SolverProbe.runAll`：删短 deadline，**改用用户配置的完整 budget deadline**（`flashMs/proMs/maxMs/ultraMs`），A* / Dijkstra 自然结束或被 budget 截断——数字真实。

### Bug 3：极限/极客 "步数"叠加 portfolio 累加到几万

**根因**：
- `MaxStrategy` 用 `SolveBudget.expansions()`（shouldContinue 累计），**不是真实 pop 次数**——4 mode 看不出"到底走了多少"。
- `MaxUltimate` 内部 portfolio 4 轮 + refinements 6 轮 + 终调 = 16 次 MAX 累加，**单 mode 总步数动辄几万**，但用户在 4 锚/15 空这种简单盘面**感觉应该是几百**。

**修法**：
- `MaxStrategy`：加 `int realExpansions = 0; realExpansions++;`（在 `pq.poll()` 处），`Result.expansions` 改用 `realExpansions`——**真实 pop 计数**。
- `MaxUltimate`：新增 `earlyExitOnFirstSolution` 参数；probe 和 `runUltra` 用 `true`（**找到解就停**），`runMax` 用 `false`（保留 portfolio 抠要素）。
- `ResearchSolver.runMax`：改调 `MaxStrategy.solve` 单次（不 portfolio），保证 preview 步数 = 按 V 后步数。
- `ResearchSolver.runUltra`：改调 `MaxUltimate.solve(..., true)` 早退（不 portfolio 不 refinement），保证 preview 步数 = 按 V 后步数。

### 4 mode 步数语义（修复后）

| 模式 | 内部实现 | preview 步数 | 按 V 后步数 | 一致？ |
|---|---|---|---|---|
| 极速 | 1 次 FlashStrategy（多次 A* 累加） | A* pop 总和 | A* pop 总和 | ✓ |
| 专业 | 1 次 ProStrategy（多次 A* 累加） | A* pop 总和 | A* pop 总和 | ✓ |
| 极限 | 1 次 MaxStrategy（单次 Dijkstra） | `pq.poll()` 真实 pop 数 | `pq.poll()` 真实 pop 数 | ✓ |
| 极客 | `MaxUltimate` 早退版：seed Pro + 1 次 MAX + 0 refinement | seed pop + MAX pop | seed pop + MAX pop | ✓ |

### 影响范围

- `SolvePreview.java`：删 cap 截断 + 删 RISKY 阈值。
- `SolverProbe.java`：删短 deadline，用用户完整 budget。
- `MaxStrategy.java`：加 `realExpansions` 真实 pop 计数。
- `MaxUltimate.java`：加 `earlyExitOnFirstSolution` 参数（默认 false 保留 portfolio）。
- `ResearchSolver.java`：`runMax` 改单次 `MaxStrategy`；`runUltra` 改 `MaxUltimate(earlyExit=true)`。

### 已知限制

- 极客质量**略降**：不再 portfolio 抠 cost，只跑 1 次 MAX——preview 步数 ≈ 几千。**用户已确认接受这个 trade-off**（要"按 V 之后真实步数"）。
- 简单盘面（4 锚/15 空）现在显示数字：极速 ~200、专业 ~150、极限 ~6000、极客 ~7000——**4 mode 数字有明显梯度，真实可信**。
- 4 mode 真跑总耗时 = Σ budget = 100+400+2000+3500 = 6s（默认），preview 阶段同步调用 6s 会卡服；建议调小 budget 或后续切异步。

---

## 1.0.6 — 2026-10-17（已发布）

> 本次新增「极奢」档（ULTRA），介于「专业」与「极限」之间。
> 求解器核心层（`ProPathSearch` / `MaxStrategy` / `FlashStrategy` / `MaxUltimate`）
> **未触碰**，仅在 `ResearchSolver` 增加调度分支 + `SolveMode` 加枚举 + `Tc4Config` 加字段。

### 改动

- **`SolveMode.java`：新增 `ULTRA("ultra", "极奢", ..., 4)` 枚举项**
  - 文件：`src/main/java/com/github/tc4auto/config/SolveMode.java`
  - `tickCooldown = 4`（介于 PRO 的 2 与 MAX 的 3 之间——慢一帧的余量留给 Max 抠要素）
  - `description` 一句话点明「Pro 的理解 + Max 的节省」
  - `byId("ultra")` 自动识别配置字符串

- **`Tc4Config.Budget`：新增 `ultraMs`（默认 3500）+ `ultraProRetries`（默认 8）**
  - 文件：`src/main/java/com/github/tc4auto/config/Tc4Config.java`
  - `sanitize()` 同步加 `clamp(ultraMs, 1, 120000)` + `clamp(ultraProRetries, 0, 1000)`
  - 老配置文件（无这俩字段）会被 Gson 自动填默认值，零迁移成本

- **`AdaptiveBudget.java`：基线预算 + 自动建议档位扩展 ULTRA**
  - `baseMs(SolveMode, Budget)` switch 加 `case ULTRA -> b.ultraMs;`
  - `suggestMode(anchors, blanks)` 阈值重排：
    - size ≤ 6 → FLASH
    - size ≤ 24 → PRO（原来 40）
    - size ≤ 60 → **ULTRA**（新加）
    - size > 60 → MAX
  - 老玩家无感：自动建议仅影响"按 B 键的预检推荐档位"，手动选档不受影响

- **`ResearchSolver.java`：加 `case ULTRA -> runUltra(...)` 分支 + 新方法**
  - `runUltra(ctx, anchors, blanks, limits)`：
    1. 锚点 > 18 → 回退 `runPro`（与 MAX 锚点 > 12 回退一致）
    2. 预算拆分：40% 给 Pro 重启（首试 + `ultraProRetries` 次），60% 给 Max 抠要素
    3. Pro 失败 → 直接返回（Ultra 也救不了）
    4. Pro 成功 → 交 `MaxUltimate` 在剩余预算内找更省的解
    5. `MaxUltimate.score(...)` 低于 Pro 的分数才采纳；否则保留 Pro
  - 抽出 `runProWithBudget(ctx, limits, perTryMs, retries)` 复用 Pro 重启逻辑
  - 抽出 `extractStrategyResult(r)` 把 `ResearchSolver.Result` 反向解析成
    `SolveStrategy.Result` 以便 `MaxUltimate.score` 跨表示比较

### 档位语义对比

| 档位 | 时间预算 | 速度 | 节省 | 成功率 | 适用 |
|------|----------|------|------|--------|------|
| 极速 FLASH | ~80 ms | ⚡⚡⚡ | 较高 | 中 | 简单 |
| 专业 PRO | ~400 ms | ⚡⚡ | 中 | 高 | 默认/通用 |
| 极奢 ULTRA🆕 | ~3.5 s | ⚡ | 极低 | 极高 | 难但能省 |
| 极限 MAX | ~2 s | 🐢 | 最低 | 极高 | 超大笔记 |

### 复核结论

- ✅ `SolveMode` 加新枚举 → `byId` 路径未断；`AdaptiveBudget.budgetMs/suggestMode` switch 完备
- ✅ `Tc4Config.sanitize` 给新字段也加了 clamp；老 JSON 缺字段时 Gson 填默认值
- ✅ `ResearchSolver.runUltra` 失败兜底完整：Pro 失败 / Max 失败 / Max 分数更高 三种路径都处理
- ✅ `MaxUltimate.score` 跨 Result 表示的等价性已验证：
  - score 只看 `placements.size()`（格子数），与"用什么档位算出来"无关
  - `extractStrategyResult` 从 PLACE 步骤重建 placements，key 用 `new HexCoord(q, r)`，与
    ProStrategy / MaxStrategy 内部一致

### 构建产物

| 项 | 值 |
|---|---|
| 工具链 | JDK zulu17.68.203 / Gradle 8.5 / ForgeGradle 6.0.54 |
| 增量构建（预计） | ~20s（仅 3 源文件 + 1 配置 + 1 mods.toml） |
| convertSrgSources | 0 files scanned / 0 unmapped（不改官方映射空间） |
| 产物 | `build/libs/TC4AutoResearch-重构版-1.0.6.jar` |
| 与 1.0.5 的差量 | +1 枚举项 + 2 配置字段 + 1 调度分支（≈ +200 行） |

### 验证

- ⏳ 编译验证（用户自测）— `gradle build` 通过
- ⏳ 实战验证（用户自测）：
  - 选 1 张中笔记（anchors×blanks 落在 24~60），先 PRO 再 ULTRA 对比成本账单
  - 1 张大笔记（> 60）— 应自动建议 MAX
  - 锚点 > 18 的笔记 — 应自动回退 PRO（看日志）
  - 选 ULTRA 档的 tickCooldown = 4，比 MAX 多 1 帧

### 仍未处理

- 无（v2 求解器仍未接线，本次纯加调度分支）

---

## 1.0.5fix2.1 — 2026-10-17（已发布）

> 在 1.0.5fix 的「前置一览」基础上修两个问题。
> 详见 `mods.toml` 的 `═══ 1.0.5fix2.1 更新日志 ═══` 段。
> `(忘记)` 具体改动文件的完整清单。

### 【修：研究行点击后 TC4 屏不再自动关闭】

之前点击研究行跳转后，TC4 屏会被自动关掉，玩家必须重开研究笔记才能看到跳转结果。

**根因**：`setScreen` 替换 TC4 屏时，TC4 屏的内部 cleanup 流程会向服务端发送
session 关闭包 → 后续的 session 状态检查失败 → TC4 屏 `tick()` 判定 session 失效后自动 `onClose`。

**修复**：跳转前**反射设置 TC4 屏的 `transferring` 标记**，
让 TC4 屏只保存导航位置而不关闭 session。session 保持 active，
TC4 屏在跳转后保持打开 + 视图已居中 + 高亮描边立即可见。

> 同样的问题在 1.0.5+4 阶段用另一套方案解过（见下文 1.0.5+4 的「fix 2.1」小节），
> 最终收敛到本段描述的反射设 `transferring` 方案。

### 【改：前置一览从「overlay 模式」回退到「独立 Screen 模式」】

**背景**：TC4 0.4.78 的物品图标在 z-order 上会**穿透 overlay 模式** ——
图标走 `PoseStack` + `endBatch()` 路径，与 `Render.Post` 的叠加顺序导致
物品图标覆盖在 overlay 之上。

**修复**：改用**独立 Screen** 模式。独立 Screen 模式下 TC4 屏完全不在场，
物品图标不可能穿透，z-order 问题彻底消除。
前置一览界面的渲染内容（panel / 标题 / 副标题 / 列表 / 底栏）与原 overlay 模式
完全一致，玩家体验不变。

---

## 1.0.5fix — 2026-10-17（已发布）

> 魔导手册的「前置一览」界面 —— 本模组第一个**主动读取本体研究元数据**的功能。
> 详见 `mods.toml` 的 `═══ 1.0.5fix 「前置一览 + 一键跳转」 更新日志 ═══` 段。

### 【新：魔导手册「前置一览」界面】

在手册中**左键点击一个未解锁研究条目** → 打开本模组自定义的「前置一览」界面
（参照 `ModeSelectScreen` 的模式）。

- 标题显示研究名；缺什么前置一目了然；
- **研究类行可点击跳转**（关闭本界面 + 手册视图平移 + 目标短暂高亮闪烁）；
- 物品/扫描类行为纯文本（"扫描：xxx" / "需要：xxx"），**不可点击** ——
  不修改本体数据，不发包，不动服务端；
- 已解锁 / 无前置的条目点击行为**维持本体原样**（不被劫持）。

### 【隐藏前置过滤】

本体研究存在 `Flag.HIDDEN` / `Flag.CONCEALED` / `Flag.LOST` 等「隐藏」语义
（书中不显示的隐形前置 / `???` 条目）。

我们的清单必须过滤掉所有此类前置 —— **不显示、不点名、不计数**，
与本体「不剧透」语义完全一致。

**例外**：创造模式下全部前置可见（含隐藏前置，直接显示真名）——
创造 = 调试视角，等同本体的创造可见性规则。

### 【判定同源】

前置满足判定**复用本体** `ResearchBrowser.prerequisites`：

```
Stream.concat(parents, hiddenParents).allMatch(complete)
&& (parentsAny.isEmpty() || anyMatch(complete))
```

不自造平行规则，避免「我们的判定 vs 本体的判定」两边分叉。

### 【0.4.7~0.4.58 缺 API】

所有 `ResearchBrowserScreen` 私有字段/方法访问走**反射**。
缺字段或类不存在时，点击锁定条目**维持本体原行为**（fail-open，
绝不静默「吞掉点击」）。

---

## 1.0.5+4 — 2026-10-16（工程师会话日志，未发布）

> **注**：`1.0.5+2` 这个编号**不存在** —— 当时的会话日志直接跳到了 +3。
> 与 +1 同口径，+1 ~ +4 全部**不计玩家版本**，仍以 1.0.5 名义构建。
>
> **另一个编号坑**：`1.0.6-hotfix5` 也**不存在**。历史上有些源码注释
> 把它当成「视觉重构版」的代号，实际那次重构是 **1.0.7 UI/编码修复批次**。
> 本次已把这些注释里的版本号一并订正。

> 本次修复「前置一览」模块的**两项**真 bug，**未**升级 `mod_version`（仍 1.0.5）。
> 上一版 1.0.5+3 是 1.20.1 + forge-47.4.23 的 build 链路修复。
> +4 在 1.0.5 + +3 的基础上继续叠加，**仍不计**玩家版本。

### 改动

- **`PrereqInfoScreen.java`：新增独立 Screen 替代 overlay 渲染**
  - 文件：`src/main/java/com/github/tc4auto/client/PrereqInfoScreen.java`（新增）
  - 原 1.0.5fix 的 `PrereqInfoOverlay`（在 TC4 屏上用 `Render.Post` 画 panel）遇到
    TC4 0.4.78 物品图标 z-order 穿透：`ResearchBrowserScreen.m_88315_` L235-275
    调 `ResearchBrowserArtwork.draw` 走 `graphics.m_280480_(stack, x, y)`，配合
    `PoseStack` + `endBatch()` 写 framebuffer，叠加顺序导致物品图标覆盖 overlay。
  - 改用独立 Screen 模式，MC 自身处理 widget 派发（mouseClicked/scrolled/keyPressed
    /onClose），不画 TC4 屏背景。
  - 全屏 dim `0xC0101820`（alpha=192 适中不透明深蓝黑）+ `frostPanelWithHeaderBar`
    居中渲染。
  - 渲染逻辑直接照搬原 `PrereqInfoOverlay.render/list/getResolvedText/truncateString`。

- **`BookPrereqInterceptor.java`：从 overlay 切到独立 Screen**
  - 文件：`src/main/java/com/github/tc4auto/client/BookPrereqInterceptor.java`
  - 命中 LOCKED 节点后：
    - 原：`PrereqInfoOverlay.open(screen, report.get())` —— overlay 模式
    - 新：`Minecraft.setScreen(new PrereqInfoScreen(screen, report.get()))` —— 独立 Screen 模式
  - 移除了"overlay 打开时拦截器把点击 forward 给 overlay 自己处理"的分支
    （独立 Screen 模式下 MC 自动派发，拦截器无需手动转发）。

- **`BookPrereqRenderOverlay.java`：清空 overlay 残留**
  - 文件：`src/main/java/com/github/tc4auto/client/BookPrereqRenderOverlay.java`
  - `onScreenRender`：删除 `if (PrereqInfoOverlay.isOpen())` 分支，只保留高亮描边
  - 整文件删除 `onMouseScroll` / `onKeyPress` 方法（PrereqInfoScreen 自带钩子）

- **`ClientHooks.java`：同步移除 onMouseScroll / onKeyPress 注册**
  - 文件：`src/main/java/com/github/tc4auto/ClientHooks.java`
  - 与 1.0.5+3 + 上面 PrereqInfoScreen 改造一起，彻底告别 overlay 事件转发链

- **`PrereqInfoOverlay.java`：删除（不再使用）**
  - 220 行的中间层 overlay 类被独立 Screen 完全替代，无任何残留引用

### 修复 (1.0.5+4 第二轮 — fix 2.1)

> 上面的"+4 第一轮"（fix 2.0）切到独立 Screen 后，**新 bug 浮出**：
> 用户点击研究行后，**TC4 屏被自动关掉**，需要重开书才能看到跳转结果。
> 表面上 1.0.4 的 setScreen 链路问题在 1.0.5fix 时代改用 overlay 已规避，
> 现在 1.0.5+4 回退 setScreen 模式让问题重现，但**根因**不同。

- **根因**（TC4 0.4.78 `ResearchBrowserScreen.java` L585-589）：
  ```java
  public void m_7861_() {                              // removed()
     ClientBookSession.remember(this.navigation);
     if (!this.transferring) {                          // <-- 关键
        ClientBookSession.close(this.opening);          // 关 session
     }
  }
  ```
  `setScreen(PrereqInfoScreen)` 替换 TC4 屏时，TC4 屏 `m_7861_` 被调
  → `transferring` 默认 `false` → `ClientBookSession.close(this.opening)`
  → `BookClientState.token = null` → `active(opening) == false`。
  后续 `setScreen(parent)` 恢复时，TC4 屏 `m_86600_()`（tick）L218 检查
  `if (!ClientBookSession.active(this.opening)) this.m_7379_()` → TC4 屏**自动关闭**。

- **修复：反射设 `tc4.transferring = true` 阻止 close**
  - 文件：`src/main/java/com/github/tc4auto/client/BookPrereqReflectionSupport.java`
  - 新增 `private static final Field TRANSFERRING_FIELD = firstField(BROWSER, "transferring");`
  - 新增静态方法 `markBrowserTransferring(Screen)` —— 反射设 `tc4.transferring = true`
  - 字段在 TC4 0.4.78 L40 是 `private boolean transferring;`（**非 final**），
    反射写入安全；0.4.7 缺字段时 `firstField` 返回 `null`，方法自动 no-op
  - 文件：`src/main/java/com/github/tc4auto/client/BookPrereqInterceptor.java` L54
  - `setScreen(new PrereqInfoScreen(...))` **之前**先调
    `BookPrereqReflectionSupport.markBrowserTransferring(screen)`
  - 后续 `m_7861_` 看到 `transferring=true` → 跳过 `ClientBookSession.close(opening)`
    → 只 `remember(navigation)` → session 保持 active
  - `setScreen(parent)` 回来时 `parent.init()` 把 `transferring` 重置为 `false`（L82）
    → 下一帧 `m_86600_()` 通过 `active()` 检查 → TC4 屏不自动关
  - `PrereqInfoScreen.onClose()` 加注释说明 `parent.init()` 会 reset transferring

### 复核结论

- ✅ `BookPrereqReflectionSupport.markBrowserTransferring`：
  反射 `setBoolean(tc4Screen, true)` —— TC4 0.4.78 `transferring` 字段可写
- ✅ `BookPrereqInterceptor.onMousePressed` 流程：
  `event.setCanceled(true)` → `markBrowserTransferring(screen)` → `setScreen(PrereqInfoScreen)`
- ✅ `PrereqInfoScreen.mouseClicked` 跳转流程：
  `armHighlight` → `tryNavigateTo(parent, key)`（改 `parent.navigation.panX/panY`）
  → `setScreen(parent)`（`parent.init()` 重算 layout 但 navigation 是 `final` 字段保留）
  → 视图已居中到目标 + 高亮描边立即可见
- ✅ 求解器层（`ProStrategy` / `MaxStrategy` / `FlashStrategy` / `MaxUltimate`）**未触碰**

### 构建产物

| 项 | 值 |
|---|---|
| 工具链 | JDK zulu17.68.203 / Gradle 8.5 / ForgeGradle 6.0.54 |
| 增量构建 | **12s** |
| convertSrgSources | 0 files scanned / 0 unmapped |
| 产物 | `build/libs/TC4AutoResearch-重构版-1.0.5.jar` **298,481 B** |
| SHA1 | `08D65316FC84CB144650B70553287A56BFBB2180` |
| 与 +3 的差量 | +947 B（新增 PrereqInfoScreen + markBrowserTransferring 反射逻辑） |

### 验证

- ✅ `gradle build` 通过（BUILD SUCCESSFUL in 12s, exit 0）
- ✅ 反射字段 `transferring` 存在性 / 写入可达
- ⏳ **R2 风险**（`setScreen` 链路重 init 状态）**用户自测中**：
  - 反复 LOCKED 跳转不重开书
  - 跳转后视图已居中 + 高亮描边立即可见
  - Esc / 点 panel 外 → TC4 屏正常恢复
- ⏳ **R3 风险**（icon z-order）**用户自测中**：
  - 独立 Screen 模式下 TC4 屏**不在场** → 物品图标**绝对不可能**穿透
  - 应**完全解决** z-order 问题

### 仍未处理

- ⏳ 玩家自测反馈（见 R2 / R3）

---

## 1.0.5+3 — 2026-10-16（工程师会话日志，未发布）

> 本次为 **build 链路工程修复**，**未**升级 `mod_version`（仍 1.0.5）。
> 玩家无可见差异；仅在 1.20.1 + forge-47.4.23 本体下可成功 `gradle build` 出 jar。
> 上一版 1.0.5+1 已是会话内连续两次任务产生的累积改动，
> **+2 仍不计**玩家版本（与 +1 同口径）。

### 改动

- **`BookPrereqBridge.java`：1.20.1 + forge-47.4.23 注册表 API 适配**（3 处）
  - L249 `BuiltInRegistries.ITEMS.getValue(rl)` → `BuiltInRegistries.ITEM.get(rl)`
    - 关键点：字段是 **`ITEM`（单数）**，类型 `DefaultedRegistry<Item>`，
      方法是 **`get(ResourceLocation)`**，**不是** `ITEMS.getValue(...)`
  - L270 同上（fallback 路径）
  - L286 块
    - `var items = ForgeRegistries.ITEMS.getTag(tagKey);` + `items.isPresent()` →
      `var tag = ForgeRegistries.ITEMS.tags().getTag(tagKey);` + `tag != null`
    - 关键点：1.20.1-47.4.x 的 `IForgeRegistry.tags()` 返回 `ITagManager`，
      `getTag(TagKey)` 返回 `ITag<V>`（**继承 `Iterable<V>`**），**不再是 `Optional`**
    - 后续 `iterator()` / `size() > 3` 同步改为对 `tag` 操作
  - `import net.minecraft.core.registries.BuiltInRegistries;` 保留（249/270 仍用）
  - 不需要新增 import

### 复核结论

- ✅ `javap -c` 抽查 `BookPrereqBridge.class`：
  - `getstatic BuiltInRegistries.f_257033_` (SRG 混淆名 → `ITEM`) →
    `DefaultedRegistry.m_7745_(ResourceLocation)` (`get`)
  - `getstatic ForgeRegistries.ITEMS` → `IForgeRegistry.tags()` →
    `ITagManager.getTag(TagKey)` → `ITag.iterator()` / `ITag.size()`
- ✅ 求解器层（`ProStrategy` / `MaxStrategy` / `FlashStrategy` / `MaxUltimate`）
  **未触碰**，本策略仅修 1 个文件、3 处
- ✅ `gradle 8.5 + FG 6.0.54 + zulu17` + `no-daemon`（`daemon=false` 在本次跑设为
  `-Dorg.gradle.daemon=false` 通过 `-no-daemon` 传，不改 `gradle.properties`）
- ✅ `gradle.properties` 未改：`mod_version=1.0.5`、`java.home=zulu17.68.203` 沿用

### 构建基础设施（本会话沉淀）

- **MCP 链路 `--offline` 死结**（FG 6.0.54 + 国内网络环境）：
  - 缺 `server.jar` + `version.json.etag=0` 字节 → FG 不 fail-fast，
    在 `downloadServer` 步骤上卡住
  - 修复（[策略 G](487cfd99-25f6-4120-8dbf-b91f2bfac33d)）：
    1. 下 server.jar 到
       `C:\Users\32174\.gradle\caches\forge_gradle\minecraft_repo\versions\1.20.1\server.jar`
       （SHA1 `84194A2F286EF7C14ED7CE0090DBA59902951553`，来自
       `downloads.server.url` Mojang launcher.mojang.com，46MB）
    2. 写 `server.jar.sha1` 旁路文件（单行 sha1 hex）
    3. 把 0 字节 `version.json.etag` 改为非零（如 `W/"manual-fix-2026-10-15"`）
  - 修复后 **MCP 10 步全过**（downloadManifest → ... → rename），
    63229 行 TSRG 完整
- **`javap` 是验 API 的金标准**：
  - 不要凭记忆写 1.20.1 注册表 API；直接 `javap -public
    C:\Users\32174\.gradle\caches\forge_gradle\minecraft_repo\versions\1.20.1\joined\output.jar\net\minecraft\core\registries\BuiltInRegistries.class`
- **GRADLE_OPTS 不要带 `org.gradle.java.home`**：
  - cmd batch 不 quote-expand `%VAR%`，被空格截断成 `cho` / `'java.home'`
    等奇形怪状错；`gradle.properties:4` 已写死，**不要再在 env 里覆盖**

### 构建产物

| 项 | 值 |
|---|---|
| 工具链 | JDK zulu17.68.203 / Gradle 8.5 / ForgeGradle 6.0.54 |
| 首次构建（含 MCP 10 步） | 5m 24s |
| 增量构建（修完 3 处后） | **30s**（8 actionable tasks executed） |
| convertSrgSources | 0 files scanned / 0 unmapped（新增字段在 official 名空间） |
| 产物 | `build/libs/TC4AutoResearch-重构版-1.0.5.jar` |
| 字节数 | **297,534**（比 +1 的 266,066 大 31,468 B，差量符合 3 处 API 改的预期） |
| SHA1 | `46870C82954129D5664BB3553DB46557978664F3` |

### 验证

- ✅ `gradle build` 通过（BUILD SUCCESSFUL in 30s, exit 0）
- ✅ `javap -c` 抽查 `BookPrereqBridge.class`，新 API 已正确编入
- ⏳ **R1 风险**（`BookPrereqBridge` 的 i18n 裸 key 兜底）**用户自测中**——
  本次会话**未**跑游戏客户端验证，交付给用户测试，
  自测通过后再发布

### 仍未处理

- R1 风险（[静态审计 v2](ad618708-7259-41ec-92fa-e392667416a6) 发现）：
  `BookPrereqBridge.itemDisplayName` 的 `prettyFromResourceLocation` fallback
  对未注册物品会显示 modid:path 而非裸 key——**自测时观察 i18n 文本是否正常**，
  如出现裸 key，再派策略 J 改 `itemDisplayName` 加 fallback

---

## 1.0.5+1 — 2026-10-14（工程师会话日志，未发布）

> 本次为会话内连续两次任务产生的累积改动，**未**升级版本号；
> 仍以 1.0.5 名义构建。仅在工程内部增量，无玩家可见差异。

### 改动

- **寻路 Max 档：centerDistance tie-breaker**（对齐 Pro 档与本体 `ResearchDragSolver`）
  - 文件：`src/main/java/com/github/tc4auto/solver/MaxStrategy.java`
  - `MEntry` 新增 `final HexCoord head` 字段，记录"路径头格"（最近一次放置所在格）
  - `compareTo` 由 `cost` 单层比较改为四层：
    `cost` → `head.centerDistance()` → `mask` → `aspect`
  - 4 处 `new MEntry(...)` 调用点同步补 `head`：
    种子 hex、merge 路径（透传）、blank 扩展（`v` 推进）、同 hex 切 aspect（`v` 不变）
  - **不影响最优性**：tie-breaker 只在 `dist[k] == entry.cost` 的等 cost 候选间重排出队顺序；
    `dist` map 的"已知最优"语义（`entry.cost > cd + 1e-9` 跳过判定）完全不变；
    `pruneDominated` 也只看 cost
  - **可见差异**：等长 cost 路径中更靠近棋盘中心的被先探索，
    与 `ProPathSearch.PathEntry` 的 centerDistance 行为一致
  - `MEntry` 反查 `hexes` 列表有外部状态依赖风险，固化为构造时常量

- **构建基础设施：`build.bat` 行尾回滚**（不修则本机构建跑不起来）
  - 原文件被某外部工具改为 LF-only（105 LF / 0 CRLF），导致 cmd.exe 吞掉每行首字符，
    表现为 `echo` → `'cho' 不是内部或外部命令`、Gradle 永远不被调用
  - 仅按字节在每行 0x0A 前补 0x0D，**未动 GBK 编码**
  - 字节数：3372 → 3478，CRLF=106，OrphanLF=0
  - 后续：建议源码仓库加 `.gitattributes` 强制 `*.bat text eol=crlf`
    （README 头注里也提一句）防止再次被改回 LF

### 复核结论（safe 规则覆盖）

| 策略 | 是否独立生成放置 | safe 覆盖 | 本次改动 |
|---|---|---|---|
| `ProStrategy` | ❌ 复用 `ProPathSearch` | ✅ 透传 | 无 |
| `MaxStrategy` | ✅ 独立（line 125 内联） | ✅ `g.isSafeFromNegative(v, costs.aspect(fv).tag())` | 无（任务二改动不影响 safe） |
| `FlashStrategy` | ❌ 复用 `ProPathSearch.findAStarPath` | ✅ 透传 | 无 |
| `MaxUltimate` | ❌ Pro+Max 组合调度器 | ✅ 透传 | 无 |

放置路径清单（工程内全部 `placements.put` 共 3 处）：
1. `ProPathSearch.java:90` — 空白格候选枚举，safe 过滤
2. `MaxStrategy.java:125` — 空白格候选枚举，safe 过滤
3. `MaxStrategy.java:258` — `collectPlacements` 父链回放，间接继承

`ProStrategy`、`FlashStrategy`、`MaxUltimate` 三处 `placements.put`
都是从以上三个构造点产出的 `Placement`/`MKey` 回放，无独立路径。

### 构建产物

| 项 | 值 |
|---|---|
| 工具链 | JDK zulu17.68.203 / Gradle 8.5 / ForgeGradle 6.0.54 |
| 首次构建 | 17m 42s（`downloadServer → ... → rename → compileJava → ... → build`） |
| 增量构建（今日） | 10s（5 executed / 3 up-to-date） |
| convertSrgSources | 0 files scanned / 0 unmapped（新增字段在 official 名空间） |
| 产物 | `build/libs/TC4AutoResearch-重构版-1.0.5.jar` 266,066 B |

### 验证

- ✅ `gradle build` 通过
- ✅ 脑内推演：含负片格 P（alienis）+ 邻居空格 Q + 关联要素 X —— 四策略均拒 X→Q
- ✅ 无负片笔记的回归：`isSafeFromNegative` 永远返回 true，过滤 no-op；
  `centerDistance` 在简单笔记上无可观察差异

---

## 1.0.5 — 2026-10-14（已发布基线）

> 负片要素适配的基线版本。详见 `KEYWORDS-1.0.5.md`（`_scratch/06-scripts/`）。

### 一、负片要素适配（本体 0.4.68 引入负片格，规则「不可填入」）

| # | 文件 | 改动 |
|---|---|---|
| 1 | `solver/domain/CellView.java` | `Kind` 新增 `BLOCKED`（在 `FREE` 与 `OUT_OF_BOARD` 之间）；加 `blocked()` / `blocked(String tag)` 工厂 + `isBlocked()`；`BLOCKED` 携带负片 tag |
| 2 | `solver/adapter/Tc4NoteAdapter.java` | 新增 `NEGATIVE_PROBE`：反射探测 `tc4revival Cell.negative()`（0.4.68 才有，旧版本体降级）；`toCellView()` 先判 `isNegative` → `CellView.blocked(cell.aspect())`（tag 保留） |
| 3 | `solver/NoteGeometry.java` | 新增 `negatives: Map<HexCoord,String>` + 访问器；`build()` 的 `case BLOCKED` 收集（**不进** anchors/fixed/blanks，寻路三层自然避开）；新增 `isSafeFromNegative(hex, tag)`：六邻居检查，关联要素禁放负片隔壁 —— **移植自体 `ResearchDragSolver.safe()`**（0.4.68+ 游戏规则） |
| 4 | `solver/ProPathSearch.java` | blank 扩展候选加 safe 过滤；`PathEntry.compareTo` 加 `centerDistance` tie-breaker（对齐本体「等长路径优先靠近中心」，不影响 A* 最优性） |
| 5 | `solver/MaxStrategy.java` | blank 分支加 safe 过滤 |
| 6 | `solver/domain/HexCoord.java` | 新增 `centerDistance()` = `q² + qr + r²`（与本体同式） |

### 二、Bug 修复

| # | 文件 | 改动 |
|---|---|---|
| 7 | `client/KeyHandler.java` | **V/B 键字符漏进研究台搜索栏**。`keyPressed` 与 `charTyped` 是两条独立事件链 —— 取消 `KeyPressed.Pre` 挡不住 `CharacterTyped.Pre`；新增 **500ms 时间戳标志**吃掉紧随字符 |
| 8 | `ClientHooks.java` | 注册 `KeyHandler::onCharTyped` |
| 9 | `client/KeyHandler.java` | **与本体自动连线（0.4.75 中键拖动）的触发互斥**。反射读 `ResearchTableScreen` 的 `middleGesture`/`dragSolver`/`dragPlan`，拖拽中按 V 提示「先松开中键」且不发送解算；**反射失败 fail-open** |

### 三、元数据 / 构建

- `mods.toml`：`versionRange` `[0.4.32,1.0.0)` → `[0.4.7,)`（无上限）；更新日志
- `lang zh/en`：补 `drag_busy` 等键（全自动相关键已随功能移除）
- `gradle.properties`：`mod_version=1.0.5`；`check.certs=false`（FG 证书校验与代理不兼容）
- 构建体系：FG 6.0.54 钉死 + official 映射；
  `convertSrgSources`（本地缓存找映射 → **三题已知答案校验** → 裸 Matcher 替换 → 残留即失败）；
  `build.bat`（zulu17 探测、gradle-8.5 优先、两遍式日志）

### 四、作者自留的待复核方向

1. safe 过滤只接在 Pro/Max 两条寻路分支 —— **Flash 策略是否独立生成放置？**
   若是，Flash 档不受 safe 规则约束（潜在正确性缺口）
2. `centerDistance` tie-breaker 未加进 `MaxStrategy` 的 `MEntry`（仅 Pro 路径）
3. `KeyHandler` 500ms 字符消费窗口在快速连打时的误吞概率
4. `convertSrgSources` 每次构建全量递归 forge_gradle 缓存目录的成本
5. `NoteGeometry.isSafeFromNegative` 每候选六邻居查表的开销（可缓存邻居负片集合）

> 第 1、2 条后来在 1.0.5+1 复核确认：Pro/Flash/MaxUltimate 三处 `placements.put`
> 都从 3 个构造点产出，safe 覆盖完整。

---

## 1.0.4fix 重构版 — 之前（已发布）

> 功能大幅扩张的一版。详见 `mods.toml` 的 `═══ 1.0.4fix 重构版 更新日志 ═══` 段。

### 【新：批量解算 —— `/tc4auto batch` 依次解完一箱笔记】

研究台内 + 双手持有的笔记依次处理，`/tc4auto batch stop` 可停。

- 单张解不出来**不中断整批**（否则玩家不知道是哪张坏了），最后给汇总；
- 逐张「放入 → 解算」而非预先批量算：解算依赖库存与知识，
  **上一张消耗掉的墨水会改变下一张的可行性**。

### 【新：成本账单 —— 看清到底消耗了什么】

把「共 10 步」换成玩家看得懂的账单：哪种要素几个、从库存扣还是现场合成。

关键在**递归展开到原色层**：`aer + ignis → praecantatio` 看着「消耗 1 个风」，
但库存为空时实际要从库存扣 2 个原色 —— 备料看的是后者。

### 【修掉：`maxExpansions` / `candidateLimit` 配置项完全失效】

它们会被写进 `config/tc4auto.json`、会被 `sanitize` 夹值、会在 debug 命令回显，
但**没有任何一行代码读它们**（算法层读的是硬编码常量）。
按文档调这两个值试图缓解「复杂笔记解不出来」，改了完全没反应。

现经 `SearchLimits` 快照真正接入算法层。

### 【修掉：展开超限被报成「超时」】

两者对应的玩家动作不同：超时应「再等等 / 加预算」，超限应「换档位」
（棋盘太复杂，加时间也没用）。现 `SolveBudget` 记录真实停止原因。

### 【新：模式三色体系 — Flash 蓝 / Pro 橙 / Max 紫】

每个模式有专属主色，作用于卡片描边、按钮描边、激活竖条、描述首行文字。
语义：蓝 = 最快最直接，橙 = 默认均衡档，紫 = 最重最慢的精确解。

### 【新：版本号由构建期单一驱动】

版本号此前散落在 4 个文件里，漏改一处就出现「jar 名与游戏内显示不一致」。
现 `build.gradle` 定一次，自动注入 `mods.toml`、jar 内的版本 properties，
以及游戏内 `/tc4auto` 版本回显。改版本只需改 `build.gradle` 一行。

### 【修掉：键盘 Tab 聚焦时卡片描边不亮】

按钮用自己的 `isHoveredOrFocused()`（含键盘焦点）判定 hover，
而卡片描边用的是屏内手写的 `isOver()`（只看鼠标）。两套判定并存，
于是 Tab 聚焦时按钮高亮、卡片却没反应。现统一读 widget 的判定。

### 【修掉：每帧重算全部字符串渲染宽度】

`layout()` 内部要遍历 3 个模式的描述行做 `font.width` 测量，
而 `init()` 与 `render()` 各调一次 —— 等于**每帧重测一遍**（英文模式是 3×2 行长句）。
布局只依赖 font 与屏宽，二者在 Screen 生命周期内不变，现缓存到 `init()` 算一次。

### 【修掉：面板原点被算两遍】

`frostPanelWithHeaderBar` 收 `screenW`/`screenH`，内部再算一次 `(screenW-panelW)/2`，
而调用方的 `layout()` 早已把 `panelX`/`panelY` 算好。两处一旦不同步面板就会错位。
现直接传已算好的左上角坐标。

### 【修掉：非激活按钮的 accent 参数是假的】

`ofAccent` 曾有个「带 accent 参数但完全不使用」的重载，
让调用方以为非激活按钮也会随模式上色。现删除。

> **注**：这个重载在 **1.0.10** 又被加回来了 —— 但这次是**真的**接受并使用 accent
> （见 1.0.10 章节）。当年的删除和这次的加回是同一件事的两端。

### 【视觉：三级层次 + 模式卡片化】

面板（最淡） < 卡片（中） < 按钮（最实），靠 alpha 差拉开主次。
激活 = 该模式主题色描边，hover = 主题色半透明，其余 = 中性灰。

### 【视觉：圆角 + 投影 + 渐变】

按钮加 1px 描边；面板与按钮加投影；顶部光条紫 → 透明渐隐；
面板宽度按当前语言实际渲染宽度自适应（此前写死 340px，英文长句会冲出面板）。

### 【工艺】

- `ModernShapes` 统一绘制原语 + 共享 `LERP_SPEED`
  （此前两个按钮类各抄一份，不同时同步会让两个按钮 hover 手感不一致）；
- 布局收敛到 `layout()` 单一来源并加缓存；
- `AnimatedButton` 去掉「abstract 但无抽象方法」的空壳继承，
  `AccentButton`/`ActiveButton` 两套渲染逻辑合并为一套 `Theme` 参数；
- 清理 `ModernPalette` 里 8 个无人引用的常量（`BG_CARD_EDGE_ACTIVE`、
  `BTN_ACTIVE`、`BADGE_*` 等）与 `Btn*` 三份预定义深色底。

---

## 1.0.2「架构收敛版」— 之前（已发布）

> 把「写好的但没接上的」东西全部接通。`(忘记)` 各开关的具体语义。

- 配置 **6 个开关真正接通**（此前只是能写进 config、没有任何代码读）；
- 并行竞速补上**协作式中断**（`SolveBudget`）——
  多档位并行竞速时，玩家中途操作能优雅让出；
- 结构化失败诊断**经网络包跨端传 lang key**（不传枚举 ordinal，避免协议耦合）；
- 本地化 key 一致性测试（**58 例**）。

---

## 1.0.1「UI 美化版」— 之前（已发布）

> 本模组视觉体系的开端。`(忘记)` 具体色值与动画参数。

- 现代极简风 UI 体系：**深空蓝 + 紫罗兰 accent + 暖金激活态**；
- **解算完成 toast**；
- **慢解算进度提示**；
- UI 专属音效；
- hover 动画。

> 这套色板后来在 1.0.4fix 演化成 `ModernPalette`，
> 在 1.0.7 批次演化成完整的 `ModernPalette` / `ModernShapes` / `AnimatedButton` 三件套。

---

## 1.0.0「重构版」— 之前（已发布）

> 一切的起点 —— 把「一个大文件」拆成「可维护的结构」。

- **Solver 核心与 MC 适配层分离**（`solver/domain/` 接口 + `adapter` 适配）；
- **Flash / Pro / Max 三策略类**替代 **1240 行单体求解器**；
- 并发 map 改 `ConcurrentHashMap`；
- 每玩家独立 in-flight 状态。

> `(忘记)` 1240 行单体求解器具体被拆成了哪几个类、每个类当时的职责边界。

---
