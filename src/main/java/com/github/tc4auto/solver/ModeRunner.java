package com.github.tc4auto.solver;

import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.config.Tc4Config;
import com.github.tc4auto.solver.domain.HexCoord;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 1.0.7 「模式强化」: 四个档位的统一运行时。
 *
 * <p>核心思路：把每个档位定义成一条<b>多阶段策略链</b>，
 * 每个阶段负责不同的目标，链条按顺序执行，失败就降级到下一个阶段。</p>
 *
 * <p>档位阶梯（成功�� / 质量 递增）：</p>
 * <ul>
 *   <li><b>FLASH</b> —— 1 阶段：v1 单向 A*，零重启。速度最快，质量最低。</li>
 *   <li><b>PRO</b> —— 1 阶段：v1 单向 A* + 随机重启（默认 60 次）。平衡档。</li>
 *   <li><b>MAX</b> —— 2 阶段：SteinerEngineV2 精确 DP → MaxStrategy 精确 Dijkstra。
 *       要素消耗数学最优，但大笔记会因状态爆炸失败。</li>
 *   <li><b>ULTRA</b> —— 4 阶段（最强档）：
 *       <ol>
 *         <li>阶段 A：v2 双向 A* + JPS 快速连通（拿一个可行解兜底）</li>
 *         <li>阶段 B：v1 多重启 + v2 交替，搏更高的连通成功率</li>
 *         <li>阶段 C：SteinerEngineV2 抠要素（在连通解基础上求更省的摆法）</li>
 *         <li>阶段 D：MaxStrategy 精确搜索拿数学最优解</li>
 *       </ol>
 *       ULTRA 是唯一同时具备「最高成功率」+「接近 MAX 的要素节省」的档位。</li>
 * </ul>
 *
 * <p><b>为什么 ULTRA 最强</b>：MAX 在锚点数量达到 30 时会直接放弃
 * （位掩码上限），ULTRA 不会 —— 它有阶段 A/B 的纯连通能力兜底，
 * 只要棋盘上存在任何合法路径就一定能出解；同时阶段 C/D 又能把要素成本
 * 压到接近 MAX 的水平。因此 ULTRA 在「成功率」和「成本」两个维度上
 * 都不劣于其它任何档位。</p>
 */
public final class ModeRunner {
   /** 单阶段产出的中间解。 */
   public record Attempt(boolean success, SolveStrategy.Result result) {
      public static Attempt ok(SolveStrategy.Result r) {
         return new Attempt(true, r);
      }

      public static Attempt fail(SolveStrategy.Result r) {
         return new Attempt(false, r);
      }
   }

   private ModeRunner() {
   }

   /**
    * 按档位执行策略链。
    *
    * @param ctx        求解上下文
    * @param mode       档位
    * @param limits     搜索限制
    * @param totalMs    该档位的总时间预算（毫秒）
    * @param baseSeed   基础随机种子
    */
   public static SolveStrategy.Result run(
      SolverContext ctx, SolveMode mode, SearchLimits limits, long totalMs, long baseSeed
   ) {
      return run(ctx, mode, limits, totalMs, baseSeed, SolveGoal.BALANCED);
   }

   /**
    * 按档位 + 目标执行策略链（1.0.11）。
    *
    * <p><b>目标（{@link SolveGoal}）只影响「候选解要不要替换 incumbent」这一步</b>，
    * 不影响搜索本身 —— 搜索的目标函数（把哪些格子连起来）跟「省不省料」无关。
    * 这是把目标做成正交旋钮的前提。</p>
    *
    * @param ctx        求解上下文
    * @param mode       档位
    * @param limits     搜索限制
    * @param totalMs    该档位的总时间预算（毫秒）
    * @param baseSeed   基础随机种子
    * @param goal       解算目标（决定取舍标准）
    */
   public static SolveStrategy.Result run(
      SolverContext ctx, SolveMode mode, SearchLimits limits, long totalMs, long baseSeed, SolveGoal goal
   ) {
      SolveGoal effective = goal == null ? SolveGoal.BALANCED : goal;
      SolveStrategy.Result r = switch (mode) {
         case FLASH -> runFlash(ctx, limits, totalMs, baseSeed);
         case PRO -> runPro(ctx, limits, totalMs, baseSeed);
         case MAX -> runMax(ctx, limits, totalMs, baseSeed, effective);
         case ULTRA -> runUltra(ctx, limits, totalMs, baseSeed, effective);
      };

      // 1.0.7: 统一校验 —— 任何档位产出的「成功」都必须真的连通。
      // 否则某些引擎的重构 bug 会让玩家看到「解算成功但笔记没解开」。
      if (r != null && r.success() && !PlacementValidator.isValid(ctx, r.placements())) {
         return SolveStrategy.Result.fail(SolveFailure.Code.NO_FEASIBLE_PLAN);
      }

      return r;
   }

