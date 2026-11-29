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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * 1.0.7 「模式强化」: 离线对比工具 —— 在合成棋盘上跑四个档位，
 * 量化对比「成功率」与「要素消耗」。
 *
 * <p>用途：
 * <ul>
 *   <li>验证 ULTRA 确实是成功率与成本双第一的档位</li>
 *   <li>回归测试：改算法后对比历史基线</li>
 * </ul>
 *
 * <p>运行方式（不需要 Minecraft，只依赖 solver 层）：
 * {@code java -cp <jar> com.github.tc4auto.solver.SolverBenchmark}</p>
 */
public final class SolverBenchmark {
   private SolverBenchmark() {
   }

   public static void main(String[] args) {
      int cases = args.length > 0 ? Integer.parseInt(args[0]) : 200;
      long budgetScale = args.length > 1 ? Long.parseLong(args[1]) : 1L;
      int difficulty = args.length > 2 ? Integer.parseInt(args[2]) : 0;
      System.out.println("TC4Auto solver benchmark — " + cases + " cases, budget x" + budgetScale
         + ", difficulty " + difficulty + " (0=微型 1=简单 2=中等 3=困难)");
      System.out.println();

      // 固定要素表：一个原初 + 若干可合成要素，覆盖真实游戏的拓扑。
      List<Aspect> aspects = buildAspects();
      CatalogView catalog = new BenchCatalog(aspects);
      KnowledgeView knowledge = new BenchKnowledge(aspects);

      SolveMode[] modes = SolveMode.values();
      int[] success = new int[modes.length];
      int[] failures = new int[modes.length];
      long[] totalPlaces = new long[modes.length];
      long[] totalMs = new long[modes.length];
      int[] bestWins = new int[modes.length];
      int solvableUnderBudget = 0;
      int unsolvable = 0;
      // paired[m][o] = m 与 o 都成功的案例数
      // pairedPlaces[m][o] = 这些案例上 m 的放置数 - o 的放置数（累计）
      int[][] paired = new int[modes.length][modes.length];
      long[][] pairedPlaces = new long[modes.length][modes.length];

      long seed = 20261031L;
      Random rng = new Random(seed);
      int skipped = 0;

      for (int c = 0; c < cases; c++) {
         NoteView note = randomNote(rng, c, difficulty);
         SolverContext ctx = SolverContext.build(note, costCtx(aspects, catalog, knowledge));
         if (!ctx.valid()) {
            skipped++;
            continue;
         }

         // 进度输出（诊断用）—— 每 10 例打一次
         if (c % 10 == 0) {
            System.out.printf("  case %d/%d  anchors=%d blanks=%d%n",
               c, cases, ctx.geometry().anchors().size(), ctx.geometry().blanks().size());
            System.out.flush();
         }

         SolveStrategy.Result[] results = new SolveStrategy.Result[modes.length];
         int best = Integer.MAX_VALUE;
         long bestPlaces = Long.MAX_VALUE;

         for (int m = 0; m < modes.length; m++) {
            long t0 = System.nanoTime();
            SolveStrategy.Result r = ModeRunner.run(ctx, modes[m], SearchLimits.defaults(), budgetFor(modes[m], budgetScale), 1L);
            long dt = (System.nanoTime() - t0) / 1000000L;
            results[m] = r;
            totalMs[m] += dt;
            long budget = budgetFor(modes[m], budgetScale);

            // 预算超支诊断：任何一个档位跑出预算 3 倍以上就是失控
            if (dt > budget * 3L) {
               System.out.printf("  [OVERRUN] case=%d mode=%s took %dms (budget %dms)%n", c, modes[m].name(), dt, budget);
            }

            if (r.success()) {
               success[m]++;
               long places = r.placements().size();
               totalPlaces[m] += places;
               if (places < bestPlaces) {
                  bestPlaces = places;
                  best = m;
               }
            } else {
               failures[m]++;
            }
         }

         if (best < Integer.MAX_VALUE) {
            bestWins[best]++;
         }

         // 配对质量比较：只在【双方都成功】的案例上比 avgPlaces。
         // 否则会出现幸存者偏差 —— 失败的模式不进统计，平均值虚高。
         for (int m = 0; m < modes.length; m++) {
            for (int o = 0; o < modes.length; o++) {
               if (m == o) {
                  continue;
               }

               if (results[m] != null && results[m].success()
                  && results[o] != null && results[o].success()) {
                  paired[m][o]++;
                  pairedPlaces[m][o] += results[m].placements().size() - results[o].placements().size();
               }
            }
         }

         // 失败案例复核：真的无解，还是引擎不够强？
         // 做法：用「大预算 + 全引擎 + 多次重启」再试一次。
         // 如果这样能解出来，说明是可解的，之前的失败是引擎/预算问题。
         if (success[0] < cases || success[modes.length - 1] < cases) {
            boolean allFailed = true;
            for (int m = 0; m < modes.length; m++) {
               if (results[m] != null && results[m].success()) {
                  allFailed = false;
                  break;
               }
            }

            if (allFailed) {
               SolveStrategy.Result oracle = ModeRunner.run(
                  ctx, SolveMode.ULTRA, SearchLimits.defaults(), 60_000L, 999_331L);
               if (oracle.success()) {
                  solvableUnderBudget++;
               } else {
                  unsolvable++;
                  System.out.printf("  [UNSOLVABLE] case %d (anchors=%d)%n",
                     c, ctx.geometry().anchors().size());
               }
            }
         }
      }

      int validCases = cases - skipped;
      System.out.println("mode      success   rate     avgPlaces  avgMs");
      System.out.println("------------------------------------------------------------");
      for (int m = 0; m < modes.length; m++) {
         double rate = validCases > 0 ? (double)success[m] / validCases * 100.0 : 0.0;
         double avgPlaces = success[m] > 0 ? (double)totalPlaces[m] / success[m] : 0.0;
         double avgMs = validCases > 0 ? (double)totalMs[m] / validCases : 0.0;
         System.out.printf(
            "%-9s %5d/%-4d %6.1f%%  %9.2f  %6.1f%n",
            modes[m].name(), success[m], validCases, rate, avgPlaces, avgMs
         );
      }

      System.out.println();
      System.out.printf("valid cases: %d (skipped %d invalid)%n", validCases, skipped);
      System.out.println("failure analysis:");
      System.out.printf("  solvable with a much larger budget : %d%n", solvableUnderBudget);
      System.out.printf("  genuinely unsolvable               : %d%n", unsolvable);

      System.out.println();
      System.out.println("paired quality (vs each mode, only on cases BOTH solved)");
      System.out.println("  negative = fewer placements = better");
      for (int m = 0; m < modes.length; m++) {
         for (int o = 0; o < modes.length; o++) {
            if (m == o || paired[m][o] == 0) {
               continue;
            }

            double diff = (double)pairedPlaces[m][o] / paired[m][o];
            String verdict = diff < -0.05 ? "BETTER" : (diff > 0.05 ? "worse" : "same");
            System.out.printf("  %-6s vs %-6s : %+7.2f placements  (%s, n=%d)%n",
               modes[m].name(), modes[o].name(), diff, verdict, paired[m][o]);
         }
      }

      System.out.println();
      System.out.println("best-placement wins (fewest placements):");
      for (int m = 0; m < modes.length; m++) {
         System.out.printf("  %-9s %d%n", modes[m].name(), bestWins[m]);
      }
   }

