package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 1.0.8：解算前置体检（pre-flight check）。
 *
 * <p><b>为什么</b>：解算失败最常见的两种原因是「锚点不够」「要素不够」。
 * 但玩家只有在<b>解算跑完（可能好几秒）之后</b>才知道结果，白等一场。
 * 本类做一次<b>纯逻辑、零搜索</b>的前置体检，几毫秒内就能告诉玩家：
 * 「这张笔记根本连不上」或「你缺 3 个 ignis，合成也补不上」。</p>
 *
 * <p><b>体检项</b>：</p>
 * <ol>
 *   <li><b>锚点数量</b> —— 少于 2 个则无需解算。</li>
 *   <li><b>连通块数</b> —— 已经连通则无需解算。</li>
 *   <li><b>连通预算</b> —— 用 0-1 BFS 算出「连通各组锚点最少要填几个空白格」，
 *       若这个下界已经超过棋盘上的空白格总数，则<b>数学上不可能</b>连通。</li>
 *   <li><b>要素可达性</b> —— 把需要玩家提供的固定要素展开到原色，检查原色是否拿得到。</li>
 * </ol>
 *
 * <p><b>关于连通预算判据的严谨性</b>：路径可以穿过已经有要素的格子
 * （锚点格 / 固定格不需要再填，代价 0），只有空白格要花代价 1。
 * 所以「最少要填几个空白格」才是真正的约束 —— 而不是简单的两点间距离。
 * 详见 {@link ConnectivityBudget}。</p>
 *
 * <p><b>保守性</b>：预算只算格子数，不校验「该格子能放什么要素才能连上邻居」，
 * 所以它是<b>下界</b>。下界都超了 → 必然无解（安全拦截）；
 * 下界没超 → 不一定能解，但那时不拦，交给搜索去试（避免误杀）。</p>
 */
public final class PreFlightCheck {
   private PreFlightCheck() {
   }

   /**
    * 体检结论。
    *
    * @param verdict 结论等级
    * @param reasons 原因（每条都是可直接展示给玩家的一句话 / lang key）
    * @param advice 建议动作（lang key）
    * @param board 棋盘统计
    * @param analysis 要素缺口分析（可能为空）
    */
   public record Report(Verdict verdict, List<String> reasons, String advice, NoteStats.Board board, AspectRouteAdvisor.Analysis analysis) {
      public Report {
         reasons = reasons == null ? List.of() : List.copyOf(reasons);
      }

      public boolean ok() {
         return this.verdict == Verdict.OK;
      }

      public boolean blocked() {
         return this.verdict == Verdict.BLOCKED;
      }

      /** 值得给建议但不一定拦得住（比如要素要合成）。 */
      public boolean needsAdvice() {
         return this.verdict != Verdict.OK;
      }
   }

   /** 体检结论等级。 */
   public enum Verdict {
      /** 可以解算。 */
      OK,
      /** 建议先补要素 / 换档位（不拦，但值得提醒）。 */
      ADVISED,
      /** 不可能成功（数学上连不上 / 锚点不足 / 原色拿不到）。 */
      BLOCKED
   }

   /**
    * 执行前置体检。
    *
    * @param geometry 几何信息（可为空 —— 为空时只做基础检查）
    * @param costs 要素成本（含目录与知识）
    * @param requiredAspectTags 本次解算需要用到的要素（可为空）
    */
   public static Report check(NoteGeometry geometry, AspectCosts costs, Set<String> requiredAspectTags) {
      List<String> reasons = new ArrayList<>();
      NoteStats.Board board = NoteStats.EMPTY;

      if (geometry == null || costs == null) {
         return new Report(PreFlightCheck.Verdict.ADVISED, List.of("tc4auto.preflight.no_context"), "tc4auto.preflight.advice_generic", board, null);
      }

      NoteGeometry g = geometry;
      board = new NoteStats.Board(
         g.anchors().size(),
         g.blanks().size(),
         g.fixedAspect().size(),
         g.negativeAspect().size(),
         g.anchorComponentCount()
      );

      // ---- 1. 锚点数量 ----
      int anchors = g.anchors().size();
      if (anchors < 2) {
         reasons.add("tc4auto.preflight.too_few_anchors");
         return new Report(PreFlightCheck.Verdict.BLOCKED, List.copyOf(reasons), "tc4auto.preflight.advice_anchors", board, null);
      }

      // ---- 2. 连通块数 ----
      int components = g.anchorComponentCount();
      if (components <= 1) {
         reasons.add("tc4auto.preflight.already_linked");
         return new Report(PreFlightCheck.Verdict.BLOCKED, List.copyOf(reasons), "tc4auto.preflight.advice_already_linked", board, null);
      }

      // ---- 3. 连通预算（空白格够不够）----
      //
      // 1.0.8 初版这里用的是「最远两组距离 d > 空白格数 + 1」——
      // 那个判据是错的：路径可以穿过已经有要素的锚点/固定格（不需要再填），
      // 于是明明能解的盘会被误判成「几何上无解」而硬拦掉。
      // 现在改成 0-1 BFS 算「真正的最小空白格需求」，只有下界都超了才拦。
      ConnectivityBudget.Budget budget = ConnectivityBudget.of(g, null);
      if (budget.impossible()) {
         reasons.add("tc4auto.preflight.span_too_wide");
         return new Report(PreFlightCheck.Verdict.BLOCKED, List.copyOf(reasons), "tc4auto.preflight.advice_span", board, null);
      }

      // ---- 4. 要素可达性 ----
      AspectRouteAdvisor.Analysis analysis = null;
      if (requiredAspectTags != null && !requiredAspectTags.isEmpty()) {
         Map<String, Integer> need = new LinkedHashMap<>();

         for (String tag : requiredAspectTags) {
            if (tag != null && !tag.isEmpty()) {
               need.merge(tag, 1, Integer::sum);
            }
         }

         analysis = AspectRouteAdvisor.analyze(need, costs.catalog(), costs.knowledge());
      }

      Verdict verdict = PreFlightCheck.Verdict.OK;
      String advice = "tc4auto.preflight.advice_generic";

      if (analysis != null && analysis.hasGaps()) {
         // 原色拿不到 —— 数学上无解，硬拦。
         if (!analysis.leafShortfall().isEmpty()) {
            boolean allSynthesizable = true;

            for (AspectRouteAdvisor.Gap gap : analysis.gaps()) {
               if (!gap.synthesizable()) {
                  allSynthesizable = false;
                  break;
               }
            }

            if (!allSynthesizable) {
               reasons.add("tc4auto.preflight.missing_primal");
               verdict = PreFlightCheck.Verdict.BLOCKED;
               advice = "tc4auto.preflight.advice_missing_primal";
            } else {
               // 可以合成 —— 只是提醒要耗墨水。
               reasons.add("tc4auto.preflight.needs_synthesis");
               verdict = PreFlightCheck.Verdict.ADVISED;
               advice = "tc4auto.preflight.advice_synthesis";
            }
         }
      }

      return new Report(verdict, List.copyOf(reasons), advice, board, analysis);
   }

