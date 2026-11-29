package com.github.tc4auto.config;

import com.github.tc4auto.AutoResearchService;
import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.service.SolveScheduler;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraftforge.fml.loading.FMLPaths;

public final class Tc4Config {
   private static final String FILE = "config/tc4auto.json";
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static volatile Tc4Config instance = new Tc4Config();
   @SerializedName("budget")
   public Tc4Config.Budget budget = new Tc4Config.Budget();
   @SerializedName("concurrency")
   public Tc4Config.Concurrency concurrency = new Tc4Config.Concurrency();
   @SerializedName("cache")
   public Tc4Config.Cache cache = new Tc4Config.Cache();
   @SerializedName("execution")
   public Tc4Config.Execution execution = new Tc4Config.Execution();
   @SerializedName("diagnostics")
   public Tc4Config.Diagnostics diagnostics = new Tc4Config.Diagnostics();
   /**
    * 1.0.8：服务端默认档位。
    *
    * <p>客户端按 V 发包时会带自己的档位（见 {@code RequestAutoSolvePacket}），
    * 服务端这份只是<b>兜底</b>：命令 {@code /tc4auto} 和批量解算用服务端档位。
    * 之前它只活在 static 字段里，重启即丢。</p>
    */
   @SerializedName("serverMode")
   public String serverMode = SolveMode.DEFAULT.id();

   /**
    * 1.0.11：服务端默认的解算目标。
    *
    * <p>与 {@link #serverMode} 同理：客户端按 V 发包时会带自己的目标，
    * 服务端这份只是<b>兜底</b>（命令 {@code /tc4auto} 和批量解算用服务端目标）。</p>
    */
   @SerializedName("serverGoal")
   public String serverGoal = SolveGoal.DEFAULT.id();

   /**
    * 1.0.11：魔导手册研究解锁门禁。
    *
    * <p>见 {@link com.github.tc4auto.service.ResearchGate} 的说明。
    * 默认要求玩家在魔导手册里研究完「研究辅助」。</p>
    */
   @SerializedName("researchGate")
   public Tc4Config.GateConfig researchGate = new Tc4Config.GateConfig();

   /**
    * 1.0.11：读取门禁条目清单。
    *
    * <p>不直接暴露字段链（{@code get().researchGate.requiredAny}），
    * 而是走一个访问方法 —— 这样调用方拿到的类型是 {@code List<String>}，
    * 不依赖外部对配置内部结构的了解。</p>
    */
   public java.util.List<String> gateRequiredAny() {
      return this.researchGate == null ? null : this.researchGate.requireAny;
   }

   /** 1.0.11：门禁清单为空时是否放行。 */
   public boolean gateAllowWhenEmpty() {
      return this.researchGate == null || this.researchGate.allowWhenEmpty;
   }

   private Tc4Config() {
   }

   public static Tc4Config get() {
      return instance;
   }

   private static Path path() {
      return FMLPaths.CONFIGDIR.get().resolve("config/tc4auto.json");
   }

   public static void load() {
      instance = read();
      // 1.0.8：把服务端默认档位恢复到运行时状态。
      applyServerMode(instance);
   }

   /**
    * 1.0.8：把配置里的服务端档位应用到运行时。
    *
    * <p>之前 {@code TC4AutoResearch.mode} 是纯 static 字段，只在
    * {@code /tc4auto mode xxx} 命令里被改，重启就回到默认值。
    * 现在它由配置文件持久化。</p>
    *
    * <p>1.0.11：目标（goal）同理。</p>
    */
   public static void applyServerMode(Tc4Config cfg) {
      if (cfg != null) {
         TC4AutoResearch.mode(SolveMode.byId(cfg.serverMode));
         TC4AutoResearch.goal(SolveGoal.byId(cfg.serverGoal));
      }
   }

   /** 1.0.8：切换服务端档位并立刻落盘。 */
   public static void setServerMode(SolveMode mode) {
      SolveMode m = mode == null ? SolveMode.DEFAULT : mode;
      instance.serverMode = m.id();
      TC4AutoResearch.mode(m);
      save();
   }

   /** 1.0.11：切换服务端解算目标并立刻落盘。 */
   public static void setServerGoal(SolveGoal goal) {
      SolveGoal g = goal == null ? SolveGoal.DEFAULT : goal;
      instance.serverGoal = g.id();
      TC4AutoResearch.goal(g);
      save();
   }

