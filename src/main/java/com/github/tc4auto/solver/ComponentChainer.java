package com.github.tc4auto.solver;

import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.solver.domain.HexCoord;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 1.0.7 「模式强化」: 统一的组件链接引擎（v1 / v2 双实现）。
 *
 * <p>四个求解模式（FLASH / PRO / ULTRA / MAX）共用同一套「把锚点组件逐个连起来」
 * 的骨架，区别只在寻路引擎与重试策略：</p>
 *
 * <ul>
 *   <li>FLASH —— v1 单向 A*，零重启，一次出解</li>
 *   <li>PRO   —— v1 单向 A* + 多次随机重启</li>
 *   <li>ULTRA —— v2 双向 A* / JPS 寻路 + 多重重启 + 连通兜底</li>
 *   <li>MAX   —— 状态空间精确 Dijkstra（SteinerEngineV2 / MaxStrategy）</li>
 * </ul>
 *
 * <p>关键点：v2 引擎（{@link com.github.tc4auto.solver.v2.PathEngineV2}）此前
 * 从未被主流程调用 —— 1.0.5+6 的「史诗级重构」写了引擎却忘了接线。
 * 本类把 v2 真正接入，作为 ULTRA 的主力寻路器。</p>
 */
public final class ComponentChainer {
   private ComponentChainer() {
   }

   /** 寻路后端。 */
   public enum Engine {
      /** v1 ProPathSearch：成熟稳定，单向 A*。 */
      V1,
      /** v2 PathEngineV2：双向 A* + JPS + 置换表，速度与成功率都更好。 */
      V2
   }

   /**
    * 把所有锚点组件连接成一张可行解。
    *
    * @param engine      寻路后端
    * @param pro         是否启用 PRO 级随机化（打散方向顺序、候选要素截断）
    * @param seed        随机种子
    * @param deadlineNs  绝对截止时间
    */
   public static SolveStrategy.Result chain(
      SolverContext ctx,
      Engine engine,
      boolean pro,
      long seed,
      long deadlineNs,
      SearchLimits limits
   ) {
      if (ctx == null) {
         return SolveStrategy.Result.fail(SolveFailure.Code.INVALID_CONTEXT);
      }

      if (!ctx.valid()) {
         return SolveStrategy.Result.fail(ctx.failure());
      }

      NoteGeometry g = ctx.geometry();
      List<Set<HexCoord>> todo = new ArrayList<>();

      for (Set<HexCoord> c : g.components()) {
         todo.add(new HashSet<>(c));
      }

      Random rng = new Random(seed);
      LinkedHashMap<HexCoord, String> placements = new LinkedHashMap<>();
      int totalExpansions = 0;

      while (countAnchorComponents(todo, g) > 1) {
         if (Thread.currentThread().isInterrupted()) {
            return SolveStrategy.Result.fail(SolveFailure.Code.CANCELLED, totalExpansions);
         }

         if (System.nanoTime() > deadlineNs) {
            return SolveStrategy.Result.fail(SolveFailure.Code.TIMEOUT, totalExpansions);
         }

         Set<HexCoord> big = chooseBigComponent(todo, g);
         Set<HexCoord> bestOther = null;
         int bestGeo = Integer.MAX_VALUE;

         for (Set<HexCoord> c : todo) {
            if (c != big && g.isAnchorComponent(c)) {
               int d = HexDistance.setToSet(big, c);
               if (d < bestGeo) {
                  bestGeo = d;
                  bestOther = c;
               } else if (d == bestGeo && rng.nextBoolean()) {
                  bestOther = c;
               }
            }
         }

         if (bestOther == null) {
            return SolveStrategy.Result.fail(SolveFailure.Code.NO_TARGET_COMPONENT, totalExpansions);
         }

         List<HexCoord> path;
         List<String> aspects;

         if (engine == Engine.V2) {
            com.github.tc4auto.solver.v2.PathEngineV2.PathResultV2 v2 =
               com.github.tc4auto.solver.v2.PathEngineV2.findPath(
                  ctx, big, bestOther, placements, rng, deadlineNs, pro, limits);
            if (!v2.found()) {
               // v2 失败 -> 立刻用 v1 兜底（同一份剩余预算），保证不劣于 v1 单独跑。
               ProPathSearch.PathResult v1 =
                  ProPathSearch.findAStarPath(ctx, big, bestOther, placements, rng, deadlineNs, pro, limits);
               if (!v1.found()) {
                  return SolveStrategy.Result.fail(v1.failure(), totalExpansions);
               }

               path = new ArrayList<>(v1.path().size());
               aspects = new ArrayList<>(v1.path().size());
               for (ProPathSearch.Placement p : v1.path()) {
                  path.add(p.hex());
                  aspects.add(p.aspect());
               }
            } else {
               path = new ArrayList<>(v2.path().size());
               aspects = new ArrayList<>(v2.path().size());
               for (com.github.tc4auto.solver.v2.PathEngineV2.PathPlacement p : v2.path()) {
                  path.add(p.hex());
                  aspects.add(p.aspect());
               }
            }
         } else {
            ProPathSearch.PathResult v1 =
               ProPathSearch.findAStarPath(ctx, big, bestOther, placements, rng, deadlineNs, pro, limits);
            if (!v1.found()) {
               return SolveStrategy.Result.fail(v1.failure(), totalExpansions);
            }

            path = new ArrayList<>(v1.path().size());
            aspects = new ArrayList<>(v1.path().size());
            for (ProPathSearch.Placement p : v1.path()) {
               path.add(p.hex());
               aspects.add(p.aspect());
            }
         }

         for (int i = 0; i < path.size(); i++) {
            placements.put(path.get(i), aspects.get(i));
         }

         big.addAll(bestOther);

         for (HexCoord h : path) {
            big.add(h);
         }

         todo.remove(bestOther);
      }

      return SolveStrategy.Result.ok(placements, totalExpansions);
   }

   static int countAnchorComponents(List<Set<HexCoord>> comps, NoteGeometry g) {
      int n = 0;

      for (Set<HexCoord> c : comps) {
         if (g.isAnchorComponent(c)) {
            n++;
         }
      }

      return n;
   }

   /**
    * 选最大的锚点组件作为生长主体。
    * <p>同大小时取「边界格更多」的那个 —— 边界多的组件更难连，
    * 先连它能显著提高整体成功率。</p>
    */
   static Set<HexCoord> chooseBigComponent(List<Set<HexCoord>> todo, NoteGeometry g) {
      Set<HexCoord> best = null;
      int bestBoundary = -1;

      for (Set<HexCoord> c : todo) {
         if (g.isAnchorComponent(c)) {
            int size = c.size();
            int boundary = boundaryCount(c);

            if (best == null || size > best.size() || (size == best.size() && boundary > bestBoundary)) {
               best = c;
               bestBoundary = boundary;
            }
         }
      }

      return best;
   }

   private static int boundaryCount(Set<HexCoord> c) {
      int n = 0;

      for (HexCoord h : c) {
         for (int d = 0; d < 6; d++) {
            if (!c.contains(h.neighbor(d))) {
               n++;
            }
         }
      }

      return n;
   }
}
