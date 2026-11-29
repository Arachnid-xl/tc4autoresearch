package com.github.tc4auto.solver;

import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.CellView;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.solver.domain.KnowledgeView;
import com.github.tc4auto.solver.domain.NoteView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 1.0.8 新增求解逻辑的<b>自检</b>。
 *
 * <p>不依赖 Minecraft 运行时 —— 用纯内存的假目录/假知识/假笔记，
 * 因此可以在 CI / 命令行里直接跑，验证核心算法的正确性。</p>
 *
 * <p><b>为什么要它</b>：1.0.8 加了前置体检、要素缺口分析、档位推荐三块新逻辑。
 * 这三块都直接影响「玩家看到什么」和「解算跑不跑」，
 * 如果判据写错了，会出现「明明能解却被拦」这种严重回归。
 * 有自检就能立刻发现。</p>
 */
public final class SelfCheck {
   private SelfCheck() {
   }

   /**
    * 命令行入口（Gradle {@code selfCheck} 任务用）。
    *
    * <p>失败时以非 0 退出码结束 —— 这样 CI 能直接拦下回归。</p>
    */
   public static void main(String[] args) {
      List<String> failures = SelfCheck.run();

      if (failures.isEmpty()) {
         System.out.println("[SelfCheck] PASS — all checks green");
      } else {
         System.out.println("[SelfCheck] FAIL — " + failures.size() + " problem(s):");
         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   /**
    * 跑一遍自检。
    *
    * @return 空列表 = 全部通过；否则是失败项的描述
    */
   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkNoteStats(failures);
      checkModeRecommender(failures);
      checkAspectRouteAdvisor(failures);
      checkPreFlight(failures);
      // 1.0.11：新增四块自检。
      checkGoalDecision(failures);
      checkAdaptiveCascade(failures);
      checkTraceRecorder(failures);
      checkSolveGoalEnum(failures);

      return failures;
   }

   // ===== 1.0.11：GoalDecision（解算目标取舍） =====

   /**
    * 1.0.11：验证 {@link GoalDecision} 的取舍规则。
    *
    * <p><b>这是 1.0.11 最需要自检的一块</b> —— 取舍规则写错了，
    * 玩家会看到「省料优先却拿到最费料的解」这种明显违背直觉的结果，
    * 而且很难排查（因为搜索本身是正常的）。</p>
    */
   private static void checkGoalDecision(List<String> failures) {
      GoalDecision.Candidate cheap = GoalDecision.Candidate.of(true, true, 5L);
      GoalDecision.Candidate expensive = GoalDecision.Candidate.of(true, true, 20L);
      GoalDecision.Candidate disconnected = GoalDecision.Candidate.of(true, false, 1L);
      GoalDecision.Candidate failed = GoalDecision.Candidate.failed();

      // 1) 没有 incumbent → 任何成功的候选都收。
      if (!GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.BALANCED, null, cheap)) {
         failures.add("GoalDecision: 没有 incumbent 时应接受候选解");
      }

      // 2) 失败的候选永远不换。
      if (GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.BALANCED, cheap, failed)) {
         failures.add("GoalDecision: 失败的候选解不应替换现有解");
      }

