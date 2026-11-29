# TC4AutoResearch 1.0.11 — 交付报告

**日期**: 2026-11-28  
**项目目录**: `D:\cursor\TC4AutoResearch`（已去掉版本号后缀）  
**版本**: `1.0.11`  
**产物**: `build\libs\TC4AutoResearch-重构版-1.0.11.jar`（453 KB）  
**状态**: ✅ **构建成功，6/6 自检全绿**

---

## 📋 **本轮完成的工作**

### 1️⃣ 项目目录统一命名

| | 之前 | 之后 |
|---|---|---|
| 目录名 | `TC4AutoResearch-1.0.5-project` | **`TC4AutoResearch`** |
| 依赖 jar | `Thaumcraft-4-Modern-Port-0.4.107.jar` | **`[TC4Continuation]Thaumcraft-4.3.1.jar`** |
| 版本号 | `1.0.10` | **`1.0.11`** |

> 目录改名时 Windows 报「另一个进程正在使用此文件」，
> 换成 `cmd /c ren` 才成功 —— PowerShell 的 `Rename-Item` 在有进程
> 持有目录句柄时会失败，`cmd` 的 `ren` 更宽容。

---

### 2️⃣ 🔧 修掉的真 bug

#### 🔴 BUG A：解算缓存的 LRU 淘汰方向反了

**位置**：`service/ResultCache.java` → `PlayerCache.trimTo(int)`

```java
// ❌ 之前：从头部删
var it = this.map.entrySet().iterator();
while (it.hasNext() && ...) {
    toRemove.add(it.next().getKey());
}
```

缓存用的是 **access-order**（访问顺序）的 `LinkedHashMap` ——
**最久未用的在尾部，最近访问的在头部**。

原代码从**头部**开始删 → **删掉的恰恰是命中率最高的那一项**。
后果：同一张笔记被反复重算，白烧 CPU。

**修复**：先按迭代顺序收集全部 key，再**倒序**从尾部开始删。

> ⚠️ 修复时踩到的两个 Java 坑（已写进代码注释）：
> - `map.descendingMap()` 按的是 **key 倒序**，和访问顺序无关 —— 不能用；
> - `entrySet().descendingIterator()` **不存在** —— `Set` 接口没这个方法
>   （只有 `NavigableSet` 才有），编译期直接「找不到符号」。

#### 🟡 BUG B：调整求解线程数时旧线程池没关干净

**位置**：`service/SolveScheduler.java` → `retunePool(int)`

只调了 `shutdown()`（停止收新任务），**没等已提交的任务跑完**。
解算中途调线程数，旧池里的任务会被强行打断。

**修复**：`shutdown()` → `awaitTermination(10s)` → 超时 `shutdownNow()`，
中断时恢复中断标志。

#### 🟡 BUG C：`ResourceLocation(String)` 已废弃

改用 `ResourceLocation.fromNamespaceAndPath("tc4auto", "main")`。

---

### 3️⃣ 🛠️ 构建链修复（这轮最大的坑）

**症状**：JDK 17 从 `Program Files/Java/zulu17.*` 迁到
`Program Files/Zulu/zulu-17` 后，**每次构建都在 bootstrap 阶段就死**：

```
Value 'C:\Program Files\Java\zulu17.70.113-...' given for
org.gradle.java.home Gradle property is invalid
```

**三层原因**（缺一层都修不好）：

1. `build.bat` 写死了旧路径 → 改成**依次搜索多个常见安装位置**
2. `gradle.properties` 写死了旧路径 → 同步更新
3. ⚠️ **`GRADLE_USER_HOME` 下还有一份 `gradle.properties`** 也写死了旧路径
   —— Gradle 启动器 JVM **在读工程文件之前**就校验这个属性，
   所以只改工程里那份**根本不够**

**另外两个坑**：

- **Gradle daemon 会缓存** `gradle.properties` 里的 `java.home` ——
  换了 JDK 路径后旧 daemon 一直用失效路径。
  现在 `build.bat` 构建前先 `gradle --stop`。
- **往 `build.bat` 里加中文注释会把脚本跑飞** —— cmd.exe 按 ANSI/GBK
  解析，UTF-8 的中文字节被当成命令。表现是一堆
  `'s' is not recognized as an internal or external command`。
  脚本头部本就写着「must stay pure ASCII with CRLF」，
  已把全部非 ASCII 字节清掉并统一成 CRLF。