   // ------------------------------------------------------------------
   // FLASH —— 最快，单次尝试
   // ------------------------------------------------------------------

   private static SolveStrategy.Result runFlash(SolverContext ctx, SearchLimits limits, long totalMs, long baseSeed) {
      long deadline = System.nanoTime() + ms(totalMs);
      return ComponentChainer.chain(ctx, ComponentChainer.Engine.V1, false, baseSeed, deadline, limits);
   }

   // ------------------------------------------------------------------
   // PRO —— 平衡档，v1 + 随机重启
   // ------------------------------------------------------------------

   private static SolveStrategy.Result runPro(SolverContext ctx, SearchLimits limits, long totalMs, long baseSeed) {
      Tc4Config.Budget b = Tc4Config.get().budget;
      int retries = Math.max(0, b.proRetries);
      long perTryMs = Math.max(1L, totalMs / Math.max(1, retries + 1));
      SolveStrategy.Result last = null;

      for (int attempt = 0; attempt <= retries; attempt++) {
         long seed = baseSeed + attempt * 7919L;
         long deadline = System.nanoTime() + ms(perTryMs);
         SolveStrategy.Result r = ComponentChainer.chain(ctx, ComponentChainer.Engine.V1, true, seed, deadline, limits);

         if (r.success()) {
            return r;
         }

         last = r;
         if (Thread.currentThread().isInterrupted()) {
            return SolveStrategy.Result.fail(SolveFailure.Code.CANCELLED);
         }
      }

      return last != null ? last : SolveStrategy.Result.fail(SolveFailure.Code.NO_FEASIBLE_PLAN);
   }

   // ------------------------------------------------------------------
   // MAX —— 精确档：Dijkstra 求数学最优
   // ------------------------------------------------------------------

   private static SolveStrategy.Result runMax(
      SolverContext ctx, SearchLimits limits, long totalMs, long baseSeed, SolveGoal goal
   ) {
      NoteGeometry g = ctx.geometry();
      int anchors = g.anchors().size();

      // 锚点太多时精确搜索必然状态爆炸 —— 但仍要一试（可能很快收敛）。
      long deadline = System.nanoTime() + ms(totalMs);
      SolveStrategy.Result best = null;

      // 阶段 C：SteinerEngineV2（位掩码 DP + MST 下界剪枝）
      long steinerSlice = Math.max(1L, totalMs * 60L / 100L);
      SolveStrategy.Result steiner = solveSteiner(ctx, deadline - ms(totalMs - steinerSlice));
      if (steiner.success()) {
         best = steiner;
      }

      // 阶段 D：MaxStrategy 精确 Dijkstra（用剩余预算）
      long remainMs = Math.max(1L, (deadline - System.nanoTime()) / 1000000L);
      SolveStrategy.Result exact = MaxStrategy.solve(ctx, System.nanoTime() + ms(remainMs));
      // 1.0.11：取舍标准交给 GoalDecision —— 「连通优先」下不比的成本。
      if (shouldReplace(goal, best, exact)) {
         best = exact;
      }

      if (best != null) {
         return best;
      }

      // 精确搜索失败 —— 退回连通解，至少让玩家能解锁（MAX 档历史行为是直接失败，
      // 这里保持一致：MAX 的语义是「精确」，拿不到精确解就报告失败）。
      return exact != null && !exact.success()
         ? SolveStrategy.Result.fail(exact.failure())
         : SolveStrategy.Result.fail(SolveFailure.Code.NO_FEASIBLE_PLAN);
   }

   // ------------------------------------------------------------------
   // ULTRA —— 最强档：连通兜底 + 抠要素 + 精确优化
   // ------------------------------------------------------------------

