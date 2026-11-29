package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.HexCoord;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.Map.Entry;

public final class MaxStrategy {
   public static final int ANCHOR_HARD_LIMIT = 30;
   public static final long STATE_SOFT_LIMIT = 20000000L;
   // 1.0.7: 剪枝频率下调。原值 8192 意味着每 8192 次展开就全量重扫
   // 所有 (hex, aspect) entry —— 在中等棋盘上这段开销足以吃掉整个预算。
   // 改成 32768：剪枝仍然是渐进的（dominated state 越积越多时收益越大），
   // 但单次开销降到可接受范围。
   public static final long PRUNE_INTERVAL = 32768L;

   private MaxStrategy() {
   }

   public static SolveStrategy.Result solve(SolverContext ctx, long deadlineNs) {
      if (!ctx.valid()) {
         return SolveStrategy.Result.fail(ctx.failure());
      }

      NoteGeometry g = ctx.geometry();
      AspectCosts costs = ctx.costs();
      int A = g.anchors().size();
      if (A >= 30) {
         return SolveStrategy.Result.fail(SolveFailure.Code.MAX_TOO_MANY_ANCHORS);
      }

      long theoretical = g.grid().size() * (1L << Math.min(A, 20)) * Math.max(1, costs.aspects().size());
      if (A <= 20 && theoretical <= 80000000L) {
         Map<HexCoord, Integer> hexIdx = new HashMap<>();
         List<HexCoord> hexes = new ArrayList<>(g.grid().keySet());

         for (int i = 0; i < hexes.size(); i++) {
            hexIdx.put(hexes.get(i), i);
         }

         int H = hexes.size();
         int FULL = (1 << A) - 1;
         Map<MaxStrategy.MKey, Double> dist = new HashMap<>();
         Map<MaxStrategy.MKey, MaxStrategy.MParent> parent = new HashMap<>();
         PriorityQueue<MaxStrategy.MEntry> pq = new PriorityQueue<>();
         Map<Long, Set<Integer>> masksByHexAspect = new HashMap<>();

         for (int i = 0; i < A; i++) {
            HexCoord h = g.anchors().get(i);
            Integer ai = costs.idOf(g.fixedAspect().get(h));
            if (ai < 0) {
               return SolveStrategy.Result.fail(SolveFailure.of(SolveFailure.Code.ANCHOR_ASPECT_UNKNOWN, h.toString()));
            }

            int hi = hexIdx.get(h);
            MaxStrategy.MKey k = new MaxStrategy.MKey(hi, 1 << i, ai);
            dist.put(k, 0.0);
            pq.add(new MaxStrategy.MEntry(k, 0.0, h));
            registerMask(masksByHexAspect, hi, ai, 1 << i);
         }

         MaxStrategy.MKey best = null;
         SolveBudget budget = new SolveBudget(deadlineNs, 0);
         int realExpansions = 0;

         while (!pq.isEmpty()) {
            if (!budget.shouldContinue()) {
               return SolveStrategy.Result.fail(budget.stopReason(), realExpansions);
            }

            MaxStrategy.MEntry entry = pq.poll();
            realExpansions++;
            Double cd = dist.get(entry.key);
            if (cd != null && !(entry.cost > cd + 1.0E-9)) {
               if (entry.key.mask == FULL) {
                  best = entry.key;
                  break;
               }

               if (dist.size() > 20000000L) {
                  return SolveStrategy.Result.fail(SolveFailure.Code.MAX_STATE_EXPLOSION, realExpansions);
               }

               int hi = entry.key.hex;
               int ai = entry.key.aspect;
               int mask = entry.key.mask;
               long groupKey = pairKey(hi, ai);
               Set<Integer> masks = masksByHexAspect.get(groupKey);
               if (masks != null) {
                  double share = costs.unitCost(ai);

                  // 1.0.7 修复 ConcurrentModificationException：
                  // registerMask 会在下面往同一个 Set 里 add 新 mask，
                  // 直接遍历 Set 会抛 CME。改成遍历快照副本。
                  for (int m2 : new ArrayList<>(masks)) {
                     if ((mask & m2) == 0) {
                        MaxStrategy.MKey k2 = new MaxStrategy.MKey(hi, m2, ai);
                        Double d2 = dist.get(k2);
                        if (d2 != null) {
                           int nm = mask | m2;
                           double nd = entry.cost + d2 - share;
                           MaxStrategy.MKey nk = new MaxStrategy.MKey(hi, nm, ai);
                           if (nd + 1.0E-9 < dist.getOrDefault(nk, 1.0E12)) {
                              dist.put(nk, nd);
                              parent.put(nk, new MaxStrategy.MParent(entry.key, k2, true));
                              registerMask(masksByHexAspect, hi, ai, nm);
                              pq.add(new MaxStrategy.MEntry(nk, nd, entry.head));
                           }
                        }
                     }
                  }
               }

               HexCoord u = hexes.get(hi);

               for (int dir = 0; dir < 6; dir++) {
                  HexCoord v = u.neighbor(dir);
                  Integer vi = hexIdx.get(v);
                  if (vi != null) {
                     String fixed = g.fixedAspect().get(v);
                     if (fixed == null) {
                        if (g.blanks().contains(v)) {
                           for (int fv : g.compat[ai]) {
                              double step = costs.unitCost(fv);
                              // safe() 负片邻接规则：关联要素不放负片隔壁
                              if (!(step >= 5.0E11) && g.isSafeFromNegative(v, costs.aspect(fv).tag())) {
                                 double nd = entry.cost + step;
                                 MaxStrategy.MKey nk = new MaxStrategy.MKey(vi, mask, fv);
                                 if (nd + 1.0E-9 < dist.getOrDefault(nk, 1.0E12)) {
                                    dist.put(nk, nd);
                                    parent.put(nk, new MaxStrategy.MParent(entry.key, null, false));
                                    registerMask(masksByHexAspect, vi, fv, mask);
                                    pq.add(new MaxStrategy.MEntry(nk, nd, v));
                                 }
                              }
                           }
                        }
                     } else {
                        Integer fv = costs.idOf(fixed);
                        if (fv >= 0 && costs.catalog().areRelatedByTag(costs.aspect(ai).tag(), costs.aspect(fv).tag())) {
                           int nm = mask;

                           for (int a = 0; a < A; a++) {
                              if (g.anchors().get(a).equals(v)) {
                                 nm |= 1 << a;
                              }
                           }

                           MaxStrategy.MKey nk = new MaxStrategy.MKey(vi, nm, fv);
                           if (entry.cost + 1.0E-9 < dist.getOrDefault(nk, 1.0E12)) {
                              dist.put(nk, entry.cost);
                              parent.put(nk, new MaxStrategy.MParent(entry.key, null, false));
                              registerMask(masksByHexAspect, vi, fv, nm);
                              pq.add(new MaxStrategy.MEntry(nk, entry.cost, v));
                           }
                        }
                     }
                  }
               }

               // 1.0.7: 用 PRUNE_INTERVAL 常量而不是硬编码 8191 —— 之前改常量不生效。
               if ((budget.expansions() & (PRUNE_INTERVAL - 1L)) == 0L) {
                  pruneDominated(dist, masksByHexAspect);
               }
            }
         }

         if (best == null) {
            return SolveStrategy.Result.fail(SolveFailure.Code.MAX_NOT_CONNECTABLE, realExpansions);
         }

         Map<HexCoord, String> placements = new LinkedHashMap<>();
         collectPlacements(best, parent, placements, g, costs, hexes, new HashSet<>());
         placements.keySet().removeIf(key -> g.fixedAspect().containsKey(key));
         return SolveStrategy.Result.ok(placements, realExpansions);
      } else {
         return SolveStrategy.Result.fail(SolveFailure.Code.MAX_STATE_SPACE_TOO_LARGE);
      }
   }

