package com.github.tc4auto;

import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.config.Tc4Config;
import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.SolveAdvicePacket;
import com.github.tc4auto.network.SolvePlanPacket;
import com.github.tc4auto.network.SolveTracePacket;
import com.github.tc4auto.network.SolverToastPacket;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.service.AdviceBuilder;
import com.github.tc4auto.service.BatchQueue;
import com.github.tc4auto.service.ContinuousMode;
import com.github.tc4auto.service.GateCheck;
import com.github.tc4auto.service.JobExecutor;
import com.github.tc4auto.service.ResultCache;
import com.github.tc4auto.service.SolveScheduler;
import com.github.tc4auto.service.SolveStats;
import com.github.tc4auto.service.TraceRecorder;
import com.github.tc4auto.solver.CostAnalyzer;
import com.github.tc4auto.solver.ModeRecommender;
import com.github.tc4auto.solver.PreFlightCheck;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import tc4revival.aspect.AspectCatalog;
import tc4revival.content.ResearchTableBlockEntity;
import tc4revival.content.ResearchTableMenu;
import tc4revival.research.PlayerKnowledge;
import tc4revival.research.ResearchNote;

public final class AutoResearchService {
   private static final ResultCache CACHE = new ResultCache();
   private static final SolveScheduler SCHEDULER = new SolveScheduler(CACHE);
   private static final JobExecutor EXECUTOR = new JobExecutor();
   private static final int COST_MAX_ITEMS = 6;

   private AutoResearchService() {
   }

   private static Tc4Config cfg() {
      return Tc4Config.get();
   }

   /**
    * 以服务端当前全局档位解算（命令 {@code /tc4auto} 走这条）。
    *
    * <p>1.0.8：这是<b>服务端权威</b>档位。客户端按 V 发包的路径请用
    * {@link #start(ServerPlayer, SolveMode)}，把客户端选的档位传进来。</p>
    */
   public static boolean start(ServerPlayer player) {
      return start(player, TC4AutoResearch.mode(), TC4AutoResearch.goal());
   }

   /**
    * 以指定档位 + 服务端当前目标解算。
    */
   public static boolean start(ServerPlayer player, SolveMode mode) {
      return start(player, mode, TC4AutoResearch.goal());
   }

   /**
    * 以指定档位 + 指定目标解算。
    *
    * <p>1.0.8 重大修复：档位由调用方显式传入，而不是在方法内部读
    * {@code TC4AutoResearch.mode()} 这个全局状态。联机时客户端选的档位
    * 必须能传到服务端，否则玩家选的档位永远不生效。</p>
    *
    * <p>1.0.11：目标（{@link SolveGoal}）同理，也是显式传入 ——
    * 联机时客户端选的目标必须能传到服务端。</p>
    *
    * @param mode 实际使用的档位；为 null 时回退到服务端默认档
    * @param goal 实际使用的解算目标；为 null 时回退到服务端默认目标
    */
   public static boolean start(ServerPlayer player, SolveMode mode, SolveGoal goal) {
      SolveMode effective = mode == null ? SolveMode.DEFAULT : mode;
      SolveGoal effectiveGoal = goal == null ? SolveGoal.DEFAULT : goal;
      GateCheck.Context ctx = GateCheck.validate(player);
      if (ctx == null) {
         // 1.0.8：门禁拒绝（没开研究台 / 笔记已完成 / 原版缺失等）也要通知批量队列。
         // 否则批量会停在这一张 —— 门禁失败同样不会 enqueue job。
         BatchQueue.onNoteDone(player, false);
         // 1.0.9：门禁拒绝也要通知持续研究 —— 这次尝试没成。
         // 失败不自动重试，玩家可以手动按 V 或换一张新笔记。
         ContinuousMode.onSolveFailed(player);
         return false;
      } else if (ctx.alreadyComplete()) {
         // 1.0.9：笔记已完成 —— 终态已到达，让持续研究能接下一张。
         ContinuousMode.onSolveFinished(player);
         return true;
      } else {
         UUID uuid = player.getUUID();
         GateCheck.revealUnknownAspects(player, ctx.data(), ctx.catalog(), ctx.note());
         if (SCHEDULER.isBusy(uuid)) {
            player.sendSystemMessage(Msg.solveInProgress());
            return true;
         } else {
            ResultCache.Key key = SolveScheduler.cacheKeyOf(ctx.note(), effective, effectiveGoal, ctx.catalog(), ctx.snap());
            ResearchSolver.Result cached = cfg().cacheEnabled() ? CACHE.get(uuid, key) : null;
            if (cached != null) {
               player.sendSystemMessage(Msg.solveReused(effective.shortName()));
               acceptResult(player, ctx.table(), cached, effective, effectiveGoal, -1L, ctx.note());
               return true;
            } else {
               player.sendSystemMessage(Msg.solveStarted(effective.shortName(), shortKey(ctx.note().key())));
               // 1.0.8：如果当前档位对这个棋盘明显不合适，提醒玩家换档。
               adviseOnMode(player, ctx, effective);
               // 1.0.8：新一轮解算开始 → 清掉上一轮遗留的预览与建议卡，
               // 否则旧面板会和这一轮的结果叠在一起。
               SolvePlanPacket.sendClearTo(player);
               SolveAdvicePacket.sendClearTo(player);
               // 1.0.11：新一轮解算 → 旧轨迹回放也要清掉。
               SolveTracePacket.sendClearTo(player);
               long startNs = System.nanoTime();
               AspectCatalog catalog = ctx.catalog();
               PlayerKnowledge snap = ctx.snap();
               ResearchNote note = ctx.note();
               ResearchTableBlockEntity table = ctx.table();
               SCHEDULER.schedule(
                  uuid, note, snap, catalog, effective, effectiveGoal,
                  result -> onSolveFinished(player, table, result, effective, effectiveGoal, startNs, note)
               );
               return true;
            }
         }
      }
   }

