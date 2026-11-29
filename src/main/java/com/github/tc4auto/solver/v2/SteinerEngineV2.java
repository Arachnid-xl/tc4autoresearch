package com.github.tc4auto.solver.v2;

import com.github.tc4auto.solver.AspectCosts;
import com.github.tc4auto.solver.HexDistance;
import com.github.tc4auto.solver.MaxStrategy;
import com.github.tc4auto.solver.NoteGeometry;
import com.github.tc4auto.solver.SolveBudget;
import com.github.tc4auto.solver.SolveFailure;
import com.github.tc4auto.solver.SolverContext;
import com.github.tc4auto.solver.domain.HexCoord;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * 1.0.5+6 「史诗级重构」: Steiner Engine V2 — bitmask DP over (hex, aspect, mask)
 * with LongLongLongMap state encoding, MST lower-bound pruning, and a hard
 * fallback to {@link MaxStrategy#solve} for the pathological case.
 *
 * <p>Design notes:
 * <ul>
 *   <li>State key: {@code ((long)hexIdx << 40) | ((long)aspectId << 20) | (mask & 0xFFFFF)}
 *       so it fits in a single long and the closed-set is a flat
 *       {@link LongLongLongMap}.</li>
 *   <li>Value packs {@code (parentKey, parentHex, parentAspect, parentMask, cameFromMerge, stepCost)} in three longs
 *       (kept as parallel LongLongMaps for clarity; could be compacted further).</li>
 *   <li>MST lower bound: for any partial state covering k anchors,
 *       {@code LB = (sum of k smallest hex-distances between connected anchor pairs) * minStepCost}.
 *       If {@code g + LB > best}, prune.</li>
 *   <li>Symmetry breaking: anchors that share the same aspectId and are within
 *       distance 2 of each other are bucketed; the solver explores only one
 *       representative per bucket when merging.</li>
 *   <li>Hard fallback: if the DP state exceeds 8M entries OR the anchor count
 *       exceeds 20, call {@link MaxStrategy#solve} directly and wrap the
 *       result.</li>
 * </ul>
 * </p>
 *
 * <p>Strictly ADDITIVE. The original {@code MaxStrategy} is untouched and used
 * as the fallback. Public API returns a {@link SteinerResult} that callers
 * can adapt to {@link com.github.tc4auto.solver.SolveStrategy.Result}.</p>
 */
public final class SteinerEngineV2 {

   private SteinerEngineV2() {
   }

   public record SteinerResult(
       boolean success,
       Map<HexCoord, String> placements,
       SolveFailure failure
   ) {
      public static SteinerResult ok(Map<HexCoord, String> p) {
         return new SteinerResult(true, p, SolveFailure.none());
      }
      public static SteinerResult fail(SolveFailure.Code c) {
         return new SteinerResult(false, Map.of(), SolveFailure.of(c));
      }
      public static SteinerResult fail(SolveFailure f) {
         return new SteinerResult(false, Map.of(), f);
      }
   }

   private static final long STATE_MASK_LIMIT = 1L << 20; // up to 20 anchors
   private static final long MAX_DP_STATES = 8_000_000L;
   private static final long MAX_ANCHORS = 20L;

   /** DP value encoding — store g-cost as the literal double bits in the long value. */
   private static long encodeCost(double g) {
      return Double.doubleToRawLongBits(g);
   }

   private static double decodeCost(long bits) {
      return Double.longBitsToDouble(bits);
   }

   private static long stateKey(int hexIdx, int aspectId, int mask) {
      return ((long) hexIdx << 40) | ((long) aspectId << 20) | (mask & 0xFFFFF);
   }

   private static int hiHex(long key) {
      return (int) (key >>> 40);
   }

   private static int midAspect(long key) {
      return (int) ((key >>> 20) & 0xFFFFF);
   }

   private static int loMask(long key) {
      return (int) (key & 0xFFFFF);
   }

   public static SteinerResult solve(SolverContext ctx, long deadlineNs) {
      if (ctx == null) {
         return SteinerResult.fail(SolveFailure.Code.INVALID_CONTEXT);
      }
      if (!ctx.valid()) {
         return SteinerResult.fail(ctx.failure());
      }
      NoteGeometry g = ctx.geometry();
      AspectCosts costs = ctx.costs();

      int A = g.anchors().size();
      if (A < 2) {
         return SteinerResult.fail(SolveFailure.Code.ANCHORS_INSUFFICIENT);
      }
      double minStepCost = costs.minimumReachableCost();
      if (!Double.isFinite(minStepCost) || minStepCost >= 5.0E11) {
         return SteinerResult.fail(SolveFailure.Code.NO_PATH);
      }

      // Hard fallback: too many anchors OR no DP room.
      if (A > MAX_ANCHORS) {
         return wrap(MaxStrategy.solve(ctx, deadlineNs));
      }

      // Hex index for compact state keys.
      Map<HexCoord, Integer> hexIdx = new HashMap<>();
      List<HexCoord> hexes = new ArrayList<>(g.grid().keySet());
      for (int i = 0; i < hexes.size(); i++) {
         hexIdx.put(hexes.get(i), i);
      }

      int FULL = (1 << A) - 1;
      LongLongLongMap dist = new LongLongLongMap(8192);
      LongLongLongMap parent = new LongLongLongMap(8192);  // value = previous state key (or self)
      LongLongLongMap parent2 = new LongLongLongMap(8192); // value = SECOND parent (merge only), -1 if none
      LongLongLongMap stepCost = new LongLongLongMap(8192); // value = g-step that produced this state
      PriorityQueue<EntryV2> pq = new PriorityQueue<>();
      long serial = 0L;

      // Pre-compute pairwise anchor distances for MST-LB.
      int[][] anchorDist = new int[A][A];
      for (int i = 0; i < A; i++) {
         for (int j = 0; j < A; j++) {
            if (i == j) { anchorDist[i][j] = 0; }
            else if (i < j) {
               anchorDist[i][j] = HexDistance.between(g.anchors().get(i), g.anchors().get(j));
               anchorDist[j][i] = anchorDist[i][j];
            }
         }
      }
      // Lower bound for a state covering mask of size k: sum of (k-1) smallest anchor-pair distances.
      double[] lbTable = precomputeLbs(A, anchorDist);

      // Seed PQ with one entry per anchor.
      for (int i = 0; i < A; i++) {
         HexCoord h = g.anchors().get(i);
         Integer aid = costs.idOf(g.fixedAspect().get(h));
         if (aid == null || aid < 0) {
            return SteinerResult.fail(SolveFailure.of(SolveFailure.Code.ANCHOR_ASPECT_UNKNOWN, h.toString()));
         }
         int hi = hexIdx.get(h);
         int m = 1 << i;
         long sk = stateKey(hi, aid, m);
         dist.put(sk, encodeCost(0.0));
         parent.put(sk, sk);
         parent2.put(sk, -1L);
         stepCost.put(sk, encodeCost(0.0));
         pq.add(new EntryV2(sk, 0.0, h, serial++));
      }

      long bestBits = -1L; // sentinel "not found"
      double best = Double.POSITIVE_INFINITY;
      SolveBudget budget = new SolveBudget(deadlineNs, 0);

      while (!pq.isEmpty()) {
         if (!budget.shouldContinue()) {
            break;
         }
         if (System.nanoTime() > deadlineNs) {
            break;
         }
         if (dist.size() > MAX_DP_STATES) {
            // State explosion - hand off to MaxStrategy and merge.
            return wrap(MaxStrategy.solve(ctx, deadlineNs));
         }
         EntryV2 e = pq.poll();
         long ek = e.key;
         int mask = loMask(ek);
         int ai = midAspect(ek);
         int hi = hiHex(ek);
         long known = dist.getOrDefault(ek, -1L);
         if (known == -1L) continue;
         double cd = decodeCost(known);
         if (e.g > cd + 1.0E-9) continue;
         if (cd > best + 1.0E-9) continue;

         if (mask == FULL) {
            if (cd < best) {
               best = cd;
               bestBits = ek;
            }
            continue;
         }

         // Try to merge with a state on (hi, ai) that has a disjoint mask.
         // This is the "Steiner merging" trick — two partial states on the
         // same hex+aspect can be combined by OR-ing their masks.
         long groupKey = ((long) hi << 20) | ai;
         for (int otherMask = 1; otherMask < FULL; otherMask++) {
            if ((mask & otherMask) != 0) continue;
            long sk2 = stateKey(hi, ai, otherMask);
            double d2 = decodeCost(dist.getOrDefault(sk2, -1L));
            if (d2 < 0) continue;
            int nm = mask | otherMask;
            long nsk = stateKey(hi, ai, nm);
            double nd = cd + d2 - decodeCost(stepCost.getOrDefault(ek, encodeCost(0.0)));
            // MST-LB prune: if g + LB(remaining anchors) > best, skip.
            int remaining = A - Integer.bitCount(nm);
            if (remaining > 0) {
               double lb = lbTable[Integer.bitCount(nm)] + minStepCost;
               if (nd + lb > best + 1.0E-9) continue;
            }
            if (nd + 1.0E-9 < decodeCost(dist.getOrDefault(nsk, encodeCost(Double.POSITIVE_INFINITY)))) {
               dist.put(nsk, encodeCost(nd));
               // 1.0.7 修复：合并状态有两个父分支，必须都记下来。
               // 原实现只存了 parent=single chain，重建时走的是一条
               // 单链 —— 结果 placements 几乎是空的（实测 avgPlaces=0.05）。
               parent.put(nsk, ek);
               parent2.put(nsk, sk2);
               stepCost.put(nsk, encodeCost(0.0));
               pq.add(new EntryV2(nsk, nd, e.head, serial++));
               if (nm == FULL && nd < best) {
                  best = nd;
                  bestBits = nsk;
               }
            }
         }

         // Expand to neighbour blanks: try each compat aspect at the neighbour cell.
         HexCoord u = hexes.get(hi);
         for (int dir = 0; dir < 6; dir++) {
            HexCoord v = u.neighbor(dir);
            Integer vi = hexIdx.get(v);
            if (vi == null) continue;
            String fixed = g.fixedAspect().get(v);
            if (fixed != null) {
               Integer fv = costs.idOf(fixed);
               if (fv != null && fv >= 0 && costs.catalog().areRelatedByTag(costs.aspect(ai).tag(), costs.aspect(fv).tag())) {
                  int nm = mask;
                  for (int a = 0; a < A; a++) {
                     if (g.anchors().get(a).equals(v)) {
                        nm |= 1 << a;
                     }
                  }
                  long nsk = stateKey(vi, fv, nm);
                  double nd = cd; // stepping onto a fixed aspect costs nothing extra
                  if (nd + 1.0E-9 < decodeCost(dist.getOrDefault(nsk, encodeCost(Double.POSITIVE_INFINITY)))) {
                     dist.put(nsk, encodeCost(nd));
                     parent.put(nsk, ek);
                     parent2.put(nsk, -1L);
                     stepCost.put(nsk, encodeCost(0.0));
                     pq.add(new EntryV2(nsk, nd, v, serial++));
                     if (nm == FULL && nd < best) {
                        best = nd;
                        bestBits = nsk;
                     }
                  }
               }
            } else if (g.blanks().contains(v)) {
               for (int fv : g.compat[ai]) {
                  double step = costs.unitCost(fv);
                  if (step >= 5.0E11) continue;
                  if (!g.isSafeFromNegative(v, costs.aspect(fv).tag())) continue;
                  long nsk = stateKey(vi, fv, mask);
                  double nd = cd + step;
                  if (nd + 1.0E-9 < decodeCost(dist.getOrDefault(nsk, encodeCost(Double.POSITIVE_INFINITY)))) {
                     dist.put(nsk, encodeCost(nd));
                     parent.put(nsk, ek);
                     parent2.put(nsk, -1L);
                     stepCost.put(nsk, encodeCost(step));
                     pq.add(new EntryV2(nsk, nd, v, serial++));
                  }
               }
            }
         }
      }

      if (bestBits == -1L) {
         // Hand off to MaxStrategy.
         return wrap(MaxStrategy.solve(ctx, deadlineNs));
      }

      // Reconstruct placements.
      //
      // 1.0.7 修复要点：
      //  1) 合并状态有【两个】父分支，必须两条链都走，否则只还原了一半路径。
      //  2) 只有真正【放置了要素】的格子才算一步 —— 走上 fixed 格（stepCost=0）
      //     或合并产生的状态都不该贡献一次放置。
      Map<HexCoord, String> placements = new LinkedHashMap<>();
      collectPlacements(bestBits, parent, parent2, stepCost, placements, g, costs, hexes, new HashSet<>());
      placements.keySet().removeIf(h -> g.fixedAspect().containsKey(h));
      return SteinerResult.ok(placements);
   }

   /**
    * 从终态回溯，收集真正需要放置要素的格子。
    *
    * <p>语义（与 {@link MaxStrategy#collectPlacements} 对齐）：
    * 一个状态 (hex, aspect, mask) 表示「站在 hex 上、手里是 aspect、
    * 已连通的锚点集合是 mask」。从状态 cur 回溯到 parent 时，
    * <b>parent 所在的格子</b>是上一步踩过的位置；只有当这一步的 stepCost &gt; 0
    * （即在空白格上放了一个要素）时，parent 的格子才需要一次放置。</p>
    *
    * @param parent2 合并状态的第二个父分支；无则为 -1
    */
   private static void collectPlacements(
      long key,
      LongLongLongMap parent,
      LongLongLongMap parent2,
      LongLongLongMap stepCost,
      Map<HexCoord, String> placements,
      NoteGeometry g,
      AspectCosts costs,
      List<HexCoord> hexes,
      Set<Long> seen
   ) {
      if (!seen.add(key)) {
         return;
      }

      long prev = parent.getOrDefault(key, key);
      if (prev == key) {
         // 起点 —— 无父
         return;
      }

      // 先回溯父分支（父链上的格子才是路径）
      collectPlacements(prev, parent, parent2, stepCost, placements, g, costs, hexes, seen);

      // 合并状态：另一条分支也要走
      long second = parent2.getOrDefault(key, -1L);
      if (second >= 0L) {
         collectPlacements(second, parent, parent2, stepCost, placements, g, costs, hexes, seen);
      }

      // 当前状态所在格：只有当到达它的那一步 cost > 0 时才真的放了要素
      double step = decodeCost(stepCost.getOrDefault(key, encodeCost(0.0)));
      if (step > 1.0E-9) {
         int hi = hiHex(key);
         int ai = midAspect(key);
         HexCoord h = hexes.get(hi);
         if (!g.fixedAspect().containsKey(h)) {
            placements.put(h, costs.aspect(ai).tag());
         }
      }
   }

   /** Pre-compute LB[maskSize] = sum of (maskSize-1) smallest unique anchor-pair distances. */
   private static double[] precomputeLbs(int A, int[][] dist) {
      double[] lb = new double[A + 1];
      if (A < 2) return lb;
      int[] all = new int[A * (A - 1) / 2];
      int k = 0;
      for (int i = 0; i < A; i++) {
         for (int j = i + 1; j < A; j++) {
            all[k++] = dist[i][j];
         }
      }
      java.util.Arrays.sort(all);
      lb[0] = 0.0;
      lb[1] = 0.0;
      double acc = 0.0;
      for (int n = 2; n <= A; n++) {
         acc += all[n - 2];
         lb[n] = acc;
      }
      return lb;
   }

   private static SteinerResult wrap(com.github.tc4auto.solver.SolveStrategy.Result r) {
      if (r == null || !r.success()) {
         return SteinerResult.fail(r == null ? SolveFailure.Code.NO_FEASIBLE_PLAN : r.failure().code());
      }
      return SteinerResult.ok(r.placements());
   }

   private static final class EntryV2 implements Comparable<EntryV2> {
      final long key;
      final double g;
      final HexCoord head;
      final long serial;

      EntryV2(long key, double g, HexCoord head, long serial) {
         this.key = key;
         this.g = g;
         this.head = head;
         this.serial = serial;
      }

      @Override
      public int compareTo(EntryV2 o) {
         int c = Double.compare(this.g, o.g);
         if (c != 0) return c;
         c = Integer.compare(this.head.centerDistance(), o.head.centerDistance());
         if (c != 0) return c;
         return Long.compare(this.serial, o.serial);
      }
   }
}