      // 3) 不连通的候选永远不换（哪怕更便宜）。
      if (GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.ECONOMY, cheap, disconnected)) {
         failures.add("GoalDecision: 不连通的候选解不应替换现有解");
      }

      // 4) BALANCED / ECONOMY：更便宜才换。
      if (!GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.BALANCED, expensive, cheap)) {
         failures.add("GoalDecision: 平衡目标下更省的解应替换更费的解");
      }

      if (GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.BALANCED, cheap, expensive)) {
         failures.add("GoalDecision: 平衡目标下更费的解不应替换更省的解");
      }

      if (!GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.ECONOMY, expensive, cheap)) {
         failures.add("GoalDecision: 省料目标下更省的解应替换更费的解");
      }

      // 5) CONNECTIVITY：成本不参与取舍 —— 任何连通的候选都换。
      if (!GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.CONNECTIVITY, cheap, expensive)) {
         failures.add("GoalDecision: 连通优先下更费的连通解也应替换");
      }

      // 6) CONNECTIVITY：但仍然不接不连通的。
      if (GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.CONNECTIVITY, cheap, disconnected)) {
         failures.add("GoalDecision: 连通优先下也不应接受不连通的解");
      }

      // 7) incumbent 自身不连通时，任何连通的新解都应替换它 ——
      //    「解不开的摆法」比「多花几个要素」更糟。
      GoalDecision.Candidate incumbentDisconnected = GoalDecision.Candidate.of(true, false, 99L);

      if (!GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.CONNECTIVITY, incumbentDisconnected, cheap)) {
         failures.add("GoalDecision: 连通优先下，连通的新解应替换不连通的旧解");
      }

      if (!GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.BALANCED, incumbentDisconnected, expensive)) {
         failures.add("GoalDecision: 平衡目标下，连通的新解应替换不连通的旧解（哪怕更费料）");
      }

      if (!GoalDecision.shouldReplace(com.github.tc4auto.config.SolveGoal.ECONOMY, incumbentDisconnected, expensive)) {
         failures.add("GoalDecision: 省料目标下，连通的新解应替换不连通的旧解（哪怕更费料）");
      }
   }

   // ===== 1.0.11：AdaptiveCascade（真正的档位自适应） =====

   /**
    * 1.0.11：验证级联的<b>预算守恒</b>和<b>阶梯方向</b>。
    */
   private static void checkAdaptiveCascade(List<String> failures) {
      long total = 1000L;

      for (SolveMode mode : SolveMode.values()) {
         List<AdaptiveCascade.Level> levels = AdaptiveCascade.plan(mode, total, com.github.tc4auto.config.SolveGoal.BALANCED);

         if (levels.isEmpty()) {
            failures.add("AdaptiveCascade: 档位 " + mode.id() + " 的级联不应为空");
            continue;
         }

         // 1) 级联必须从最便宜的档开始（FLASH）。
         if (levels.get(0).mode() != SolveMode.FLASH) {
            failures.add("AdaptiveCascade: 档位 " + mode.id() + " 的级联应从 FLASH 开始");
         }

         // 2) 最后一级的档位必须等于玩家选的档位（= 预算上限）。
         if (levels.get(levels.size() - 1).mode() != mode) {
            failures.add("AdaptiveCascade: 档位 " + mode.id() + " 的级联最后一档应是自身");
         }

         // 3) 预算守恒：各级预算之和不超过总预算。
         long sum = 0L;

         for (AdaptiveCascade.Level l : levels) {
            sum += l.budgetMs();
         }

         if (sum > total) {
            failures.add(
               "AdaptiveCascade: 档位 " + mode.id() + " 的级联预算之和 " + sum + " 超过总预算 " + total
            );
         }

         // 4) 每级预算都必须为正（0 预算的级别等于没跑）。
         for (AdaptiveCascade.Level l : levels) {
            if (l.budgetMs() <= 0L) {
               failures.add("AdaptiveCascade: 档位 " + mode.id() + " 的级联里有非正预算的级别");
            }
         }

         // 5) 级数 = 玩家选的档位在阶梯上的位置 + 1。
         int expected = AdaptiveCascade.ladderIndex(mode) + 1;

         if (levels.size() != expected) {
            failures.add(
               "AdaptiveCascade: 档位 " + mode.id() + " 应有 " + expected + " 级，实际 " + levels.size()
            );
         }
      }
   }

   // ===== 1.0.11：TraceRecorder（解算轨迹录制） =====

   /**
    * 1.0.11：验证轨迹录制的分层逻辑。
    *
    * <p>用一个手工构造的小网格：两个锚点 + 一条连起来的路径。
    * 断言「离锚点近的格子排在前面」。</p>
    */
   private static void checkTraceRecorder(List<String> failures) {
      Map<HexCoord, String> placements = new LinkedHashMap<>();

      // 锚点 (0,0) 和 (4,0)；路径从 (0,0) 一路铺到 (4,0)。
      for (int q = 0; q <= 4; q++) {
         placements.put(new HexCoord(q, 0), "cognitio");
      }

      placements.put(new HexCoord(9, 9), "ordo");    // 孤立格子
      placements.put(new HexCoord(0, 2), "perditio"); // 孤立格子

      Set<HexCoord> anchors = Set.of(new HexCoord(0, 0), new HexCoord(4, 0));

      List<com.github.tc4auto.service.TraceRecorder.TraceStep> steps =
         com.github.tc4auto.service.TraceRecorder.record(placements, anchors, 100);

      // 锚点自带要素，不算轨迹的一部分 → 5 - 2 = 3 个路径格子 + 2 个孤立格子。
      if (steps.size() != 5) {
         failures.add("TraceRecorder: 步数应为 5（锚点不计入），实际 " + steps.size());
         return;
      }

      // 路径格子应按「离最近锚点的距离」分层。
      // 注意：锚点在 (0,0) 和 (4,0)，所以 (1,0) 和 (3,0) 离锚点都是 1 层，
      // 而 (2,0) 离两端都是 2 层 —— 因此顺序是 (1,0), (3,0), (2,0)。
      // 这正是「从锚点往外长」的语义：先长出紧贴锚点的那一环。
      int[][] expectedOrder = {{1, 0}, {3, 0}, {2, 0}};

      for (int i = 0; i < expectedOrder.length; i++) {
         int expectQ = expectedOrder[i][0];
         int expectR = expectedOrder[i][1];

         if (steps.get(i).q() != expectQ || steps.get(i).r() != expectR) {
            failures.add(
               "TraceRecorder: 路径应按离锚点距离排序，第 " + i + " 步应为 (" + expectQ + "," + expectR + ")，实际 ("
                  + steps.get(i).q() + "," + steps.get(i).r() + ")"
            );
            break;
         }
      }

      // 孤立格子必须排在路径格子之后。
      int lastQ = steps.get(steps.size() - 1).q();
      int lastR = steps.get(steps.size() - 1).r();

      if (lastQ != 9 || lastR != 9) {
         failures.add("TraceRecorder: 孤立格子应排在最后，实际最后一个是 (" + lastQ + "," + lastR + ")");
      }

      // 截断：maxSteps 生效。
      List<com.github.tc4auto.service.TraceRecorder.TraceStep> truncated =
         com.github.tc4auto.service.TraceRecorder.record(placements, anchors, 3);

      if (truncated.size() != 3) {
         failures.add("TraceRecorder: 截断后步数应为 3，实际 " + truncated.size());
      }

      // 空摆法 → 空轨迹（不能抛异常）。
      if (!com.github.tc4auto.service.TraceRecorder.record(Map.of(), anchors, 10).isEmpty()) {
         failures.add("TraceRecorder: 空摆法应返回空轨迹");
      }
   }

   // ===== 1.0.11：SolveGoal 枚举 =====

   /**
    * 1.0.11：验证目标枚举的 id 解析与默认值。
    */
   private static void checkSolveGoalEnum(List<String> failures) {
      for (com.github.tc4auto.config.SolveGoal g : com.github.tc4auto.config.SolveGoal.values()) {
         if (com.github.tc4auto.config.SolveGoal.byId(g.id()) != g) {
            failures.add("SolveGoal: byId(" + g.id() + ") 应返回自身");
         }

         if (g.shortNameKey() == null || g.shortNameKey().isEmpty()) {
            failures.add("SolveGoal: " + g.id() + " 的 shortNameKey 不应为空");
         }

         if (g.descriptionKey() == null || g.descriptionKey().isEmpty()) {
            failures.add("SolveGoal: " + g.id() + " 的 descriptionKey 不应为空");
         }
      }

      // 未知 id → 默认目标。
      if (com.github.tc4auto.config.SolveGoal.byId("nonexistent") != com.github.tc4auto.config.SolveGoal.DEFAULT) {
         failures.add("SolveGoal: 未知 id 应回落到默认目标");
      }

      // null → 默认目标。
      if (com.github.tc4auto.config.SolveGoal.byId(null) != com.github.tc4auto.config.SolveGoal.DEFAULT) {
         failures.add("SolveGoal: null id 应回落到默认目标");
      }

      // 只有 CONNECTIVITY 不看成本。
      for (com.github.tc4auto.config.SolveGoal g : com.github.tc4auto.config.SolveGoal.values()) {
         boolean expected = g != com.github.tc4auto.config.SolveGoal.CONNECTIVITY;

         if (g.weightsCost() != expected) {
            failures.add("SolveGoal: " + g.id() + " 的 weightsCost 应为 " + expected);
         }
      }
   }

   // ===== 1. NoteStats =====

   private static void checkNoteStats(List<String> failures) {
      FakeCatalog catalog = new FakeCatalog();

      // 3 锚点 + 2 空白 + 1 固定
      Map<HexCoord, CellView> cells = new HashMap<>();
      cells.put(new HexCoord(0, 0), CellView.anchor("ignis"));
      cells.put(new HexCoord(2, 0), CellView.anchor("aqua"));
      cells.put(new HexCoord(4, 0), CellView.anchor("terra"));
      cells.put(new HexCoord(1, 0), CellView.free());
      cells.put(new HexCoord(3, 0), CellView.free());
      cells.put(new HexCoord(0, 1), CellView.fixed("ignis"));

      NoteStats.Board board = NoteStats.of(new FakeNote(cells), catalog);
      expect(failures, "NoteStats.anchors", 3, board.anchors());
      expect(failures, "NoteStats.blanks", 2, board.blanks());
      expect(failures, "NoteStats.fixedCells", 1, board.fixedCells());

      // 连通块口径：相邻两格要素「相关」才连一块。
      // 已核对本体 AspectCatalog.areRelated 的真实语义：
      //   areRelated(a,b) = a.components.contains(b.tag) || b.components.contains(a.tag)
      // —— 只有「直接父子」才算相关。两个不同的原色（ignis / aqua）互不相关，
      //    所以哪怕挨着也不连一块。
      // (0,0)=ignis 与 (0,1)=ignis 是同一个原色 → 互不相关 → 不连。
      // (0,0)=ignis 与 (0,1)=fixed(ignis) 也不连。
      // 因此 3 个锚点 = 3 块；固定的 ignis 单独 1 块 → 共 4 块。
      expect(failures, "NoteStats.components", 4, board.components());

      // 复合要素 terra(aqua+ignis) 与其原料 ignis 相关 → 应当连一块。
      Map<HexCoord, CellView> related = new HashMap<>();
      related.put(new HexCoord(0, 0), CellView.anchor("terra"));
      related.put(new HexCoord(1, 0), CellView.anchor("ignis"));
      NoteStats.Board relatedBoard = NoteStats.of(new FakeNote(related), catalog);
      expect(failures, "NoteStats.relatedComponents", 1, relatedBoard.components());

      // 空棋盘
      NoteStats.Board empty = NoteStats.of(null, catalog);
      expect(failures, "NoteStats.empty.anchors", 0, empty.anchors());
      expect(failures, "NoteStats.empty.components", 0, empty.components());

      // 单锚点（NoteGeometry 在这种情况下会「无效」，但统计必须照常给数）
      Map<HexCoord, CellView> one = new HashMap<>();
      one.put(new HexCoord(0, 0), CellView.anchor("ignis"));
      NoteStats.Board single = NoteStats.of(new FakeNote(one), catalog);
      expect(failures, "NoteStats.singleAnchor", 1, single.anchors());
      expect(failures, "NoteStats.singleAnchor.components", 1, single.components());
   }

   // ===== 2. ModeRecommender =====

   private static void checkModeRecommender(List<String> failures) {
      // 极小盘 → MAX（锚点少，精确搜索省料）
      ModeRecommender.Recommendation tiny = ModeRecommender.recommend(new NoteStats.Board(3, 2, 0, 0, 3), 3);
      expect(failures, "ModeRecommender.tiny", SolveMode.MAX, tiny.mode());

      // 极小盘但锚点多 → FLASH
      ModeRecommender.Recommendation tinyMany = ModeRecommender.recommend(new NoteStats.Board(6, 1, 0, 0, 6), 6);
      expect(failures, "ModeRecommender.tinyMany", SolveMode.FLASH, tinyMany.mode());

      // 中盘 → PRO
      ModeRecommender.Recommendation mid = ModeRecommender.recommend(new NoteStats.Board(4, 4, 0, 0, 2), 2);
      expect(failures, "ModeRecommender.mid", SolveMode.PRO, mid.mode());

      // 大盘 + 多锚点 → ULTRA（绝不能是 MAX）
      ModeRecommender.Recommendation big = ModeRecommender.recommend(new NoteStats.Board(15, 8, 0, 0, 4), 4);
      expect(failures, "ModeRecommender.big", SolveMode.ULTRA, big.mode());

      // 大盘但锚点少（5×8=40）→ 也应是 ULTRA
      ModeRecommender.Recommendation bigFew = ModeRecommender.recommend(new NoteStats.Board(5, 8, 0, 0, 3), 3);
      expect(failures, "ModeRecommender.bigFew", SolveMode.ULTRA, bigFew.mode());

      // 单锚点 → FLASH 且不推荐（无意义）
      ModeRecommender.Recommendation single = ModeRecommender.recommend(new NoteStats.Board(1, 5, 0, 0, 1), 1);
      expect(failures, "ModeRecommender.single", SolveMode.FLASH, single.mode());

      // 理由不能为空
      if (big.reasons().isEmpty()) {
         failures.add("ModeRecommender.big: 理由为空");
      }

      // isMismatch
      if (!ModeRecommender.isMismatch(SolveMode.FLASH, new NoteStats.Board(15, 8, 0, 0, 4))) {
         failures.add("ModeRecommender.isMismatch: 大盘用极速应该被判定为不匹配");
      }

      if (ModeRecommender.isMismatch(SolveMode.ULTRA, new NoteStats.Board(15, 8, 0, 0, 4))) {
         failures.add("ModeRecommender.isMismatch: 大盘用极奢不该被判定为不匹配");
      }
   }

   // ===== 3. AspectRouteAdvisor =====

   private static void checkAspectRouteAdvisor(List<String> failures) {
      FakeCatalog catalog = new FakeCatalog();
      FakeKnowledge knowledge = new FakeKnowledge();
      // 库存：ignis=1, aqua=2, terra=0

      // 需求 1 个 ignis —— 库存够，不该有缺口
      Map<String, Integer> need1 = new LinkedHashMap<>();
      need1.put("ignis", 1);
      AspectRouteAdvisor.Analysis a1 = AspectRouteAdvisor.analyze(need1, catalog, knowledge);
      expect(failures, "AspectRouteAdvisor.enough.totalMissing", 0, a1.totalMissing());
      expect(failures, "AspectRouteAdvisor.enough.hasGaps", false, a1.hasGaps());

      // 需求 3 个 ignis —— 缺 2 个原色
      Map<String, Integer> need3 = new LinkedHashMap<>();
      need3.put("ignis", 3);
      AspectRouteAdvisor.Analysis a2 = AspectRouteAdvisor.analyze(need3, catalog, knowledge);
      expect(failures, "AspectRouteAdvisor.short.totalMissing", 2, a2.totalMissing());
      expect(failures, "AspectRouteAdvisor.short.leafIgnis", 2, a2.leafShortfall().getOrDefault("ignis", 0));

      // 需求 2 个 terra（terra = aqua + ignis，库存 aqua=2 ignis=1）
      // → 缺 2 个 terra → 需要 2 aqua + 2 ignis → aqua 库存 2 够，ignis 缺 1
      Map<String, Integer> needTerra = new LinkedHashMap<>();
      needTerra.put("terra", 2);
      AspectRouteAdvisor.Analysis a3 = AspectRouteAdvisor.analyze(needTerra, catalog, knowledge);
      expect(failures, "AspectRouteAdvisor.nested.totalMissing", 1, a3.totalMissing());
      expect(failures, "AspectRouteAdvisor.nested.leafIgnis", 1, a3.leafShortfall().getOrDefault("ignis", 0));
      expect(failures, "AspectRouteAdvisor.nested.leafAqua", 0, a3.leafShortfall().getOrDefault("aqua", 0));

      // 顶层缺口与合成路线
      expect(failures, "AspectRouteAdvisor.route.count", 1, a3.routes().size());
      if (!a3.routes().isEmpty()) {
         AspectRouteAdvisor.Route r = a3.routes().get(0);
         expect(failures, "AspectRouteAdvisor.route.target", "terra", r.target());
         expect(failures, "AspectRouteAdvisor.route.count2", 2, r.count());
      }
   }

   // ===== 4. PreFlightCheck =====

   private static void checkPreFlight(List<String> failures) {
      FakeCatalog catalog = new FakeCatalog();
      FakeKnowledge knowledge = new FakeKnowledge();

      // 造一个几何：3 个锚点，每个隔 2 格（中间 1 个空白），全不相关
      // → 3 个连通块，2 个空白。0-1 BFS 算出来每两组的最小空白需求 = 1，
      //    可用空白 = 2 → 够用，不该被拦。
      Map<HexCoord, CellView> cells = new HashMap<>();
      cells.put(new HexCoord(0, 0), CellView.anchor("ignis"));
      cells.put(new HexCoord(2, 0), CellView.anchor("aqua"));
      cells.put(new HexCoord(4, 0), CellView.anchor("terra"));
      cells.put(new HexCoord(1, 0), CellView.free());
      cells.put(new HexCoord(3, 0), CellView.free());

      AspectCosts costs = new AspectCosts(catalog.allAspects(), catalog, knowledge);
      costs.compute();
      SolverContext ctx = SolverContext.build(new FakeNote(cells), costs);
      expect(failures, "PreFlightCheck.ctxValid", true, ctx.valid());

      // ---- 连通预算单测 ----
      // 锚点在 (0,0)/(2,0)/(4,0)，空白在 (1,0)/(3,0)。
      // 最难的一对是 (0,0)↔(4,0)：路径要穿过 (1,0) 和 (3,0) 两个空白 → 需求 2。
      // 可用空白 = 2 → 刚好够，不该被拦。
      ConnectivityBudget.Budget budget = ConnectivityBudget.of(null, new FakeNote(cells));
      expect(failures, "ConnectivityBudget.minBlanks", 2, budget.minBlanksNeeded());
      expect(failures, "ConnectivityBudget.available", 2, budget.availableBlanks());
      expect(failures, "ConnectivityBudget.impossible", false, budget.impossible());

      PreFlightCheck.Report ok = PreFlightCheck.check(ctx.geometry(), costs, Set.of("ignis", "aqua", "terra"));
      expect(failures, "PreFlightCheck.ok.notBlocked", false, ok.blocked());

      // ---- 反例 1：空白格不够（真正无解）----
      // 两个锚点隔 5 格，中间只有 1 个空白 → 最小需求 4 > 可用 1 → 应被拦。
      Map<HexCoord, CellView> far = new HashMap<>();
      far.put(new HexCoord(0, 0), CellView.anchor("ignis"));
      far.put(new HexCoord(5, 0), CellView.anchor("aqua"));
      far.put(new HexCoord(2, 0), CellView.free());
      SolverContext farCtx = SolverContext.build(new FakeNote(far), costs);
      expect(failures, "PreFlightCheck.far.ctxValid", true, farCtx.valid());

      PreFlightCheck.Report blocked = PreFlightCheck.check(farCtx.geometry(), costs, Set.of());
      expect(failures, "PreFlightCheck.far.blocked", true, blocked.blocked());
      expect(failures, "PreFlightCheck.far.advice", "tc4auto.preflight.advice_span", blocked.advice());

      // ---- 反例 2：路径可以穿过已有要素的格子 → 不能误判为无解 ----
      // 两个锚点隔 4 格，中间 1 个空白 + 2 个「已有要素」的固定格。
      // 固定格不需要再填（代价 0），所以最小空白需求 = 1 <= 可用 1 → 能解，
      // 绝不能被「间距过远」误杀。（这正是 1.0.8 初版判据写错的地方。）
      Map<HexCoord, CellView> throughFixed = new HashMap<>();
      throughFixed.put(new HexCoord(0, 0), CellView.anchor("ignis"));
      throughFixed.put(new HexCoord(4, 0), CellView.anchor("aqua"));
      throughFixed.put(new HexCoord(1, 0), CellView.fixed("ignis"));
      throughFixed.put(new HexCoord(2, 0), CellView.free());
      throughFixed.put(new HexCoord(3, 0), CellView.fixed("ignis"));
      ConnectivityBudget.Budget throughBudget = ConnectivityBudget.of(null, new FakeNote(throughFixed));
      expect(failures, "ConnectivityBudget.throughFixed.minBlanks", 1, throughBudget.minBlanksNeeded());
      expect(failures, "ConnectivityBudget.throughFixed.impossible", false, throughBudget.impossible());

      SolverContext throughCtx = SolverContext.build(new FakeNote(throughFixed), costs);
      PreFlightCheck.Report throughReport = PreFlightCheck.check(throughCtx.geometry(), costs, Set.of());
      expect(failures, "PreFlightCheck.throughFixed.notBlocked", false, throughReport.blocked());

      // 锚点不足
      Map<HexCoord, CellView> one = new HashMap<>();
      one.put(new HexCoord(0, 0), CellView.anchor("ignis"));
      SolverContext oneCtx = SolverContext.build(new FakeNote(one), costs);
      // NoteGeometry 在锚点 < 2 时直接 invalid，所以上下文建不出来 —— 这是对的。
      expect(failures, "PreFlightCheck.oneAnchor.ctxInvalid", false, oneCtx.valid());

      // 缺原色（库存全空，但固定格要 ignis）
      FakeKnowledge empty = new FakeKnowledge();
      empty.pool.put("ignis", 0);
      empty.pool.put("aqua", 0);
      empty.pool.put("terra", 0);
      AspectCosts emptyCosts = new AspectCosts(catalog.allAspects(), catalog, empty);
      emptyCosts.compute();
      PreFlightCheck.Report missing = PreFlightCheck.check(ctx.geometry(), emptyCosts, Set.of("ignis"));
      expect(failures, "PreFlightCheck.missing.blocked", true, missing.blocked());
      expect(failures, "PreFlightCheck.missing.advice", "tc4auto.preflight.advice_missing_primal", missing.advice());

      // ---- 回归护栏：锚点要素<b>自带</b>，不该被算成「需要玩家提供」----
      // 造一个盘：2 个锚点（自带 ignis / aqua），中间 1 个空白，没有固定要素。
      // 库存全空 → 如果把锚点要素算进需求，就会误报「缺 ignis」并硬拦；
      // 正确行为是锚点不算需求 → 不该被拦。
      Map<HexCoord, CellView> anchorOnly = new HashMap<>();
      anchorOnly.put(new HexCoord(0, 0), CellView.anchor("ignis"));
      anchorOnly.put(new HexCoord(2, 0), CellView.anchor("aqua"));
      anchorOnly.put(new HexCoord(1, 0), CellView.free());
      SolverContext anchorCtx = SolverContext.build(new FakeNote(anchorOnly), emptyCosts);
      expect(failures, "PreFlightCheck.anchorOnly.ctxValid", true, anchorCtx.valid());
      PreFlightCheck.Report anchorReport = PreFlightCheck.check(anchorCtx.geometry(), emptyCosts, Set.of());
      expect(failures, "PreFlightCheck.anchorOnly.notBlocked", false, anchorReport.blocked());
   }

   // ===== 工具 =====

   private static <T> void expect(List<String> failures, String name, T expected, T actual) {
      if (!java.util.Objects.equals(expected, actual)) {
         failures.add(name + ": 期望 " + expected + "，实际 " + actual);
      }
   }

   // ===== 假实现 =====

   /** 假要素目录：3 个原色 + 1 个复合要素（terra = aqua + ignis）。 */
   private static final class FakeCatalog implements CatalogView {
      private final Map<String, Aspect> byTag = new LinkedHashMap<>();

      FakeCatalog() {
         this.byTag.put("ignis", new Aspect("ignis", true, List.of()));
         this.byTag.put("aqua", new Aspect("aqua", true, List.of()));
         this.byTag.put("terra", new Aspect("terra", false, List.of("aqua", "ignis")));
      }

      List<Aspect> allAspects() {
         return List.copyOf(this.byTag.values());
      }

      @Override
      public Optional<Aspect> find(String tag) {
         return Optional.ofNullable(this.byTag.get(tag));
      }

      @Override
      public boolean areRelatedByTag(String a, String b) {
         // 模拟本体语义：复合要素与它的原料相关。
         Aspect x = this.byTag.get(a);
         Aspect y = this.byTag.get(b);
         if (x == null || y == null) {
            return false;
         }

         return x.components().contains(y.tag()) || y.components().contains(x.tag());
      }
   }

   /** 假知识：固定库存。 */
   private static final class FakeKnowledge implements KnowledgeView {
      final Map<String, Integer> pool = new HashMap<>(Map.of("ignis", 1, "aqua", 2, "terra", 0));

      @Override
      public int pool(Aspect aspect) {
         return this.pool.getOrDefault(aspect.tag(), 0);
      }

      @Override
      public Aspect lookup(String tag) {
         return switch (tag) {
            case "ignis" -> new Aspect("ignis", true, List.of());
            case "aqua" -> new Aspect("aqua", true, List.of());
            case "terra" -> new Aspect("terra", false, List.of("aqua", "ignis"));
            default -> null;
         };
      }
   }

   /** 假笔记。 */
   private record FakeNote(Map<HexCoord, CellView> cells) implements NoteView {
      @Override
      public Map<HexCoord, CellView> cells() {
         return this.cells;
      }
   }
}