   public static Tc4Config read() {
      Path p = path();
      if (!Files.isRegularFile(p)) {
         TC4AutoResearch.LOGGER.info("[TC4Auto] 未找到配置文件，使用默认值（首次运行会自动生成）");
         Tc4Config fresh = new Tc4Config();
         writeTemplate(fresh);
         return fresh;
      }

      try {
         String json = Files.readString(p, StandardCharsets.UTF_8);
         Tc4Config cfg = (Tc4Config)GSON.fromJson(json, Tc4Config.class);
         if (cfg == null) {
            TC4AutoResearch.LOGGER.warn("[TC4Auto] 配置文件为空或格式错误，使用默认值");
            return new Tc4Config();
         } else {
            fillMissing(cfg);
            cfg.sanitize();
            TC4AutoResearch.LOGGER.info("[TC4Auto] 配置已加载：{}", p);
            return cfg;
         }
      } catch (IOException | RuntimeException e) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 读取配置失败（{}），使用默认值：{}", p, e.toString());
         return new Tc4Config();
      }
   }

   public static boolean reload() {
      Tc4Config before = instance;
      Tc4Config fresh = readStrict();
      if (fresh == null) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 配置重载失败，继续沿用上一份配置");
         return false;
      } else {
         instance = fresh;
         applyRuntimeHooks(before, fresh);
         // 1.0.8：重载后同步服务端档位。
         applyServerMode(fresh);
         return true;
      }
   }

   private static Tc4Config readStrict() {
      Path p = path();
      if (!Files.isRegularFile(p)) {
         writeTemplate(new Tc4Config());
         return new Tc4Config();
      }

      try {
         String json = Files.readString(p, StandardCharsets.UTF_8);
         Tc4Config cfg = (Tc4Config)GSON.fromJson(json, Tc4Config.class);
         if (cfg == null) {
            return null;
         }

         fillMissing(cfg);
         cfg.sanitize();
         return cfg;
      } catch (IOException | RuntimeException e) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 读取配置失败：{}", e.toString());
         return null;
      }
   }

   private static void fillMissing(Tc4Config cfg) {
      if (cfg.budget == null) {
         cfg.budget = new Tc4Config.Budget();
      }

      if (cfg.concurrency == null) {
         cfg.concurrency = new Tc4Config.Concurrency();
      }

      if (cfg.cache == null) {
         cfg.cache = new Tc4Config.Cache();
      }

      if (cfg.execution == null) {
         cfg.execution = new Tc4Config.Execution();
      }

      if (cfg.diagnostics == null) {
         cfg.diagnostics = new Tc4Config.Diagnostics();
      }

      // 1.0.11：新增配置块也要兜底（旧配置文件里没有这个 key）。
      if (cfg.researchGate == null) {
         cfg.researchGate = new Tc4Config.GateConfig();
      }
   }

   private static void applyRuntimeHooks(Tc4Config before, Tc4Config after) {
      int threads = after.concurrency.solverThreads;
      if (before == null || before.concurrency.solverThreads != threads) {
         SolveScheduler.retunePool(threads);
      }

      int cap = after.cacheCapacity();
      if (before == null || before.cacheCapacity() != cap) {
         AutoResearchService.applyCacheCapacity(cap);
      }
   }

   private void sanitize() {
      this.budget.flashMs = clamp(this.budget.flashMs, 1, 60000);
      this.budget.proMs = clamp(this.budget.proMs, 1, 60000);
      this.budget.maxMs = clamp(this.budget.maxMs, 1, 120000);
      this.budget.ultraMs = clamp(this.budget.ultraMs, 1, 120000);
      this.budget.ultraProRetries = clamp(this.budget.ultraProRetries, 0, 1000);
      this.budget.proRetries = clamp(this.budget.proRetries, 0, 10000);
      this.budget.maxExpansions = clamp(this.budget.maxExpansions, 1000, 100000000);
      this.budget.candidateLimit = clamp(this.budget.candidateLimit, 1, 4096);
      this.budget.adaptiveScaleMin = clamp(this.budget.adaptiveScaleMin, 0.05, 10.0);
      this.budget.adaptiveScaleMax = clamp(this.budget.adaptiveScaleMax, this.budget.adaptiveScaleMin, 20.0);
      this.concurrency.solverThreads = clamp(this.concurrency.solverThreads, 0, 64);
      this.cache.entriesPerPlayer = clamp(this.cache.entriesPerPlayer, 1, 256);
      this.execution.progressAfterSec = clamp(this.execution.progressAfterSec, 0, 3600);
      this.execution.maxRetriesPerStep = clamp(this.execution.maxRetriesPerStep, 0, 100);
      // 1.0.8：未知档位 id → 归一到默认档，手改配置写错不会炸。
      this.serverMode = SolveMode.byId(this.serverMode).id();
      // 1.0.11：未知目标 id → 归一到默认目标。
      this.serverGoal = SolveGoal.byId(this.serverGoal).id();
   }

   private static int clamp(int v, int lo, int hi) {
      return Math.max(lo, Math.min(hi, v));
   }

   private static double clamp(double v, double lo, double hi) {
      return Math.max(lo, Math.min(hi, v));
   }

   private static void writeTemplate(Tc4Config cfg) {
      Path p = path();

      try {
         Files.createDirectories(p.getParent());
         writeAtomic(p, GSON.toJson(cfg));
         TC4AutoResearch.LOGGER.info("[TC4Auto] 已生成默认配置：{}", p);
      } catch (IOException e) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 无法写入默认配置（不影响功能）", e);
      }
   }

   public static boolean save() {
      try {
         Path p = path();
         Files.createDirectories(p.getParent());
         writeAtomic(p, GSON.toJson(instance));
         return true;
      } catch (IOException e) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 写入配置失败", e);
         return false;
      }
   }

   private static void writeAtomic(Path target, String content) throws IOException {
      Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
      Files.writeString(tmp, content, StandardCharsets.UTF_8);

      try {
         Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException e) {
         Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
      }
   }

   public int cacheCapacity() {
      return this.cache.entriesPerPlayer;
   }

   public boolean cacheEnabled() {
      return this.cache.enabled;
   }

   @Override
   public String toString() {
      return GSON.toJson(this);
   }

   public static final class Budget {
      @SerializedName("flashMs")
      public int flashMs = 80;
      @SerializedName("proMs")
      public int proMs = 400;
      @SerializedName("maxMs")
      public int maxMs = 3000;
      // ULTRA 是最强档：四阶段策略链需要足够预算才能跑完全部阶段。
      @SerializedName("ultraMs")
      public int ultraMs = 8000;
      @SerializedName("ultraProRetries")
      public int ultraProRetries = 24;
      @SerializedName("proRetries")
      public int proRetries = 60;
      @SerializedName("maxExpansions")
      public int maxExpansions = 120000;
      @SerializedName("candidateLimit")
      public int candidateLimit = 16;
      @SerializedName("adaptiveBudget")
      public boolean adaptiveBudget = true;
      @SerializedName("adaptiveScaleMax")
      public double adaptiveScaleMax = 2.0;
      @SerializedName("adaptiveScaleMin")
      public double adaptiveScaleMin = 0.5;
   }

   public static final class Cache {
      @SerializedName("entriesPerPlayer")
      public int entriesPerPlayer = 8;
      @SerializedName("enabled")
      public boolean enabled = true;
   }

   public static final class Concurrency {
      @SerializedName("parallelRace")
      public boolean parallelRace = true;
      @SerializedName("solverThreads")
      public int solverThreads = 0;
   }

   public static final class Diagnostics {
      @SerializedName("verboseFailure")
      public boolean verboseFailure = true;
   }

   public static final class Execution {
      @SerializedName("progressAfterSec")
      public int progressAfterSec = 1;
      @SerializedName("maxRetriesPerStep")
      public int maxRetriesPerStep = 2;
      @SerializedName("recordTrace")
      public boolean recordTrace = false;
   }

   /**
    * 1.0.11：研究门禁配置。
    *
    * <p><b>requireAny</b> —— 「任一满足即解锁」的条目清单。默认是
    * {@code ["REVIVAL_RESEARCH_ASSISTANCE"]}（TC4Continuation 的「研究辅助」）。
    * 把它清空 = 关闭门禁（所有玩家都能直接用模组）。</p>
    *
    * <p><b>allowWhenEmpty</b> —— 当 requireAny 解析后为空时是否放行。
    * 默认 true（关闭门禁）。</p>
    *
    * <p>注意类名叫 {@code GateConfig} 而不是 {@code ResearchGate} ——
    * 后者会和 {@link com.github.tc4auto.service.ResearchGate} 重名，
    * 在 {@code Tc4Config} 内部引用时 Java 会优先解析到内部类，
    * 导致「找不到符号」这类很难懂的编译错误。</p>
    */
   public static final class GateConfig {
      /**
       * 「任一满足即解锁」的研究条目 key 清单。
       *
       * <p>默认：本模组自己的「自动研究装置」
       * （{@code TC4AUTO_AUTOMATIC_RESEARCH}，complexity 5，双前置，
       * 要素消耗是本体最贵研究的两倍多 —— 详见
       * {@link com.github.tc4auto.service.ResearchGate} 的说明）。</p>
       */
      @SerializedName("requireAny")
      public java.util.List<String> requireAny =
         new java.util.ArrayList<>(java.util.List.of("TC4AUTO_AUTOMATIC_RESEARCH"));

      /** requireAny 为空时是否放行（true = 关闭门禁）。 */
      @SerializedName("allowWhenEmpty")
      public boolean allowWhenEmpty = true;

      /** 门禁未通过时是否仍允许「只读」功能（预览 / 建议卡）。 */
      @SerializedName("allowReadOnly")
      public boolean allowReadOnly = true;
   }
}