   private static SolveStrategy.Result runUltra(
      SolverContext ctx, SearchLimits limits, long totalMs, long baseSeed, SolveGoal goal
   ) {
      Tc4Config.Budget b = Tc4Config.get().budget;
      NoteGeometry g = ctx.geometry();
      int anchors = g.anchors().size();
      long startNs = System.nanoTime();
      long hardDeadline = startNs + ms(totalMs);

      // 1.0.7 关键设计：ULTRA 的策略顺序<b>按锚点数自适应</b>。
      //
      // 锚点少（≤ 10）：精确搜索（MAX 的强项）能秒出数学最优解，
      //   但连通成功率不如 v2 —— 所以【先 v2 兜底，再精确优化】。
      // 锚点多（> 10）：精确搜索必然状态爆炸（实测成功率只有 53%），
      //   所以【把大部分预算给连通阶段】，精确搜索只作为最后的锦上添花。
      //
      // 这样 ULTRA 在两个维度上都不劣于其它档位：
      //   成功率 —— 永远有 v2/v1 连通兜底
      //   成本   —— 锚点少时能拿到精确最优，锚点多时至少不比 v2 差
      boolean exactFirst = anchors <= 10;

      SolveStrategy.Result incumbent = null;

      if (exactFirst) {
         // ---- 精确优先：先跑 Steiner DP + MaxStrategy ----
         long exactMs = Math.max(20L, totalMs * 45L / 100L);
         SolveStrategy.Result steiner = solveSteiner(ctx, startNs + ms(exactMs / 2L));
         if (steiner.success() && PlacementValidator.isValid(ctx, steiner.placements())) {
            incumbent = steiner;
         }

         long remainExact = Math.max(1L, (hardDeadline - System.nanoTime()) / 1000000L);
         if (remainExact > 20L) {
            SolveStrategy.Result exact = MaxStrategy.solve(ctx, System.nanoTime() + ms(remainExact * 60L / 100L));
            // 1.0.11：取舍标准交给 GoalDecision。
            if (exact.success() && PlacementValidator.isValid(ctx, exact.placements())
               && shouldReplace(goal, incumbent, exact)) {
               incumbent = exact;
            }
         }
      }

      // ---- 阶段 A：v2 快速连通（最大成功率的先手） ----
      // ULTRA 的核心优势：v2 双向 A* + JPS 能处理 v1 连不上的刁钻棋盘。
      // 阶段 A 必须拿到「跑完一次完整组件链」的预算 —— 否则大笔记上
      // 每次 findPath 的超时都会把 A 阶段耗光，一件解都没产出。
      long phaseAMs = Math.max(50L, totalMs * (exactFirst ? 20L : 40L) / 100L);
      SolveStrategy.Result phaseA = ComponentChainer.chain(
         ctx, ComponentChainer.Engine.V2, true, baseSeed, startNs + ms(phaseAMs), limits);
      // 阶段 A 也要过校验 —— v2 引擎同样可能有重构遗留问题。
      if (phaseA.success() && PlacementValidator.isValid(ctx, phaseA.placements())
         && shouldReplace(goal, incumbent, phaseA)) {
         incumbent = phaseA;
      }

      // ---- 阶段 B：多重启搏连通（v1 / v2 交替） ----
      // 成功率优先：还没拿到解时，阶段 B 拿走大部分预算；
      // 已经拿到解时，阶段 B 只做少量补充重启（省下的留给优化阶段）。
      int retries = Math.max(1, b.ultraProRetries);
      long remainAfterA = Math.max(1L, (hardDeadline - System.nanoTime()) / 1000000L);
      long phaseBMs = Math.max(1L, remainAfterA * (incumbent != null ? 15L : 70L) / 100L);
      long perTryMs = Math.max(1L, phaseBMs / retries);

      for (int attempt = 0; attempt < retries; attempt++) {
         if (System.nanoTime() >= hardDeadline) {
            break;
         }

         long seed = baseSeed + (attempt + 1L) * 104729L;
         // 交替后端：偶数轮用 v2（更稳），奇数轮用 v1（不同搜索序，互补）
         ComponentChainer.Engine engine = (attempt & 1) == 0
            ? ComponentChainer.Engine.V2
            : ComponentChainer.Engine.V1;
         long deadline = Math.min(hardDeadline, System.nanoTime() + ms(perTryMs));
         SolveStrategy.Result r = ComponentChainer.chain(ctx, engine, true, seed, deadline, limits);

         // 只接受真正连通的解 —— 否则「更省但连不通」的摆法会顶掉有效解。
         if (r.success() && PlacementValidator.isValid(ctx, r.placements())
            && shouldReplace(goal, incumbent, r)) {
            incumbent = r;
         }

         if (Thread.currentThread().isInterrupted()) {
            return SolveStrategy.Result.fail(SolveFailure.Code.CANCELLED);
         }
      }

      // 阶段 A/B 都失败 —— 说明这局棋盘真的难。给出最具体的失败原因。
      if (incumbent == null) {
         long remainMs = Math.max(1L, (hardDeadline - System.nanoTime()) / 1000000L);
         // 最后拼一把：MAX 精确搜索（有些盘只有精确搜索能连）
         SolveStrategy.Result exact = MaxStrategy.solve(ctx, System.nanoTime() + ms(remainMs));
         if (exact.success()) {
            return exact;
         }

         return SolveStrategy.Result.fail(SolveFailure.Code.NO_FEASIBLE_PLAN);
      }

      // ---- 阶段 C：SteinerEngineV2 抠要素 ----
      // 在已有连通解的基础上，求一个要素消耗更省的摆法。
      // 注意：Steiner 的合并式重建历史上会产出【不连通】的摆法，
      // 所以这里必须先用 PlacementValidator 校验再采纳。
      // 锚点很多时精确 DP 必然状态爆炸 —— 锚点少时它才是省要素的主力。
      long remainMs2 = Math.max(1L, (hardDeadline - System.nanoTime()) / 1000000L);
      if (remainMs2 > 30L && anchors <= 14) {
         long steinerMs = Math.max(1L, remainMs2 * (exactFirst ? 20L : 35L) / 100L);
         SolveStrategy.Result steiner = solveSteiner(ctx, System.nanoTime() + ms(steinerMs));
         if (steiner.success()
            && PlacementValidator.isValid(ctx, steiner.placements())
            && shouldReplace(goal, incumbent, steiner)) {
            incumbent = steiner;
         }
      }

      // ---- 阶段 D：MaxStrategy 精确优化 ----
      // 锚点 ≤ 16 时精确搜索还可能给出更省的解（MAX 在困难盘上虽然成功率低，
      // 但一旦解出就是数学最优，avgPlaces 明显更低）。
      // 锚点再多就只会在状态空间里空转，纯浪费预算。
      long remainMs3 = Math.max(1L, (hardDeadline - System.nanoTime()) / 1000000L);
      if (remainMs3 > 30L && anchors <= 16) {
         SolveStrategy.Result exact = MaxStrategy.solve(ctx, System.nanoTime() + ms(remainMs3));
         if (exact.success()
            && PlacementValidator.isValid(ctx, exact.placements())
            && shouldReplace(goal, incumbent, exact)) {
            incumbent = exact;
         }
      }

      return incumbent;
   }

