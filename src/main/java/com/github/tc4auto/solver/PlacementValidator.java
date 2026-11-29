package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.HexCoord;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 1.0.7: 放置结果校验器。
 *
 * <p><b>为什么需要</b>：求解器有好几套引擎（v1 A*、v2 双向 A*、Steiner DP、
 * Max Dijkstra），它们的「成功」判定各不相同 —— 有的只看搜索是否收敛，
 * 有的只看是否找到 FULL mask。如果某套引擎因为重构/剪枝的 bug 产出了
 * <b>不连通</b> 的放置集合，游戏里表现为「解算成功但笔记没解开」。</p>
 *
 * <p>本类按本体规则复现连通性判定：
 * <ul>
 *   <li>锚点格自带要素；</li>
 *   <li>固定要素格自带要素；</li>
 *   <li>放置的格子按放置的要素参与连通；</li>
 *   <li>两格相邻时，若要素「相关」（areRelatedByTag）则可互相导通；</li>
 *   <li>负片格不可通行。</li>
 * </ul>
 * 校验不通过的结果一律视为失败 —— 宁可报失败，也不给玩家一个假的「成功」。
 */
public final class PlacementValidator {
   private PlacementValidator() {
   }

   /**
    * 校验放置集合是否真的把所有锚点连成一张网。
    *
    * @return true = 连通且合法；false = 不连通 / 有非法放置
    */
   public static boolean isValid(SolverContext ctx, Map<HexCoord, String> placements) {
      if (ctx == null || !ctx.valid()) {
         return false;
      }

      NoteGeometry g = ctx.geometry();
      AspectCosts costs = ctx.costs();

      // 1) 每个锚点都必须属于同一个连通分量
      List<HexCoord> anchors = g.anchors();
      if (anchors.size() < 2) {
         return false;
      }

      // 2) 建立「格 -> 要素」的最终视图（fixed 覆盖 blank；放置填 blank）
      Map<HexCoord, String> aspectAt = new HashMap<>(g.fixedAspect());

      for (Map.Entry<HexCoord, String> e : placements.entrySet()) {
         HexCoord h = e.getKey();
         String tag = e.getValue();
         if (tag == null || h == null) {
            return false;
         }

         // 不能放在负片格 / 棋盘外 / 已有固定要素的格子上
         if (!g.blanks().contains(h)) {
            return false;
         }

         Integer aid = costs.idOf(tag);
         if (aid == null || aid < 0) {
            return false;
         }

         aspectAt.put(h, tag);
      }

      // 3) 从第一个锚点做 BFS，只走「相关要素相邻」的边
      Set<HexCoord> seen = new HashSet<>();
      ArrayDeque<HexCoord> queue = new ArrayDeque<>();
      HexCoord start = anchors.get(0);
      seen.add(start);
      queue.add(start);

      while (!queue.isEmpty()) {
         HexCoord cur = queue.removeFirst();
         String curAspect = aspectAt.get(cur);
         if (curAspect == null) {
            continue;
         }

         for (int d = 0; d < 6; d++) {
            HexCoord nb = cur.neighbor(d);
            if (seen.contains(nb)) {
               continue;
            }

            String nbAspect = aspectAt.get(nb);
            if (nbAspect == null) {
               // 空白 / 负片 / 棋盘外 —— 不可通行
               continue;
            }

            if (costs.catalog().areRelatedByTag(curAspect, nbAspect)) {
               seen.add(nb);
               queue.add(nb);
            }
         }
      }

      // 4) 所有锚点都必须在同一个连通分量里
      for (HexCoord a : anchors) {
         if (!seen.contains(a)) {
            return false;
         }
      }

      return true;
   }

   /**
    * 过滤出「确实连通」的候选解。
    * <p>用于在多个候选之间挑选 —— 无效的直接淘汰，避免拿假的成功去比成本。</p>
    */
   public static SolveStrategy.Result keepIfValid(
      SolverContext ctx, SolveStrategy.Result candidate, SolveStrategy.Result fallback
   ) {
      if (candidate != null && candidate.success() && isValid(ctx, candidate.placements())) {
         return candidate;
      }

      return fallback;
   }
}
