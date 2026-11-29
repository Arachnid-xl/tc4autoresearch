package com.github.tc4auto;

import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.config.Tc4Config;
import com.github.tc4auto.solver.AdaptiveBudget;
import com.github.tc4auto.solver.AdaptiveCascade;
import com.github.tc4auto.solver.AspectCosts;
import com.github.tc4auto.solver.AspectRouteAdvisor;
import com.github.tc4auto.solver.CostAnalyzer;
import com.github.tc4auto.solver.InventoryPlanner;
import com.github.tc4auto.solver.ModeRunner;
import com.github.tc4auto.solver.PreFlightCheck;
import com.github.tc4auto.solver.SearchLimits;
import com.github.tc4auto.solver.SolveFailure;
import com.github.tc4auto.solver.SolveStrategy;
import com.github.tc4auto.solver.SolverContext;
import com.github.tc4auto.solver.SolverDiagnostics;
import com.github.tc4auto.solver.adapter.Tc4InputSnapshot;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.solver.domain.SolverInput;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import tc4revival.aspect.Aspect;
import tc4revival.aspect.AspectCatalog;
import tc4revival.research.PlayerKnowledge;
import tc4revival.research.ResearchNote;

public final class ResearchSolver {
   private ResearchSolver() {
   }

   public static ResearchSolver.Result solve(ResearchNote note, AspectCatalog catalog, PlayerKnowledge knowledge, String mode) {
      return solve(note, catalog, knowledge, SolveMode.byId(mode), SolveGoal.DEFAULT);
   }

   /**
    * 1.0.11：带解算目标的解算入口。
    *
    * @param mode 档位
    * @param goal 解算目标（连通优先 / 平衡 / 省料优先）
    */
   public static ResearchSolver.Result solve(
      ResearchNote note, AspectCatalog catalog, PlayerKnowledge knowledge, SolveMode mode, SolveGoal goal
   ) {
      long t0 = System.nanoTime();
      ResearchSolver.Result r = solveTimed(note, catalog, knowledge, mode, goal, SearchLimits.defaults());
      TC4AutoResearch.LOGGER
         .info(
            "[TC4Auto] solve {} / {} -> {}，用时 {} ms",
            mode.id(),
            goal.id(),
            r.success() ? "成功，" + r.steps().size() + " 步" : "失败：" + r.failure().describe(),
            (System.nanoTime() - t0) / 1000000L
         );
      return r;
   }

   public static ResearchSolver.Result solve(ResearchNote note, AspectCatalog catalog, PlayerKnowledge knowledge) {
      return solve(note, catalog, knowledge, SolveMode.DEFAULT, SolveGoal.DEFAULT);
   }

   public static ResearchSolver.Result solveTimed(
      ResearchNote note, AspectCatalog catalog, PlayerKnowledge knowledge, SolveMode mode, SolveGoal goal, SearchLimits limits
   ) {
      SolverInput input = Tc4InputSnapshot.of(catalog, knowledge, note);
      AspectCosts costs = new AspectCosts(input.aspects(), input.catalog(), input.knowledge());
      costs.compute();
      SolverContext ctx = SolverContext.build(input.note(), costs);
      if (!ctx.valid()) {
         return ResearchSolver.Result.fail(ctx.failure());
      }

      int anchors = ctx.geometry().anchors().size();
      int blanks = ctx.geometry().blanks().size();

      // 1.0.8：前置体检 —— 在跑搜索<b>之前</b>先判断这张盘有没有希望。
      // 零搜索成本，几毫秒就能挡住「数学上不可能连通」的死局，
      // 让玩家不用白等好几秒。
      PreFlightCheck.Report pre = PreFlightCheck.check(ctx.geometry(), costs, requiredAspectTags(ctx));
      if (pre.blocked()) {
         return ResearchSolver.Result.failWithReport(
            SolveFailure.of(SolveFailure.Code.NO_FEASIBLE_PLAN, pre.advice()),
            SolverDiagnostics.diagnose(ctx, SolveFailure.of(SolveFailure.Code.NO_FEASIBLE_PLAN)),
            pre
         );
      }

      // 1.0.11：真正的档位自适应 —— 从便宜的档开始试，解出来了就停。
      ResearchSolver.Result r = runCascade(ctx, mode, goal, limits, anchors, blanks, pre);
      return withDiagnostics(r, ctx, pre);
   }