   private static long budgetFor(SolveMode mode, long scale) {
      long base = switch (mode) {
         case FLASH -> 200L;
         case PRO -> 1000L;
         case MAX -> 3000L;
         case ULTRA -> 8000L;
      };
      return Math.max(20L, base / Math.max(1L, scale));
   }

   // ------------------------------------------------------------------
   // 合成棋盘
   // ------------------------------------------------------------------

   private static NoteView randomNote(Random rng, int idx) {
      return randomNote(rng, idx, 0);
   }

   private static NoteView randomNote(Random rng, int idx, int difficulty) {
      // 网格尺寸也按难度分级 —— 难度 3（微型）用 3×3~5×5 的极小网格，
      // 专门测「小棋盘」场景：小笔记上锚点少、空白少，
      // 容易触发搜索空间的边界情况（比如找不到目标组件、放置数溢出等）。
      int w;
      int h;

      switch (difficulty) {
         case 0 -> {
            w = 3 + rng.nextInt(3);
            h = 3 + rng.nextInt(3);
         }
         case 1 -> {
            w = 4 + rng.nextInt(3);
            h = 4 + rng.nextInt(3);
         }
         case 2 -> {
            w = 6 + rng.nextInt(5);
            h = 6 + rng.nextInt(5);
         }
         default -> {
            w = 9 + rng.nextInt(5);
            h = 9 + rng.nextInt(5);
         }
      }

      Map<HexCoord, CellView> cells = new HashMap<>();

      for (int q = 0; q < w; q++) {
         for (int r = 0; r < h; r++) {
            cells.put(new HexCoord(q, r), CellView.free());
         }
      }

      // 锚点数按难度分级
      // difficulty=0 微型 (3×3~5×5): 2-3 锚点
      // difficulty=1 简单 (4×4~6×6): 2-4 锚点
      // difficulty=2 中等 (6×6~10×10): 5-8 锚点
      // difficulty=3 困难 (9×9~13×13): 9-14 锚点
      int maxAnchors = Math.max(2, (w * h) / 3);
      int anchors = switch (difficulty) {
         case 0 -> 2 + rng.nextInt(2);
         case 1 -> 2 + rng.nextInt(3);
         case 2 -> 5 + rng.nextInt(4);
         default -> 9 + rng.nextInt(6);
      };

      anchors = Math.min(anchors, maxAnchors);
      List<HexCoord> placed = new ArrayList<>();
      List<HexCoord> all = new ArrayList<>(cells.keySet());

      for (int i = 0; i < anchors; i++) {
         HexCoord anchorHex = all.get(rng.nextInt(all.size()));
         if (placed.contains(anchorHex)) {
            continue;
         }

         placed.add(anchorHex);
         cells.put(anchorHex, CellView.anchor("aer"));
      }

      // 固定要素格 —— 小棋盘上按比例减少，否则会挤占空白导致无解
      int fixed = rng.nextInt(Math.min(5, Math.max(1, all.size() / 4)));
      for (int i = 0; i < fixed; i++) {
         HexCoord fixedHex = all.get(rng.nextInt(all.size()));
         if (!placed.contains(fixedHex)) {
            cells.put(fixedHex, CellView.fixed("aqua"));
         }
      }

      // 负片格 —— 让搜索必须绕路，考验寻路器的鲁棒性
      // 小棋盘上负片很容易把唯一的通路堵死，所以比例压低。
      int negatives = rng.nextInt(difficulty == 0 ? 2 : 3);
      for (int i = 0; i < negatives; i++) {
         HexCoord negHex = all.get(rng.nextInt(all.size()));
         if (!placed.contains(negHex) && !cells.get(negHex).isFixed()) {
            cells.put(negHex, CellView.blocked("ignis"));
         }
      }

      return () -> cells;
   }