   private static void onSolveFinished(
      ServerPlayer player,
      ResearchTableBlockEntity table,
      ResearchSolver.Result result,
      SolveMode mode,
      SolveGoal goal,
      long startNs,
      ResearchNote note
   ) {
      if (!player.hasDisconnected()) {
         if (player.containerMenu instanceof ResearchTableMenu m && m.table() == table) {
            acceptResult(player, table, result, mode, goal, startNs, note);
         } else {
            // 1.0.8：解算期间玩家关掉了研究台 —— 批量队列必须知道这张没成，
            // 否则批量会永远停在这一张（没有 job 被 enqueue，也就没有终态回调）。
            BatchQueue.onNoteDone(player, false);
         }
      } else {
         BatchQueue.onNoteDone(player, false);
      }
   }

   private static void acceptResult(
      ServerPlayer player,
      ResearchTableBlockEntity table,
      ResearchSolver.Result result,
      SolveMode mode,
      SolveGoal goal,
      long startNs,
      ResearchNote note
   ) {
      long elapsedMs = startNs < 0L ? 0L : (System.nanoTime() - startNs) / 1000000L;

      if (!result.success()) {
         player.sendSystemMessage(Msg.solveFailed(result.failure()));
         SolverToastPacket.failure(Msg.toastFailure(result.failure()), result.diagnosis()).sendTo(player);
         // 1.0.8：失败时弹「解题建议卡」—— 明确告诉玩家缺什么、怎么补。
         sendAdvice(player, result);
         // 1.0.8：记录失败原因（批量队列结束时按原因分类汇总）。
         recordFailureReason(player, result);
         // 1.0.8：解算失败（例如要素不足、预算耗尽）也要通知批量队列，
         // 否则批量会卡在这一张 —— 失败时不会 enqueue job，因此没有别的终态来源。
         BatchQueue.onNoteDone(player, false);
         // 1.0.9：持续研究 —— 这次解算失败。
         // 失败不自动重试（避免无限重试烧 CPU），玩家可手动按 V 或换新笔记。
         ContinuousMode.onSolveFailed(player);
         // 1.0.9：持续研究开着时，额外提示玩家「这张不会自动重试」——
         // 否则玩家会一直等下去，以为模组卡住了。
         if (ContinuousMode.isActive(player)) {
            player.sendSystemMessage(Msg.translatable("tc4auto.msg.cont.failed_no_retry"));
         }

         // 1.0.11：失败也要计入统计 —— 只记成功的话，
         // 「成功率」这个指标就永远看不到失败的样本。
         recordStats(player, result, mode, goal, elapsedMs, note, 0, 0);
      } else {
         List<ResearchSolver.Step> steps = result.steps();
         JobExecutor.revealUsedAspects(player, steps);
         EXECUTOR.enqueue(player, table, steps);
         int placeCount = (int)steps.stream().filter(s -> s.type() == ResearchSolver.Type.PLACE).count();
         int combineCount = steps.size() - placeCount;
         player.sendSystemMessage(Msg.solveSucceeded(String.valueOf(elapsedMs), placeCount, combineCount, steps.size()));
         SolverToastPacket.success(Msg.toastSuccess(String.valueOf(elapsedMs), steps.size())).sendTo(player);
         reportCost(player, result.bill());
         // 1.0.8：把「打算怎么摆」发给客户端，用于渲染预览叠加层。
         sendPlanPreview(player, steps, result.bill(), placeCount, combineCount, elapsedMs);
         // 1.0.11：把解算轨迹发给客户端，用于「解算轨迹回放」。
         sendTrace(player, steps, placeCount, elapsedMs, result.anchors());
         // 1.0.11：计入解算统计。
         recordStats(player, result, mode, goal, elapsedMs, note, placeCount, combineCount);
         TC4AutoResearch.LOGGER.info("[TC4Auto] 笔记解算完成 mode={} goal={} 用时 {}ms 放置={} 合成={} 共={}", mode, goal, elapsedMs, placeCount, combineCount, steps.size());
      }
   }