   /**
    * 1.0.8：快速体检（不跑搜索）。
    *
    * <p>用于<b>批量解算的预筛</b>：在把笔记塞进研究台之前先判断这张盘
    * 有没有希望，避免「明知无解还排队跑一遍」。</p>
    *
    * @return 体检报告；上下文无效（笔记本身有问题）时返回 null
    */
   public static PreFlightCheck.Report quickScreen(ResearchNote note, AspectCatalog catalog, PlayerKnowledge knowledge) {
      if (note == null || catalog == null || knowledge == null) {
         return null;
      }

      try {
         SolverInput input = Tc4InputSnapshot.of(catalog, knowledge, note);
         AspectCosts costs = new AspectCosts(input.aspects(), input.catalog(), input.knowledge());
         costs.compute();
         SolverContext ctx = SolverContext.build(input.note(), costs);
         if (!ctx.valid()) {
            return null;
         }

         return PreFlightCheck.check(ctx.geometry(), costs, requiredAspectTags(ctx));
      } catch (RuntimeException e) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 快速体检失败（按可解处理）", e);
         return null;
      }
   }

   /**
    * 1.0.8：收集本次解算<b>需要玩家提供</b>的要素。
    *
    * <p><b>关键点</b>：只算 <b>FIXED</b>（非锚点的固定要素格），<b>不算锚点</b>。
    * 因为锚点要素是笔记<b>自带</b>的 —— 它已经在棋盘上了，玩家不需要
    * 额外准备。把锚点算进去会导致「玩家明明有这张笔记，却被告知缺要素」
    * 的误报。</p>
    *
    * <p>另外，中间桥接要素由搜索决定，解算前无法预知，
    * 因此体检只覆盖「起点就已经缺料」的情况。</p>
    */
   private static Set<String> requiredAspectTags(SolverContext ctx) {
      Set<String> tags = new LinkedHashSet<>();
      Set<HexCoord> anchors = new HashSet<>(ctx.geometry().anchors());

      for (Entry<HexCoord, String> e : ctx.geometry().fixedAspect().entrySet()) {
         // 锚点自带要素，不需要玩家提供 → 跳过。
         if (anchors.contains(e.getKey())) {
            continue;
         }

         if (e.getValue() != null && !e.getValue().isEmpty()) {
            tags.add(e.getValue());
         }
      }

      return tags;
   }

   /**
    * 统一入口：把档位交给 {@link ModeRunner} 执行策略链，再把 placements 转成步骤。
    * <p>1.0.7 起四个档位共享同一套「多阶段策略链」运行时，
    * 档位差异完全由 {@link ModeRunner} 内部定义。</p>
    */
   private static ResearchSolver.Result runMode(
      SolverContext ctx, SolveMode mode, SearchLimits limits, int anchors, int blanks, long seed, PreFlightCheck.Report pre
   ) {
      long budgetMs = AdaptiveBudget.budgetMs(mode, anchors, blanks, Tc4Config.get());
      SolveStrategy.Result placed = ModeRunner.run(ctx, mode, limits, budgetMs, seed);
      return !placed.success() ? ResearchSolver.Result.fail(placed.failure()) : buildSteps(ctx, placed, pre);
   }

   /**
    * 1.0.11：<b>真正的档位自适应</b> —— 级联执行（功能 E）。
    *
    * <p><b>流程</b>：</p>
    * <ol>
    *   <li>{@link AdaptiveCascade#plan} 规划出一个阶梯
    *       （玩家选的档位 = 阶梯上限）。</li>
    *   <li>逐级执行 —— <b>解出来了立刻停</b>。</li>
    *   <li>全挂了才返回最后一个失败。</li>
    * </ol>
    *
    * <p><b>关掉自适应时</b>（{@code budget.adaptiveBudget=false}）
    * 行为退化成 1.0.10 的「固定档位跑到底」——
    * 只跑玩家选的那一档，拿到它全部的预算。</p>
    */
   private static ResearchSolver.Result runCascade(
      SolverContext ctx,
      SolveMode mode,
      SolveGoal goal,
      SearchLimits limits,
      int anchors,
      int blanks,
      PreFlightCheck.Report pre
   ) {
      SolveGoal effectiveGoal = goal == null ? SolveGoal.BALANCED : goal;

      if (!AdaptiveCascade.enabled()) {
         // 自适应关闭 —— 退化成单档跑到底。
         long budgetMs = AdaptiveBudget.budgetMs(mode, anchors, blanks, Tc4Config.get());
         SolveStrategy.Result placed = ModeRunner.run(ctx, mode, limits, budgetMs, seedOf(mode), effectiveGoal);
         return !placed.success() ? ResearchSolver.Result.fail(placed.failure()) : buildSteps(ctx, placed, pre);
      }

      long totalMs = AdaptiveBudget.budgetMs(mode, anchors, blanks, Tc4Config.get());
      List<AdaptiveCascade.Level> levels = AdaptiveCascade.plan(mode, totalMs, effectiveGoal);

      SolveStrategy.Result lastFailure = null;

      for (AdaptiveCascade.Level level : levels) {
         if (Thread.currentThread().isInterrupted()) {
            return ResearchSolver.Result.fail(SolveFailure.Code.CANCELLED);
         }

         SolveStrategy.Result placed =
            ModeRunner.run(ctx, level.mode(), limits, level.budgetMs(), level.seed(), effectiveGoal);

         if (placed.success()) {
            // 解出来了 —— 立刻停，不再往更贵的档位跑。
            return buildSteps(ctx, placed, pre);
         }

         lastFailure = placed;

         // 要素不足 / 上下文无效 —— 再换档也没用，直接失败。
         if (placed.failure() != null && placed.failure().code() == SolveFailure.Code.INSUFFICIENT_ASPECTS) {
            break;
         }
      }

      return lastFailure != null
         ? ResearchSolver.Result.fail(lastFailure.failure())
         : ResearchSolver.Result.fail(SolveFailure.Code.NO_FEASIBLE_PLAN);
   }

   /** 各档位的基础随机种子（保持 1.0.10 的取值，避免行为突变）。 */
   private static long seedOf(SolveMode mode) {
      return switch (mode) {
         case FLASH -> 324508639L;
         case PRO -> 1L;
         case MAX -> 7160152L;
         case ULTRA -> 104729L;
      };
   }

   private static ResearchSolver.Result withDiagnostics(ResearchSolver.Result r, SolverContext ctx, PreFlightCheck.Report pre) {
      if (r.success() || r.failure().hasDetail()) {
         return r;
      }

      if (!Tc4Config.get().diagnostics.verboseFailure) {
         return r;
      }

      SolverDiagnostics.Diagnosis d = SolverDiagnostics.diagnose(ctx, r.failure());
      return ResearchSolver.Result.failWithReport(r.failure(), d, pre);
   }

   private static ResearchSolver.Result buildSteps(SolverContext ctx, SolveStrategy.Result placed, PreFlightCheck.Report pre) {
      Map<String, Integer> need = new LinkedHashMap<>();

      for (String a : placed.placements().values()) {
         need.merge(a, 1, Integer::sum);
      }

      InventoryPlanner planner = new InventoryPlanner(ctx.costs().catalog(), ctx.costs().knowledge());
      InventoryPlanner.Result plan = planner.build(need);
      if (!plan.insufficient().isEmpty()) {
         StringBuilder sb = new StringBuilder();
         plan.insufficient().forEach((k, v) -> {
            if (sb.length() > 0) {
               sb.append(", ");
            }

            sb.append(k).append(" x").append(v);
         });
         // 1.0.8：带上要素缺口分析 —— 建议卡要用它给出「缺什么、怎么补」。
         AspectRouteAdvisor.Analysis analysis =
            AspectRouteAdvisor.analyze(need, ctx.costs().catalog(), ctx.costs().knowledge());
         PreFlightCheck.Report enriched = pre == null
            ? PreFlightCheck.reportOf(ctx.geometry(), analysis)
            : PreFlightCheck.withAnalysis(pre, analysis);
         return ResearchSolver.Result.failWithReport(
            SolveFailure.of(SolveFailure.Code.INSUFFICIENT_ASPECTS, sb.toString()),
            null,
            enriched
         );
      }

      List<ResearchSolver.Step> steps = new ArrayList<>();

      for (InventoryPlanner.Step s : plan.combines()) {
         steps.add(new ResearchSolver.Step(ResearchSolver.Type.COMBINE, s.a(), s.b(), 0, 0));
      }

      for (Entry<HexCoord, String> e : placed.placements().entrySet()) {
         steps.add(new ResearchSolver.Step(ResearchSolver.Type.PLACE, e.getValue(), "", e.getKey().q(), e.getKey().r()));
      }

      CostAnalyzer.Bill bill = CostAnalyzer.of(need, ctx.costs().catalog(), ctx.costs().knowledge(), plan.combines().size(), placed.placements().size());
      // 1.0.11：带上锚点 —— 录制解算轨迹时需要它们来算「生长顺序」。
      return ResearchSolver.Result.okWithAnchors(steps, bill, ctx.geometry().anchors());
   }

   private static long ms(long v) {
      return v * 1000000L;
   }

   public static Deque<ResearchSolver.Step> synthesizeOnePlan(String tag, AspectCatalog catalog) {
      Deque<ResearchSolver.Step> out = new ArrayDeque<>();
      Deque<String> visiting = new ArrayDeque<>();
      buildOne(tag, new ResearchSolver.Tc4CatalogFacade(catalog), out, visiting);
      return out;
   }

   private static void buildOne(String tag, CatalogView catalog, Deque<ResearchSolver.Step> out, Deque<String> visiting) {
      com.github.tc4auto.solver.domain.Aspect a = catalog.find(tag).orElse(null);
      if (a != null && a.canSynthesize()) {
         if (!visiting.contains(tag)) {
            visiting.push(tag);

            try {
               List<String> comps = a.components();
               buildOne(comps.get(0), catalog, out, visiting);
               buildOne(comps.get(1), catalog, out, visiting);
               out.addLast(new ResearchSolver.Step(ResearchSolver.Type.COMBINE, comps.get(0), comps.get(1), 0, 0));
            } finally {
               visiting.pop();
            }
         }
      }
   }

   /**
    * 解算结果。
    *
    * @param success 是否成功
    * @param steps 步骤（成功时非空）
    * @param failure 失败信息
    * @param diagnosis 解算诊断
    * @param bill 成本账单
    * @param preflight 1.0.8：前置体检报告（可为 null）
    * @param anchors 1.0.11：这张笔记的锚点坐标（用于录制解算轨迹；可为 null）
    */
   public record Result(
      boolean success,
      List<ResearchSolver.Step> steps,
      SolveFailure failure,
      SolverDiagnostics.Diagnosis diagnosis,
      CostAnalyzer.Bill bill,
      PreFlightCheck.Report preflight,
      List<com.github.tc4auto.solver.domain.HexCoord> anchors
   ) {
      public static ResearchSolver.Result fail(SolveFailure.Code code) {
         return new ResearchSolver.Result(false, List.of(), SolveFailure.of(code), null, null, null, List.of());
      }

      public static ResearchSolver.Result fail(SolveFailure f) {
         return new ResearchSolver.Result(false, List.of(), f, null, null, null, List.of());
      }

      public static ResearchSolver.Result ok(List<ResearchSolver.Step> steps, CostAnalyzer.Bill bill) {
         return new ResearchSolver.Result(true, List.copyOf(steps), null, null, bill, null, List.of());
      }

      public static ResearchSolver.Result ok(List<ResearchSolver.Step> steps) {
         return ok(steps, null);
      }

      public static ResearchSolver.Result failWithDiagnosis(SolveFailure f, SolverDiagnostics.Diagnosis d) {
         return new ResearchSolver.Result(false, List.of(), f, d, null, null, List.of());
      }

      /** 1.0.8：带前置体检报告的失败结果。 */
      public static ResearchSolver.Result failWithReport(
         SolveFailure f, SolverDiagnostics.Diagnosis d, PreFlightCheck.Report pre
      ) {
         return new ResearchSolver.Result(false, List.of(), f, d, null, pre, List.of());
      }

      /**
       * 1.0.11：带上锚点坐标的成功结果。
       *
       * <p>锚点用于录制解算轨迹 —— 有了它才能算出「解是从哪个锚点长出来的」，
       * 回放时才能体现出生长顺序。</p>
       */
      public static ResearchSolver.Result okWithAnchors(
         List<ResearchSolver.Step> steps, CostAnalyzer.Bill bill, List<com.github.tc4auto.solver.domain.HexCoord> anchors
      ) {
         return new ResearchSolver.Result(
            true, List.copyOf(steps), null, null, bill, null,
            anchors == null ? List.of() : List.copyOf(anchors)
         );
      }
   }

   public record Step(ResearchSolver.Type type, String a, String b, int q, int r) {
   }

   private record Tc4CatalogFacade(AspectCatalog src) implements CatalogView {
      @Override
      public Optional<com.github.tc4auto.solver.domain.Aspect> find(String tag) {
         return this.src.find(tag).map(a -> new com.github.tc4auto.solver.domain.Aspect(a.tag(), a.isPrimal(), a.components()));
      }

      @Override
      public boolean areRelatedByTag(String tagA, String tagB) {
         Optional<Aspect> a = this.src.find(tagA);
         Optional<Aspect> b = this.src.find(tagB);
         return !a.isEmpty() && !b.isEmpty() ? this.src.areRelated(a.get(), b.get()) : false;
      }
   }

   public enum Type {
      COMBINE,
      PLACE;
   }
}