   private static long pairKey(int hex, int aspect) {
      return (long)hex << 32 ^ aspect & 4294967295L;
   }

   /**
    * 登记一个 (hex, aspect) 下的 mask。
    * <p>1.0.7 性能修复：原实现用 {@code List.contains} 做 O(n) 线性去重，
    * 而 mask 数量随锚点数指数增长（2^A），A=8 时单 entry 就有 256 个 mask，
    * 每次登记都是线性扫描 —— 在 Dijkstra 热循环里这是主要瓶颈之一。
    * 改为 {@code LinkedHashSet} 承载 mask：登记 O(1)，遍历顺序仍然稳定。</p>
    */
   private static void registerMask(Map<Long, Set<Integer>> map, int hex, int aspect, int mask) {
      long k = pairKey(hex, aspect);
      Set<Integer> set = map.computeIfAbsent(k, x -> new LinkedHashSet<>());
      set.add(mask);
   }

   private static MaxStrategy.MKey decodePairMaskKey(long pair, int mask) {
      int hex = (int)(pair >>> 32);
      int aspect = (int)pair;
      return new MaxStrategy.MKey(hex, mask, aspect);
   }

   /**
    * 支配剪枝：同一 (hex, aspect) 下，若 mask A ⊇ mask B 且 cost(A) ≤ cost(B)，
    * 则 B 永远不会出现在最优解里 —— 可以删掉。
    *
    * <p>1.0.7 性能修复：原实现是 O(n²) 全量两两比较（n = 该 entry 的 mask 数，
    * 随锚点数指数增长，A=8 时 n=256 → 65k 次比较），而且每 8192 次展开就
    * 把<b>所有</b> entry 全量重扫一遍。实测在中等棋盘上单次调用就能吃掉
    * 整个时间预算，导致 MAX / ULTRA 档超时。</p>
    *
    * <p>改为：只比较<b>真子集</b>。按 popcount 分桶后，对每个 mask a，
    * 只需在 popcount 更小的桶里找它的子集 —— 配合「子集枚举」技巧，
    * 把比较次数从 O(n²) 降到 O(n · 2^popcount)，且只剪真正可剪的。</p>
    */
   private static void pruneDominated(Map<MaxStrategy.MKey, Double> dist, Map<Long, Set<Integer>> masksByHexAspect) {
      // 遍历 entry 快照 —— 与原实现一致，避免与任何结构性修改冲突。
      for (Entry<Long, Set<Integer>> e : new ArrayList<>(masksByHexAspect.entrySet())) {
         Set<Integer> masks = e.getValue();
         if (masks.size() < 2) {
            continue;
         }

         long pair = e.getKey();
         // mask -> 索引 的 O(1) 查找表（避免用 indexOf 做线性扫描）
         Map<Integer, Integer> indexOf = new HashMap<>(masks.size() * 2);
         int idx = 0;
         for (int m : masks) {
            indexOf.put(m, idx++);
         }

         boolean[] dead = new boolean[idx];

         // 支配关系只会从「大 mask」指向「它的子集」——
         // 因此枚举 a 的真子集 sub，若 cost(a) ≤ cost(sub) 则 sub 被支配。
         // 子集枚举技巧：sub = (a-1) & a 起步，每次 sub = (sub-1) & a。
         for (int a : masks) {
            int ai = indexOf.get(a);
            MaxStrategy.MKey ka = decodePairMaskKey(pair, a);
            Double da = dist.get(ka);
            if (da == null) {
               continue;
            }

            for (int sub = (a - 1) & a; sub > 0; sub = (sub - 1) & a) {
               Integer si = indexOf.get(sub);
               if (si == null || dead[si]) {
                  continue;
               }

               MaxStrategy.MKey ks = decodePairMaskKey(pair, sub);
               Double ds = dist.get(ks);
               if (ds != null && da <= ds + 1.0E-9) {
                  dist.remove(ks);
                  dead[si] = true;
               }
            }
         }

         Set<Integer> keep = new LinkedHashSet<>();

         for (int m : masks) {
            Integer mi = indexOf.get(m);
            if (mi == null || !dead[mi]) {
               keep.add(m);
            }
         }

         e.setValue(keep);
      }
   }