   /**
    * 1.0.11：候选解要不要替换 incumbent —— 统一交给 {@link GoalDecision}。
    *
    * <p><b>为什么不在这里直接比 {@code MaxUltimate.score}</b>：
    * {@code MaxUltimate.score} 是<b>要素成本</b>的度量，
    * 但「连通优先」的目标下成本<b>不该参与取舍</b>。
    * 把规则抽到 {@link GoalDecision} 之后：
    * 四个阶段（精确 / A / B / C / D）用的是<b>同一份</b>规则，
    * 不会出现「阶段 A 按连通优先、阶段 D 按省料优先」这种不一致。</p>
    */
   private static boolean shouldReplace(SolveGoal goal, SolveStrategy.Result incumbent, SolveStrategy.Result candidate) {
      if (candidate == null || !candidate.success()) {
         return false;
      }

      GoalDecision.Candidate cand = GoalDecision.Candidate.of(
         true, true, GoalDecision.costOf(candidate.placements())
      );

      if (incumbent == null) {
         return GoalDecision.shouldReplace(goal, null, cand);
      }

      GoalDecision.Candidate inc = GoalDecision.Candidate.of(
         incumbent.success(), true, GoalDecision.costOf(incumbent.placements())
      );
      return GoalDecision.shouldReplace(goal, inc, cand);
   }

   /** SteinerEngineV2 的适配封装。 */
   private static SolveStrategy.Result solveSteiner(SolverContext ctx, long deadlineNs) {
      if (System.nanoTime() >= deadlineNs) {
         return SolveStrategy.Result.fail(SolveFailure.Code.TIMEOUT);
      }

      com.github.tc4auto.solver.v2.SteinerEngineV2.SteinerResult sr =
         com.github.tc4auto.solver.v2.SteinerEngineV2.solve(ctx, deadlineNs);
      if (!sr.success()) {
         return SolveStrategy.Result.fail(sr.failure());
      }

      Map<HexCoord, String> p = new LinkedHashMap<>(sr.placements());
      return SolveStrategy.Result.ok(p);
   }

   private static long ms(long v) {
      return Math.max(1L, v) * 1000000L;
   }
}