   /**
    * 1.0.11：记录一次解算统计（功能 B）。
    *
    * <p>整段包在 try/catch 里 —— 统计失败绝不能影响解算结果的交付。</p>
    */
   private static void recordStats(
      ServerPlayer player,
      ResearchSolver.Result result,
      SolveMode mode,
      SolveGoal goal,
      long elapsedMs,
      ResearchNote note,
      int placeCount,
      int combineCount
   ) {
      try {
         SolveStats.record(
            new SolveStats.Entry(
               player == null ? "?" : player.getGameProfile().getName(),
               note == null ? "?" : note.key(),
               mode == null ? "?" : mode.id(),
               goal == null ? "?" : goal.id(),
               result != null && result.success(),
               elapsedMs,
               placeCount,
               combineCount,
               result != null && result.failure() != null ? result.failure().describe() : null
            )
         );
      } catch (Throwable t) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 记录解算统计失败（不影响解算）", t);
      }
   }

   /**
    * 1.0.11：发送解算轨迹（功能 A）—— 让客户端能逐步回放解算过程。
    *
    * <p>轨迹由 {@link TraceRecorder} 从最终摆法反推出来
    * （零侵入 —— 不改动求解器热路径）。</p>
    */
   private static void sendTrace(
      ServerPlayer player, List<ResearchSolver.Step> steps, int placeCount, long elapsedMs, List<HexCoord> anchors
   ) {
      try {
         List<TraceRecorder.TraceStep> recorded =
            TraceRecorder.record(TraceRecorder.fromSteps(steps), new java.util.HashSet<>(anchors == null ? List.of() : anchors), SolveTracePacket.MAX_STEPS);

         if (recorded.isEmpty()) {
            // 1.0.11b：<b>用 WARN 而不是静默返回</b> ——
            // 之前这里直接 return，玩家那边就是「轨迹面板根本不出现」，
            // 而服务端日志里<b>什么都没有</b>（debug 级别默认不输出）。
            // 现在明确记一条，玩家报日志时就能看到原因。
            TC4AutoResearch.LOGGER.warn(
               "[TC4Auto] 未录制到轨迹（placements={} anchors={} steps={}）—— 客户端不会显示轨迹面板",
               TraceRecorder.fromSteps(steps).size(), anchors == null ? 0 : anchors.size(), steps.size()
            );
            return;
         }

         List<SolveTracePacket.Step> wire = new java.util.ArrayList<>(recorded.size());

         for (TraceRecorder.TraceStep s : recorded) {
            wire.add(new SolveTracePacket.Step(s.index(), s.q(), s.r(), s.tag(), s.anchor()));
         }

         int distinct = 0;
         java.util.Set<String> tags = new java.util.HashSet<>();

         for (TraceRecorder.TraceStep s : recorded) {
            if (tags.add(s.tag())) {
               distinct++;
            }
         }

         boolean truncated = recorded.size() < placeCount;
         SolveTracePacket.Summary summary =
            new SolveTracePacket.Summary(placeCount, truncated, elapsedMs, distinct);
         SolveTracePacket.sendTo(player, new SolveTracePacket(wire, summary));
      } catch (Throwable t) {
         // 轨迹是锦上添花 —— 失败绝不能影响解算结果交付。
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 发送解算轨迹失败（不影响解算）", t);
      }
   }

   /**
    * 1.0.8：档位不匹配提醒。
    *
    * <p>只提醒，不阻止 —— 玩家可能有他自己的理由选这一档（比如省墨水）。
    * 提醒走聊天框一行字，不弹卡片，免得打断操作。</p>
    */
   private static void adviseOnMode(ServerPlayer player, GateCheck.Context ctx, SolveMode effective) {
      try {
         PreFlightCheck.Report report = ResearchSolver.quickScreen(ctx.note(), ctx.catalog(), ctx.snap());
         if (report == null) {
            return;
         }

         ModeRecommender.Recommendation rec = ModeRecommender.recommend(report.board(), report.board().components());
         if (rec.mode() == effective) {
            return;
         }

         player.sendSystemMessage(Msg.translatable(
            "tc4auto.msg.mode.suggest",
            Msg.translatable(rec.mode().shortNameKey()).getString(),
            Msg.translatable(rec.reasons().isEmpty() ? "tc4auto.recommend.medium" : rec.reasons().get(0)).getString()
         ));
      } catch (RuntimeException e) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 档位推荐失败（不影响解算）", e);
      }
   }

   /**
    * 1.0.8：记录失败原因，供批量队列分类汇总。
    *
    * <p>优先用前置体检的建议（更具体：缺原色 / 几何无解），
    * 否则退回通用的失败码。</p>
    */
   private static void recordFailureReason(ServerPlayer player, ResearchSolver.Result result) {
      try {
         String reason = null;
         PreFlightCheck.Report pre = result.preflight();

         if (pre != null && pre.advice() != null && !pre.advice().isEmpty()) {
            reason = pre.advice();
         } else if (result.failure() != null) {
            reason = result.failure().langKey();
         }

         BatchQueue.onNoteFailed(player, reason);
      } catch (RuntimeException e) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 记录失败原因失败（不影响批量）", e);
      }
   }

   /**
    * 1.0.8：发送「解题建议卡」。
    *
    * <p>把诊断 + 前置体检翻译成玩家看得懂的建议（缺什么、怎么补）。
    * 建议卡构建失败绝不能影响解算结果交付，所以整段包在 try/catch 里。</p>
    */
   private static void sendAdvice(ServerPlayer player, ResearchSolver.Result result) {
      try {
         SolveAdvicePacket advice = AdviceBuilder.build(
            result.diagnosis(), result.preflight(), result.failure() == null ? null : result.failure().code()
         );
         SolveAdvicePacket.sendTo(player, advice);
      } catch (RuntimeException e) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 构建解题建议卡失败（不影响解算结果）", e);
      }
   }

   /**
    * 1.0.8：构建并发送解算结果预览包。
    *
    * <p>只发<b>放置</b>步骤（合成步骤没有坐标，画不出来）。
    * 哪些要素需要现场合成（消耗墨水）由成本账单反推 ——
    * {@code CostAnalyzer.AspectCost.synthesized > 0} 表示该要素要现场合成。</p>
    */
   private static void sendPlanPreview(
      ServerPlayer player, List<ResearchSolver.Step> steps, CostAnalyzer.Bill bill, int placeCount, int combineCount, long elapsedMs
   ) {
      try {
         Set<String> synthesizedTags = new HashSet<>();

         if (bill != null) {
            for (CostAnalyzer.AspectCost c : bill.aspects()) {
               if (c.synthesized() > 0) {
                  synthesizedTags.add(c.tag());
               }
            }
         }

         List<SolvePlanPacket.Placement> placements = new ArrayList<>();

         for (ResearchSolver.Step s : steps) {
            if (s.type() == ResearchSolver.Type.PLACE && placements.size() < SolvePlanPacket.MAX_PLACEMENTS) {
               placements.add(new SolvePlanPacket.Placement(s.q(), s.r(), s.a(), synthesizedTags.contains(s.a())));
            }
         }

         int distinct = 0;
         int total = 0;

         if (bill != null) {
            distinct = bill.distinctAspects();
            total = bill.totalAspects();
         } else {
            Set<String> distinctTags = new HashSet<>();
            for (ResearchSolver.Step s : steps) {
               if (s.type() == ResearchSolver.Type.PLACE) {
                  distinctTags.add(s.a());
               }
            }

            distinct = distinctTags.size();
            total = placeCount;
         }

         SolvePlanPacket.Summary summary =
            new SolvePlanPacket.Summary(placeCount, combineCount, distinct, total, combineCount, elapsedMs);
         SolvePlanPacket packet = new SolvePlanPacket(placements, summary);
         SolvePlanPacket.sendTo(player, packet);
      } catch (RuntimeException e) {
         // 预览是锦上添花 —— 失败绝不能影响解算结果交付。
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 发送解算预览失败（不影响解算）", e);
      }
   }

   private static void reportCost(ServerPlayer player, CostAnalyzer.Bill bill) {
      if (bill != null) {
         player.sendSystemMessage(Msg.costSummary(bill.distinctAspects(), bill.totalAspects(), bill.totalCombines()));
         if (bill.totalCombines() == 0) {
            player.sendSystemMessage(Msg.costFree());
         }

         int shown = 0;

         for (CostAnalyzer.AspectCost c : bill.aspects()) {
            if (c.total() > 0) {
               if (shown++ >= 6) {
                  int rest = (int)bill.aspects().stream().filter(x -> x.total() > 0).count() - 6;
                  if (rest > 0) {
                     TC4AutoResearch.LOGGER.info("[TC4Auto] 成本明细另有 {} 项未在聊天框展示（tag 明细见下）", rest);
                     player.sendSystemMessage(Msg.costItem("…", 0, 0, rest));
                  }
                  break;
               }

               player.sendSystemMessage(Msg.costItem(c.tag(), c.fromStock(), c.synthesized(), c.fromPrimal()));
            }
         }

         if (bill.hasInsufficient()) {
            String list = String.join(", ", bill.insufficient().entrySet().stream().map(e -> e.getKey() + " x" + e.getValue()).toList());
            player.sendSystemMessage(Msg.costInsufficient(list));
         }
      }
   }

   /**
    * 1.0.9：该玩家当前是否正在解算。
    *
    * <p>供持续研究模式判断「能不能起解」—— 上一张还没解完时不该抢跑。</p>
    *
    * <p><b>注意</b>：这里必须同时看<b>调度器</b>和<b>执行器</b>。</p>
    * <ul>
    *   <li>调度器（{@link SolveScheduler#isBusy}）= 正在<b>算</b>；</li>
    *   <li>执行器（{@link JobExecutor#isRunning}）= 正在<b>摆</b>（把算好的步骤
    *       一个个放进研究台，要好几秒）。</li>
    * </ul>
    *
    * <p>只判调度器会漏掉「摆」的阶段 —— 那段时间调度器已经空闲了，
    * 如果持续研究只看调度器，就会在玩家还没换笔记时把同一张再解一遍。</p>
    */
   public static boolean isSolving(ServerPlayer player) {
      if (player == null) {
         return false;
      }

      UUID uuid = player.getUUID();
      return SCHEDULER.isBusy(uuid) || EXECUTOR.isRunning(uuid);
   }

   public static void tick() {
      SCHEDULER.pump(progress -> {
         ServerPlayer p = progress.player() == null ? null : serverPlayerOf(progress.player());
         if (p != null) {
            SolverToastPacket.progress(Msg.toastProgress(progress.mode().shortName(), progress.elapsedSec())).sendTo(p);
         }
      });
      EXECUTOR.tick();
      // 1.0.9：持续研究轮询 —— 检测到新笔记就自动接力解算。
      ContinuousMode.tick();
   }

   public static void evictPlayer(UUID playerId) {
      SCHEDULER.evict(playerId);
      EXECUTOR.evict(playerId);
   }

   private static String shortKey(String key) {
      if (key == null) {
         return "?";
      } else {
         return key.length() <= 16 ? key : key.substring(0, 14) + "..";
      }
   }

   public static int debugPendingCount() {
      return SCHEDULER.pendingCount();
   }

   public static int debugJobCount() {
      return EXECUTOR.jobCount();
   }

   public static int debugCacheSize() {
      return CACHE.size();
   }

   public static void debugClearCache() {
      CACHE.clear();
   }

   public static void applyCacheCapacity(int capacity) {
      CACHE.setCapacity(capacity);
   }

   private static ServerPlayer serverPlayerOf(UUID id) {
      MinecraftServer server = TC4AutoResearch.serverOrNull();
      return server == null ? null : server.getPlayerList().getPlayer(id);
   }
}