   // ------------------------------------------------------------------
   // 要素表 / 目录 / 知识
   // ------------------------------------------------------------------

   private static List<Aspect> buildAspects() {
      List<Aspect> list = new ArrayList<>();
      list.add(new Aspect("aer", true, List.of()));
      list.add(new Aspect("aqua", true, List.of()));
      list.add(new Aspect("ignis", true, List.of()));
      list.add(new Aspect("terra", true, List.of()));
      // 复合要素 —— 让 areRelatedByTag 有真实拓扑
      list.add(new Aspect("aerAqua", false, List.of("aer", "aqua")));
      list.add(new Aspect("aquaIgnis", false, List.of("aqua", "ignis")));
      list.add(new Aspect("ignisTerra", false, List.of("ignis", "terra")));
      list.add(new Aspect("terraAer", false, List.of("terra", "aer")));
      return list;
   }

   /** 要素关系：原初 ↔ 复合 相关，复合之间也相关（宽松但有结构）。 */
   static final class BenchCatalog implements CatalogView {
      private final Map<String, Aspect> byTag = new HashMap<>();

      BenchCatalog(List<Aspect> aspects) {
         for (Aspect a : aspects) {
            this.byTag.put(a.tag(), a);
         }
      }

      @Override
      public Optional<Aspect> find(String tag) {
         return Optional.ofNullable(this.byTag.get(tag));
      }

      @Override
      public boolean areRelatedByTag(String tagA, String tagB) {
         Aspect a = this.byTag.get(tagA);
         Aspect b = this.byTag.get(tagB);
         if (a == null || b == null) {
            return false;
         }

         // 原初要素只能与由它合成的复合要素相关（真实游戏的拓扑）
         if (a.primal() && b.primal()) {
            return false;
         }

         if (a.primal()) {
            return containsComponent(b, tagA);
         }

         if (b.primal()) {
            return containsComponent(a, tagB);
         }

         // 复合之间：共享任一原初即视为相关
         return sharesPrimal(a, b);
      }

      private static boolean containsComponent(Aspect compound, String primalTag) {
         return compound.components().contains(primalTag);
      }

      private static boolean sharesPrimal(Aspect a, Aspect b) {
         for (String c : a.components()) {
            if (b.components().contains(c)) {
               return true;
            }
         }

         return false;
      }
   }

   /** 玩家持有全部原初要素 + 少量复合要素。 */
   static final class BenchKnowledge implements KnowledgeView {
      private final Map<String, Aspect> byTag = new HashMap<>();

      BenchKnowledge(List<Aspect> aspects) {
         for (Aspect a : aspects) {
            this.byTag.put(a.tag(), a);
         }
      }

      @Override
      public int pool(Aspect aspect) {
         return this.byTag.containsKey(aspect.tag()) ? 8 : 0;
      }

      @Override
      public Aspect lookup(String tag) {
         return this.byTag.get(tag);
      }
   }

   private static AspectCosts costCtx(List<Aspect> aspects, CatalogView catalog, KnowledgeView knowledge) {
      AspectCosts costs = new AspectCosts(aspects, catalog, knowledge);
      costs.compute();
      return costs;
   }
}