   /**
    * 判断某个复合要素的两个原料是否<b>都是原色</b>（一步就能合成）。
    *
    * <p>用于 UI 上标注「合成路线深度」。</p>
    */
   public static int routeDepth(CatalogView catalog, String tag) {
      if (catalog == null || tag == null) {
         return 0;
      }

      int depth = 0;
      Set<String> visited = new java.util.HashSet<>();
      String cur = tag;

      while (depth < AspectRouteAdvisor.MAX_DEPTH && visited.add(cur)) {
         Aspect a = catalog.find(cur).orElse(null);
         if (a == null || a.primal() || !a.canSynthesize()) {
            break;
         }

         List<String> comps = a.components();
         if (comps.size() < 2) {
            break;
         }

         // 走更「深」的那一支
         int d0 = routeDepth(catalog, comps.get(0));
         int d1 = routeDepth(catalog, comps.get(1));
         cur = d0 >= d1 ? comps.get(0) : comps.get(1);
         depth++;
      }

      return depth;
   }

   /**
    * 1.0.8：造一个「只带要素缺口分析」的体检报告。
    *
    * <p>用于解算已经跑完、但最后发现要素不够的场景 ——
    * 此时没有再跑一次体检的必要，只需要把缺口分析挂上去给建议卡用。</p>
    */
   public static PreFlightCheck.Report reportOf(NoteGeometry geometry, AspectRouteAdvisor.Analysis analysis) {
      NoteStats.Board board = geometry == null
         ? NoteStats.EMPTY
         : new NoteStats.Board(
            geometry.anchors().size(),
            geometry.blanks().size(),
            geometry.fixedAspect().size(),
            geometry.negativeAspect().size(),
            geometry.anchorComponentCount()
         );

      if (analysis == null) {
         return new PreFlightCheck.Report(PreFlightCheck.Verdict.ADVISED, List.of(), "tc4auto.preflight.advice_generic", board, null);
      }

      // 缺原色 = 硬拦；只是要合成 = 提醒。
      Verdict verdict = analysis.leafShortfall().isEmpty()
         ? PreFlightCheck.Verdict.ADVISED
         : PreFlightCheck.Verdict.BLOCKED;
      String advice = analysis.leafShortfall().isEmpty()
         ? "tc4auto.preflight.advice_synthesis"
         : "tc4auto.preflight.advice_missing_primal";
      List<String> reasons = new ArrayList<>();

      if (analysis.leafShortfall().isEmpty()) {
         reasons.add("tc4auto.preflight.needs_synthesis");
      } else {
         reasons.add("tc4auto.preflight.missing_primal");
      }

      return new PreFlightCheck.Report(verdict, List.copyOf(reasons), advice, board, analysis);
   }

   /**
    * 1.0.8：给已有的体检报告补上要素缺口分析。
    */
   public static PreFlightCheck.Report withAnalysis(PreFlightCheck.Report pre, AspectRouteAdvisor.Analysis analysis) {
      if (pre == null) {
         return null;
      }

      return new PreFlightCheck.Report(pre.verdict(), pre.reasons(), pre.advice(), pre.board(), analysis);
   }
}
