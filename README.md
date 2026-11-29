TC4AutoResearch 1.0.11 · 一键构建工程
=====================================

> 本 README 是**上手入口**。当前状态、验证范围与未测项以
> [Docs/Projects/TC4AutoResearch/CURRENT.md](Docs/Projects/TC4AutoResearch/CURRENT.md) 为准。

一、构建步骤
------------
1. libs 目录已自带 `[TC4Continuation]Thaumcraft-4.3.1.jar`（本体前置）
   如编译报 curios/terrablender/jei 符号缺失，把对应 jar 也放进 libs
2. 双击运行 build.bat
   本机构建有 1.20.1-47.4.23 official 的完整 FG 缓存，FG 插件钉死 6.0.54
   与缓存同版——首次构建预计数分钟（下载官方映射文本 ~8MB + 自动改名 +
   编译 + reobf），之后增量构建 1 分钟内
3. 产物：build\libs\TC4AutoResearch-重构版-1.0.11.jar（已由 reobfJar 混淆为运行时名）

build.bat 只调用本机工具链、绝不修改：
  JDK    : C:\Program Files\Zulu\zulu-17（自动探测，另兼容 Java\zulu17* 等）
  Gradle : D:\cursor\mod-gradle\gradle-8.14（缺失时退到 gradle-8*）
  Cache  : D:\cursor\mod-gradle\gradle-home（共享，不在 gradle-* 目录里）

二、构建原理
------------
标准 ForgeGradle 6 + official 映射（1.20.1），与本体模组完全同一条流水线，
所有依赖源均已实测可达（Forge Maven / piston-data 官方源，国内网络可下）。

源码里的 MC 成员名是运行时名（m_/f_，反编译自旧 jar），official 环境是正式名。
构建时 convertSrgSources 任务自动下载官方映射文本（client.txt/server.txt，
piston 官方源 + BMCLAPI 镜像双源），把源码里的运行时名（m_/f_）机械替换为
正式名。该任务每次构建都强制执行（不依赖增量状态），转换后还会全量扫描
残留 token——只要有未映射的就地失败并列出清单，绝不带病编译。
改名产物由 reobfJar 在打包时混淆回运行时名，与游戏运行时完全一致。

三、自检即构建门禁（1.0.11 新增）
--------------------------------
9 个 selfCheck* 任务全部接入 jar 的 dependsOn —— **任一自检失败就不产出 JAR**：

    selfCheck             求解判据（NoteStats/ModeRecommender/AspectRouteAdvisor）
    selfCheckClient       客户端浮层面板几何
    selfCheckIndependence 不再依赖 1.7.10 旧版模组
    selfCheckContinuous   持续研究状态机
    selfCheckModeColors   档位主题色
    selfCheckGate         研究门禁判定
    selfCheckPacket       网络包编解码 + 旧版兼容
    selfCheckCatalog      研究目录 JSON 合法性（复刻本体 ResearchDefinition 校验）
    selfCheckDataContract 三个数据目录的字段契约（复刻本体 4 个解析器）

为什么要有它：1.0.11 之前玩家进游戏必崩（research_catalog 的 complexity 越界），
而当时所有自检都绿 —— 因为它们既不覆盖数据文件，也不会被构建触发。
现在这类错误会变成**构建失败**而不是玩家崩溃。

自检类位于 src/selfcheck/java（独立 source set），**不进发行 JAR**。

四、版本号修改
--------------
只改 gradle.properties 里的 mod_version 一处，
构建时自动注入 mods.toml 与 tc4auto-version.properties。

四·五、模式选择界面（1.0.10）
----------------------------
在「解算模式」界面里，鼠标移到某个档位时，<b>高亮显示该档位自己的主题色</b>：

    FLASH 蓝 · PRO 橙 · ULTRA 青 · MAX 紫

整张卡片（背景淡染 + 描边 + 左侧色条）一起变，不只是按钮变个色。

四·六、持续研究（1.0.9）
------------------------
在研究台界面里按 <b>Shift+V</b> 开启持续研究：

    你自己换笔记 → 模组检测到 → 自动起解 → 解完继续待命 → 等下一张

与批量解算（/tc4auto batch）的区别：
    批量 = 模组自己把笔记塞进研究台（玩家插不上手）
    持续 = 玩家换笔记，模组只管解（保留玩家的控制权）

关闭方式：再按一次 Shift+V，或直接关掉研究台。
也可用命令 /tc4auto continuous 切换（与按键共用同一个服务端状态）。

四·七、运行时依赖（1.0.9 起）
----------------------------
只需要 Thaumcraft 本体（TC4 Continuation 4.3.1）。
<b>不再需要 1.7.10 时代的旧版 TCAutoResearch</b> —— 那道门禁已拆掉，
它声明的资源依赖文件也已删除（否则本体会拦截标题界面）。
解算算法全部是我们自己的实现，只与本体交互。
若要确认没有意外加回依赖，跑 gradle selfCheckIndependence。

五、文档入口
------------
    Docs\PROJECT-CONFIG.md                    项目配置（技术栈、兼容边界、默认政策）
    Docs\Projects\TC4AutoResearch\CURRENT.md 当前状态、已验证与未测范围
    Docs\Projects\TC4AutoResearch\SPEC.md    功能规格
    Docs\Projects\TC4AutoResearch\BUGS.md    Bug 台账
    Docs\Projects\TC4AutoResearch\TEST-PLAN.md 测试计划与矩阵
    Docs\Projects\TC4AutoResearch\RELEASE-NOTES.md 发布说明
    Docs\Archive\                             历史报告归档

六、排障
--------
构建采用两遍式：第一遍直连控制台（FG 进度条正常显示）；
失败自动第二遍带 --info 写完整日志（build\logs\），
控制台自动打印最后 40 行，并先打印编译类路径清单（showDeps）。
脚本启动会自检 build.gradle 的 v14 版本标记，跑错旧工程会当场拒绝。

Q: 报错 Failed to validate certificate for host 'https://maven.minecraftforge.net/'
A: ForgeGradle 的 TLS 证书校验与你的 VPN/代理不兼容。gradle.properties 已内置
   systemProp.net.minecraftforge.gradle.check.certs=false 关闭该校验
   （国内构建 FG 的标准做法）。

Q: 游戏里报 IllegalArgumentException: Invalid research values
A: 研究数据的字段越界。跑 gradle selfCheckCatalog 与 selfCheckDataContract，
   两者会指出具体哪个字段不合法（并阻止构建）。