**依赖 jar 检查**也放宽了：原来硬检查 `libs\Thaumcraft-4-Modern-Port-0.4.107.jar`，
上游改名后直接报错 → 改成「`libs\` 下有 `*.jar` 就行」。

---

### 4️⃣ 🎯 新功能：**魔导手册研究解锁门禁**

> 这是本轮的核心设计决定。

#### 问题

以前本模组是「**装了就能用**」的工具：打开研究台按 V，笔记就解了。
它**完全绕过了整个泰阿玛拉斯特的研究流程** ——
不需要研究研究台、不需要研究笔记、不需要研究任何东西。
对想走完整流程的玩家来说，这等于跳过了游戏的核心玩法。

#### 做法

把「**使用本模组**」本身变成一项**需要先研究出来的能力**。

| 维度 | 取值 | 理由 |
|---|---|---|
| 默认门禁条目 | `REVIVAL_RESEARCH_ASSISTANCE` | 本体自带的「研究辅助」研究，语义上就是「获得研究辅助能力」，与本模组做的事完全对应 |
| 语义 | **任一满足即解锁** | 支持多条候选，适配不同整合包 |
| 判定位置 | **服务端** | 解算状态、玩家身份、研究进度全部只在服务端权威 |
| 拦截时机 | 「确认在研究台前」之后、「解析笔记」之前 | 不让玩家对着空气弹「请先研究 X」 |
| 知识未同步时 | **保守拦截** | 宁可多按一次 V，也不误放行；且不会永久卡死 |

#### 实现

```
service/ResearchGate.java   门面：读配置 + 查 PlayerKnowledge.researchMarkers()
service/GateDecision.java   纯逻辑判据（不依赖 Minecraft，可脱离游戏测试）
client/GateCheck.java       自检真值表（8 种情形）
config/Tc4Config.GateConfig 配置块 researchGate
```

配套：
- 新失败码 `SolveFailure.Code.RESEARCH_NOT_UNLOCKED`（与「算法解不出来」区分）
- 新命令 `/tc4auto gate` —— 随时查自己的解锁状态
- 新提示 `tc4auto.msg.gate.research_not_unlocked_named` ——
  **直接把「还差哪条研究」写进消息**，玩家不用去翻手册目录猜

#### 配置（`config/tc4auto.json`）

```json
{
  "researchGate": {
    "requireAny": ["REVIVAL_RESEARCH_ASSISTANCE"],
    "allowWhenEmpty": true,
    "allowReadOnly": true
  }
}
```

`requireAny` 清空 = 关闭门禁（所有玩家直接可用）。

---

### 5️⃣ ✅ 新增自检

新增 `gradle selfCheckGate` —— 真值表覆盖 8 种情形：

1. 空清单 + `allowWhenEmpty=true` → 放行
2. 空清单 + `allowWhenEmpty=false` → 拦截
3. 精确命中 → 放行
4. 只完成别的条目 → 拦截
5. 多条清单「任一满足」→ 放行
6. `missing` 只列出未完成的条目
7. 空白 key 不被当成已完成（否则门禁会被空条目绕过）
8. 状态为 `null` → 保守拦截

> 这个判据写错的后果**比不设门禁更糟** —— 玩家研究完了还被拦，看起来像 bug。

---

## 🧪 **验证结果**

```
[SelfCheck] PASS — all checks green
[FloatingPanelCheck] PASS — all checks green
[IndependenceCheck] PASS — mod no longer depends on the 1.7.10 legacy mod
[ContinuousCheck] PASS - all checks green
[ModeColorCheck] PASS - all checks green
[GateCheck] PASS - all checks green
BUILD SUCCESSFUL
```

**语言文件一致性**：zh_cn / en_us 各 **213 个 key**，集合完全一致 ✅  
**jar 内版本**：`version=1.0.11` / `mods.toml version="1.0.11"` ✅  
**编译告警**：**0 个**（原先有 3 个：1 个废弃 API + 2 个 varargs 类型不准）✅

---

## 📄 **新增/更新的文档**

| 文件 | 内容 |
|---|---|
| `CHANGELOG.md` | 新增 1.0.11 完整章节（设计表 + bug 分析 + 踩坑记录） |
| `src/main/resources/META-INF/mods.toml` | 更新日志顶部段（玩家视角） |
| `CODE-REVIEW-2026-11-28.md` | TC4 API 兼容性深度审查 |
| `BUG-REPORT-2026-11-28.md` | bug 清单与修复 |
| `COMPREHENSIVE-BUG-REPORT-2026-11-28.md` | 综合报告 |

---

## 🔮 **下一步可以加的功能（策划）**

基于现在的架构，我看到几个方向：

### A. 🏆 **解算轨迹回放（Trace Replay）**
现在解算完只给「步数 / 消耗 / 耗时」，玩家看不到**系统是怎么想的**。
已有 `recordTrace` 配置项但没接完。接上之后可以：
- 在研究台上**动画回放**摆要素的过程
- 标出「这一步为什么走这里」（启发式评分）
- 对比不同档位的解法差异

**价值**：把黑盒变白盒。这是最能建立信任的功能。

### B. 📊 **解算历史与统计**
玩家侧的解算档案：成功率、平均步数、最常用档位、最难解的笔记类型。
配一个 `/tc4auto stats` 命令 + 一个可视化面板。

### C. 🔮 **「一键研究」—— 批量完成魔导手册研究**
如果本体有可调用的 research API，可以提供一个「把某条研究及其前置全部标记完成」
的辅助命令（带权限等级，管理员专用）。
这和门禁功能是天然搭配 —— 门禁给了你一个「必须研究」的钩子。

### D. 🎯 **解算目标选择器**
现在按 V 解的是「台子上这张笔记」。可以扩展成：
- 「解这张笔记，但只求连通，不求省料」（快速模式）
- 「解这张笔记，用最省料的方式」（质量模式）
- 明确区分「成功率优先 / 质量优先」而不是现在的四档硬切

### E. ⚙️ **档位自适应（真正的智能推荐）**
现在推荐档位是**基于锚点数**的静态规则。可以改成：
- 先跑极速档试探 → 失败再逐档升级（**渐进式**而不是一次选定）
- 或者跑两个档位的**竞速**（`parallelRace` 已经存在，但只在同档位间用）

---

## ✅ **结论**

- ✅ 项目目录已统一为无版本号名称
- ✅ 版本号更新至 `1.0.11`
- ✅ 修掉 3 个 bug（含 1 个严重的 LRU 方向错误）
- ✅ 构建链从「彻底不能用」修到「一行命令跑通」
- ✅ 6 个自检全绿，0 编译告警
- ✅ 产出 `TC4AutoResearch-重构版-1.0.11.jar`（453 KB）
- ✅ 核心新功能「魔导手册研究解锁门禁」已实现并带自检