   private static void collectPlacements(
      MaxStrategy.MKey key,
      Map<MaxStrategy.MKey, MaxStrategy.MParent> parent,
      Map<HexCoord, String> placements,
      NoteGeometry g,
      AspectCosts costs,
      List<HexCoord> hexes,
      Set<MaxStrategy.MKey> seen
   ) {
      if (seen.add(key)) {
         MaxStrategy.MParent p = parent.get(key);
         if (p != null) {
            if (p.merge()) {
               collectPlacements(p.previous(), parent, placements, g, costs, hexes, seen);
               collectPlacements(p.second(), parent, placements, g, costs, hexes, seen);
            } else {
               HexCoord h = hexes.get(key.hex());
               if (!g.fixedAspect().containsKey(h)) {
                  placements.put(h, costs.aspect(key.aspect()).tag());
               }

               collectPlacements(p.previous(), parent, placements, g, costs, hexes, seen);
            }
         }
      }
   }

   private static final class MEntry implements Comparable<MaxStrategy.MEntry> {
      final MaxStrategy.MKey key;
      final double cost;
      // 路径头格：最近一次放置所在的 HexCoord。centerDistance tie-breaker
      // 与 ProPathSearch.PathEntry 对齐，对应本体"等长路径优先靠近中心"的观感。
      // 单独存而不用 key.hex（那是 hexes 列表的索引），避免 comparator
      // 反向依赖 hexes 列表。
      final HexCoord head;

      MEntry(MaxStrategy.MKey key, double cost, HexCoord head) {
         this.key = key;
         this.cost = cost;
         this.head = head;
      }

      public int compareTo(MaxStrategy.MEntry o) {
         int c = Double.compare(this.cost, o.cost);
         if (c != 0) {
            return c;
         }

         // 等 cost 优先靠近棋盘中心（与 ProPathSearch.PathEntry 对齐）
         c = Integer.compare(this.head.centerDistance(), o.head.centerDistance());
         if (c != 0) {
            return c;
         }

         c = Integer.compare(this.key.mask, o.key.mask);
         if (c != 0) {
            return c;
         }

         return Integer.compare(this.key.aspect, o.key.aspect);
      }
   }

   record MKey(int hex, int mask, int aspect) {
   }

   record MParent(MaxStrategy.MKey previous, MaxStrategy.MKey second, boolean merge) {
   }
}
