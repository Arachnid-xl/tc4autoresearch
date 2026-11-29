# TC4AutoResearch 项目配置

> 依据 [Mod 开发通用初始仓库](https://github.com/) 的 `Docs/PROJECT-CONFIG.md` 规范填写。
> **"默认"是起点，不是已安装、已验证或已获准发布的事实。**
> 用户明确的新要求优先；修改政策时同步对应专题。

## 身份与技术

| 项 | 取值 | 说明 |
|---|---|---|
| 项目名称 | TC4AutoResearch 重构版 | |
| modid | `tc4auto` | |
| 包名 | `com.github.tc4auto` | |
| 工作类型 | **附属**（附属 Thaumcraft 4 Continuation） | 通过本体的 `research_catalog` / `research_pages` / `research_changes` 数据目录扩展研究树 |
| Minecraft | 1.20.1 | |
| 加载器 | Forge | 依赖范围 `[47.4.23,48)` |
| Java | 17 | 本机路径 `C:\Program Files\Zulu\zulu-17`（Zulu 17.0.21.1+2-LTS） |
| Gradle | 8.14 | 外部安装，非 Wrapper |
| 映射 | official（SRG → 正式名，源码自动改名） | 构建脚本 `convertSrgSources` 任务 |
| 必需依赖 | `thaumcraft` `[0.4.7,)` | TC4 Continuation 4.3.1 |
| 可选依赖 | 无 | 刻意保持零可选依赖 |
| 产品版本 | **1.0.11** | 单一驱动点：`gradle.properties` 的 `mod_version` |
| 已发布版本 | 1.0.10 | 1.0.11 为当前候选 |
| 网络协议版本 | `1.2.0` | `network/Network.java` 的 `PROTOCOL`；1.0.11 起与 1.0.10 不兼容 |
| 产品许可证 | MIT | `mods.toml` 顶层 |
| 第三方素材 | 研究图标 `assets/tc4auto/textures/misc/r_tc4auto_automatic_research.png` 为自制 | |
| 前置模组依赖 | **已解除**（1.0.9 起） | 不再需要 1.7.10 时代的旧版 TCAutoResearch |

## 版本规则

采用模板默认的 `w.x.y[.z]` 协议，**本项目实际只用三段 `w.x.y`**。

- 用户多次明确要求锁定 `1.0.11`，并明确说过"不要带字母"、"不要写成 1.0.9"。
- 因此：日常开发迭代也走三段，**版本号变更需要用户明确指令**。
- 单一驱动点：`gradle.properties` → `build.gradle` 注入 → `mods.toml` + `tc4auto-version.properties` + JAR 文件名。

## 代码与文档布局

本项目**不套用**模板的 `Code/<模块>/` 布局 —— 那是给新项目用的空白模板结构，
而本项目已有 104 个 Java 文件的既有结构。强行搬迁会打断构建脚本和用户的
本地化路径记忆，收益为负。

折中做法：

| 模板建议 | 本项目实际 | 理由 |
|---|---|---|
| `Code/<模块>/` | `src/` | 保留既有 Gradle 结构 |
| `Docs/Projects/<模块>/` | `Docs/`（新建） | 新增文档集中区 |
| `Tools/` | 项目根 `Tools/`（新建） | 引入认领工具时使用 |
| `Data/`（本机产物） | `build/`、`.gradle/`、`logs/` | 沿用既有；`.gitignore` 覆盖 |
| `References/`（只读参考） | `References/`（新建，按需） | 放 TC4 反编译产物等 |
| `Local/`（私密路径） | 不入库 | 本项目无账号/密钥 |

## 默认政策

| 政策 | 本项目取值 | 更改时同步 |
|---|---|---|
| 研究门禁 | 默认要求 `TC4AUTO_AUTOMATIC_RESEARCH`（本体 complexity 上限 3 内做到最贵） | `service/ResearchGate`、配置 `researchGate.requireAny` |
| 解算目标 | 默认 `BALANCED` | `config/SolveGoal` |
| 服务端权威 | 解算成本、结果、统计、门禁判定全在服务端 | — |
| 测试范围 | 7 个 Gradle 自检任务（单元级，纯逻辑，不需要 MC 运行时） | `build.gradle` |
| 客户端测试 | **未建立** | 见 `Docs/Projects/TC4AutoResearch/CURRENT.md` 的未测范围 |
| 发布 | 默认本地交付 | `build/libs/` |
| 版本号 | 需用户明确指令 | `gradle.properties` |

## 当前任务覆盖记录

| 任务 ID | 用户要求 | 替代的默认规则 | 状态 |
|---|---|---|---|
| `2026-11-29-crash-complexity` | 修复玩家报告的进游戏崩溃 | 无（按 BUG-POLICY 修崩溃） | 已修复并加回归自检 |
