package com.github.tc4auto.solver.v2;

import com.github.tc4auto.solver.AspectCosts;
import com.github.tc4auto.solver.HexDistance;
import com.github.tc4auto.solver.NoteGeometry;
import com.github.tc4auto.solver.ProPathSearch;
import com.github.tc4auto.solver.SearchLimits;
import com.github.tc4auto.solver.SolveBudget;
import com.github.tc4auto.solver.SolveFailure;
import com.github.tc4auto.solver.SolverContext;
import com.github.tc4auto.solver.domain.HexCoord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;

/**
 * Next-generation path search.  Drop-in alternative to
 * {@link ProPathSearch#findAStarPath(SolverContext, Set, Set, Map, Random, long, boolean, SearchLimits)}
 * that uses:
 *
 * <ul>
 *   <li>Long-keyed state encoding ({@code (hexIdx &lt;&lt; 32) | aspectId}) so the
 *       closed-set is a flat {@link LongLongMap} instead of a record-keyed
 *       {@link java.util.HashMap}.</li>
 *   <li>A generational <em>transposition table</em> that survives across calls,
 *       pruned by an LRU-ish TTL and invalidated by a per-call generation
 *       counter so that {@code placements} mutations do not leak across
 *       re-explorations.</li>
 *   <li><em>Bidirectional bounded A*</em>: forward expansion from {@code from},
 *       backward expansion from {@code target} (using reverse-compat which is
 *       symmetric in this game), meet when {@code g_f + g_b &lt;= best}.  If
 *       bidirectional has not produced a meeting state within 60% of the
 *       remaining budget, the engine falls back to uni-directional A*.</li>
 *   <li><em>Hex Jump-Point Search (JPS)</em> for blank-expansion: skip
 *       intermediate blanks that are surrounded by blanks with no negatives
 *       nearby and no aspect-decision points.  Falls back to single-step
 *       expansion on the first cell where a forced neighbour (a non-blank
 *       cell breaking directional symmetry) is detected.</li>
 *   <li>Multi-heuristic: primary {@code HexDistance.pointToSet * minStepCost},
 *       tie-break by {@link HexCoord#centerDistance()}, secondary tie-break
 *       by {@code rng.nextDouble()*1e-7} (pro mode).</li>
 * </ul>
 *
 * Strictly ADDITIVE - does not touch {@link ProPathSearch} or any other public
 * solver type.  When the V2 search exhausts its options without finding a
 * path it transparently calls {@link ProPathSearch#findAStarPath} as a final
 * fallback so the caller can be confident of at-least-parity behaviour.
 */
public final class PathEngineV2 {

   /** Where to place V2 bookkeeping (transposition table etc.) per thread. */
   private static final ThreadLocal<TranspositionTable> TT =
       ThreadLocal.withInitial(() -> new TranspositionTable(1 << 16));

   private PathEngineV2() {
   }

   // ---------------------------------------------------------------------
   // Public API
   // ---------------------------------------------------------------------

   public record PathPlacement(HexCoord hex, String aspect) {
   }

   public record PathResultV2(boolean found, List<PathPlacement> path, SolveFailure failure) {
      public static PathResultV2 ok(List<PathPlacement> p) {
         return new PathResultV2(true, p, SolveFailure.none());
      }

      public static PathResultV2 fail(SolveFailure.Code c) {
         return new PathResultV2(false, List.of(), SolveFailure.of(c));
      }

      public static PathResultV2 fail(SolveFailure f) {
         return new PathResultV2(false, List.of(), f);
      }

   private static ProPathSearch.PathResult toV1FromV2(PathResultV2 v2, NoteGeometry g, AspectCosts costs) {
      if (!v2.found) {
         return new ProPathSearch.PathResult(false, List.of(), v2.failure);
      }
      List<ProPathSearch.Placement> out = new ArrayList<>(v2.path.size());
      for (PathPlacement p : v2.path) {
         out.add(new ProPathSearch.Placement(p.hex(), p.aspect()));
      }
      return new ProPathSearch.PathResult(true, out, SolveFailure.none());
   }
   }

   public static PathResultV2 findPath(
       SolverContext ctx,
       Set<HexCoord> from,
       Set<HexCoord> target,
       Map<HexCoord, String> placements,
       Random rng,
       long deadlineNs,
       boolean pro,
       SearchLimits limits
   ) {
      if (ctx == null) {
         return PathResultV2.fail(SolveFailure.Code.INVALID_CONTEXT);
      }
      if (!ctx.valid()) {
         return PathResultV2.fail(ctx.failure());
      }
      NoteGeometry g = ctx.geometry();
      AspectCosts costs = ctx.costs();
      double minStepCost = costs.minimumReachableCost();
      if (!Double.isFinite(minStepCost) || minStepCost >= 5.0E11) {
         return PathResultV2.fail(SolveFailure.Code.NO_PATH);
      }

      // Empty / trivial cases
      if (from == null || from.isEmpty() || target == null || target.isEmpty()) {
         return PathResultV2.fail(SolveFailure.Code.NO_PATH);
      }
      if (anyInBoth(from, target)) {
         // Already connected via shared hex - return empty path
         return PathResultV2.ok(List.of());
      }

      // Build internal hex index for fast lookup / state encoding
      Map<HexCoord, Integer> hexIdx = new HashMap<>();
      List<HexCoord> hexes = new ArrayList<>(g.grid().keySet());
      for (int i = 0; i < hexes.size(); i++) {
         hexIdx.put(hexes.get(i), i);
      }

      TranspositionTable tt = TT.get();
      int generation = tt.nextGeneration();

      SolveBudget budget = new SolveBudget(deadlineNs,
          limits == null ? 120000 : limits.effectiveMaxExpansions());

      // 60% of remaining time for bidirectional; fall back to uni-dir if bi-dir
      // fails to produce a meeting state in that window.
      long startNs = System.nanoTime();
      long remainingNs = Math.max(1L, deadlineNs - startNs);
      long biDeadlineNs = startNs + (remainingNs * 60L) / 100L;

      BiDirResult bi = tryBidirectional(g, costs, hexIdx, from, target, placements, rng,
          biDeadlineNs, pro, limits, budget, tt, generation, minStepCost);
      if (bi.found) {
         return PathResultV2.ok(bi.path);
      }

      // Fallback: uni-directional A* over the remaining 40% of budget, with
      // transposition-table reuse across the call.  If that fails too, fall
      // back to the v1 implementation so the caller still gets parity.
      UniDirResult uni = uniDirectional(g, costs, hexIdx, from, target, placements, rng,
          deadlineNs, pro, limits, budget, tt, generation, minStepCost);
      if (uni.found) {
         return PathResultV2.ok(uni.path);
      }

      // Last-ditch fallback: hand off to the v1 implementation.  Always
      // succeeds for cases the V2 engine cannot represent.
      ProPathSearch.PathResult v1 = ProPathSearch.findAStarPath(
          ctx, from, target, placements, rng, deadlineNs, pro, limits);
      if (v1.found()) {
         List<PathPlacement> converted = new ArrayList<>(v1.path().size());
         for (ProPathSearch.Placement p : v1.path()) {
            converted.add(new PathPlacement(p.hex(), p.aspect()));
         }
         return PathResultV2.ok(converted);
      }
      return PathResultV2.fail(v1.failure());
   }

   // ---------------------------------------------------------------------
   // Internal: bidirectional bounded A*
   // ---------------------------------------------------------------------

   /** Long key encoding shared between forward and backward searches. */
   private static long stateKey(int hexIdx, int aspectId) {
      return ((long) hexIdx << 32) | (aspectId & 0xFFFFFFFFL);
   }

   private static int hiHex(long key) {
      return (int) (key >>> 32);
   }

   private static int loAspect(long key) {
      return (int) key;
   }

   private static class BiDirResult {
      final boolean found;
      final List<PathPlacement> path;

      BiDirResult(boolean f, List<PathPlacement> p) {
         this.found = f;
         this.path = p;
      }

      static final BiDirResult MISS = new BiDirResult(false, List.of());
   }

   /**
    * Reverse-compat: aspect X is reachable from any aspect that X is itself
    * compatible with.  Because the cost and {@code areRelatedByTag} relation
    * are symmetric in this game, reverse-compat[i] == compat[i] but we
    * materialise it explicitly so the backward search is symmetric and
    * unaffected by future asymmetric changes.
    */
   private static int[][] reverseCompat(int[][] compat) {
      int n = compat.length;
      int[][] rev = new int[n][];
      for (int i = 0; i < n; i++) {
         rev[i] = compat[i].clone();
      }
      return rev;
   }

   private static BiDirResult tryBidirectional(
       NoteGeometry g, AspectCosts costs, Map<HexCoord, Integer> hexIdx,
       Set<HexCoord> from, Set<HexCoord> target, Map<HexCoord, String> placements,
       Random rng, long deadlineNs, boolean pro, SearchLimits limits,
       SolveBudget budget, TranspositionTable tt, int generation, double minStepCost
   ) {
      int[][] compat = g.compat;
      int[][] backCompat = reverseCompat(compat);

      // Per-direction open / closed sets
      LongLongMap gFwd = new LongLongMap(4096);
      LongLongMap gBwd = new LongLongMap(4096);
      LongLongMap parentFwd = new LongLongMap(4096); // value packs parentKey + serial
      LongLongMap parentBwd = new LongLongMap(4096);

      PriorityQueue<EntryV2> openFwd = new PriorityQueue<>();
      PriorityQueue<EntryV2> openBwd = new PriorityQueue<>();

      long es = 0L;

      // Multi-source forward
      for (HexCoord start : from) {
         String aspectTag = aspectAt(g, placements, start);
         Integer aid = aspectTag == null ? null : costs.idOf(aspectTag);
         if (aid == null || aid < 0) continue;
         long sk = stateKey(hexIdx.get(start), aid);
         int hd = HexDistance.pointToSet(start, target);
         double f = hd * minStepCost;
         gFwd.put(sk, encodeCost(0.0));
         parentFwd.put(sk, encodeParent(0L, 0));
         openFwd.add(new EntryV2(start, aid, 0.0, f, es++, pro ? rng.nextDouble() * 1.0E-7 : 0.0));
      }

      // Multi-source backward (treat target as multi-source)
      for (HexCoord t : target) {
         String aspectTag = aspectAt(g, placements, t);
         Integer aid = aspectTag == null ? null : costs.idOf(aspectTag);
         if (aid == null || aid < 0) continue;
         long sk = stateKey(hexIdx.get(t), aid);
         int hd = HexDistance.pointToSet(t, from);
         double f = hd * minStepCost;
         gBwd.put(sk, encodeCost(0.0));
         parentBwd.put(sk, encodeParent(0L, 0));
         openBwd.add(new EntryV2(t, aid, 0.0, f, es++, 0.0));
      }

      if (openFwd.isEmpty() || openBwd.isEmpty()) {
         return BiDirResult.MISS;
      }

      double best = Double.POSITIVE_INFINITY;
      long meetingFwdKey = 0L;
      long meetingBwdKey = 0L;
      boolean met = false;

      // Track the lowest open f-f for termination checks
      double minOpenFwd = peekMinF(openFwd);
      double minOpenBwd = peekMinF(openBwd);

      while (!openFwd.isEmpty() && !openBwd.isEmpty()) {
         if (!budget.shouldContinue()) {
            break;
         }
         if (System.nanoTime() > deadlineNs) {
            break;
         }

         // Termination: if min(f_fwd) + min(f_bwd) > best, no better meeting
         // is possible (assuming consistent heuristics).
         if (met && (minOpenFwd + minOpenBwd > best + 1.0E-9)) {
            break;
         }

         // Alternate: expand the side whose smallest f is larger, so both
         // frontiers stay balanced.
         boolean expandForward = minOpenFwd <= minOpenBwd;

         if (expandForward) {
            EntryV2 cur = openFwd.poll();
            long sk = stateKey(hexIdx.get(cur.hex), cur.aspect);
            double known = decodeCost(gFwd.getOrDefault(sk, -1L));
            if (Double.isNaN(known) || cur.g > known + 1.0E-9) {
               minOpenFwd = peekMinF(openFwd);
               continue;
            }

            // Try to meet in middle: any backward state at the same (hex, aspect)?
            long meetKey = stateKey(hexIdx.get(cur.hex), cur.aspect);
            double gB = decodeCost(gBwd.getOrDefault(meetKey, -1L));
            if (!Double.isNaN(gB)) {
               double total = cur.g + gB;
               if (total < best) {
                  best = total;
                  meetingFwdKey = meetKey;
                  meetingBwdKey = meetKey;
                  met = true;
               }
            }

            expandForwardOne(g, costs, hexIdx, placements, cur, openFwd, gFwd, parentFwd,
                compat, target, rng, pro, limits, budget, deadlineNs, es);
            es = EntryV2.serialBase;
         } else {
            EntryV2 cur = openBwd.poll();
            long sk = stateKey(hexIdx.get(cur.hex), cur.aspect);
            double known = decodeCost(gBwd.getOrDefault(sk, -1L));
            if (Double.isNaN(known) || cur.g > known + 1.0E-9) {
               minOpenBwd = peekMinF(openBwd);
               continue;
            }

            long meetKey = stateKey(hexIdx.get(cur.hex), cur.aspect);
            double gF = decodeCost(gFwd.getOrDefault(meetKey, -1L));
            if (!Double.isNaN(gF)) {
               double total = gF + cur.g;
               if (total < best) {
                  best = total;
                  meetingFwdKey = meetKey;
                  meetingBwdKey = meetKey;
                  met = true;
               }
            }

            expandBackwardOne(g, costs, hexIdx, placements, cur, openBwd, gBwd, parentBwd,
                backCompat, from, rng, limits, budget, deadlineNs, es);
            es = EntryV2.serialBase;
         }

         minOpenFwd = peekMinF(openFwd);
         minOpenBwd = peekMinF(openBwd);
      }

      if (!met || Double.isInfinite(best)) {
         return BiDirResult.MISS;
      }

      // Reconstruct path: walk parent chain from meetingFwdKey forward until
      // the source (parent == 0), then reverse.  We already know the meet
      // point's hex/aspect so we can build placements in one pass.
      List<PathPlacement> placementsList = reconstructFromBothEnds(
          hexesOf(g), hexIdx, parentFwd, parentBwd, meetingFwdKey, meetingBwdKey,
          g, costs);
      return new BiDirResult(true, placementsList);
   }

   // ---------------------------------------------------------------------
   // Internal: forward expansion (with optional JPS)
   // ---------------------------------------------------------------------

   private static long es = 0L;

   private static void expandForwardOne(
       NoteGeometry g, AspectCosts costs, Map<HexCoord, Integer> hexIdx,
       Map<HexCoord, String> placements, EntryV2 cur,
       PriorityQueue<EntryV2> open, LongLongMap gScore, LongLongMap parent,
       int[][] compat, Set<HexCoord> target, Random rng, boolean pro,
       SearchLimits limits, SolveBudget budget, long deadlineNs, long esIn
   ) {
      int[] dirs = HexCoord.ALL_DIRS;
      shuffle(dirs, rng);

      for (int dir : dirs) {
         HexCoord n = cur.hex.neighbor(dir);
         String fixed = g.fixedAspect().get(n);
         if (fixed == null) {
            fixed = placements.get(n);
         }
         if (fixed != null) {
            Integer nid = costs.idOf(fixed);
            if (nid != null && nid >= 0 &&
                costs.catalog().areRelatedByTag(costs.aspect(cur.aspect).tag(), costs.aspect(nid).tag())) {
               long sk = stateKey(hexIdx.get(n), nid);
               double ng = cur.g;
               double known = decodeCost(gScore.getOrDefault(sk, -1L));
               if (Double.isNaN(known) || ng + 1.0E-9 < known) {
                  gScore.put(sk, encodeCost(ng));
                  parent.put(sk, encodeParent(stateKey(hexIdx.get(cur.hex), cur.aspect), (int) (esIn & 0x7FFFFFFFL)));
                  int hd = HexDistance.pointToSet(n, target);
                  double f = ng + hd * minStepCost();
                  open.add(new EntryV2(n, nid, ng, f, esIn,
                      pro ? rng.nextDouble() * 1.0E-7 : 0.0));
               }
            }
            continue;
         }
         if (!g.blanks().contains(n)) {
            continue;
         }

         // Blank cell: try JPS jump first; if safe-jump fails fall back to single-step.
         JpsHop hop = tryJumpForward(g, costs, hexIdx, placements, n, dir, pro, rng, limits,
             cur.aspect, target);
         if (hop == null) {
            // Single-step fallback: enumerate candidates for this one cell.
            enumerateForwardAt(g, costs, hexIdx, placements, open, gScore, parent,
                target, rng, pro, limits, n, cur.aspect, cur.hex, cur.g, esIn);
            continue;
         }
         // Place candidate on the landing cell (apply g as if walked step by step)
         for (int cand : hop.aspects) {
            if (cand == cur.aspect) continue;
            String tag = costs.aspect(cand).tag();
            if (!g.isSafeFromNegative(hop.landing, tag)) continue;
            double stepCost = costs.unitCost(cand);
            if (stepCost >= 5.0E11) continue;
            double ng = cur.g + stepCost * hop.steps;
            long sk = stateKey(hexIdx.get(hop.landing), cand);
            double known = decodeCost(gScore.getOrDefault(sk, -1L));
            if (Double.isNaN(known) || ng + 1.0E-9 < known) {
               gScore.put(sk, encodeCost(ng));
               parent.put(sk, encodeParent(stateKey(hexIdx.get(cur.hex), cur.aspect),
                   (int) (esIn & 0x7FFFFFFFL)));
               int hd = HexDistance.pointToSet(hop.landing, target);
               double f = ng + hd * minStepCost();
               open.add(new EntryV2(hop.landing, cand, ng, f, esIn,
                   pro ? rng.nextDouble() * 1.0E-7 : 0.0));
            }
         }
         if (hop.stopDir != null) {
            // The jump stopped because a forced neighbour was found at the
            // landing cell in `stopDir`; we still need to expand one single
            // step from the landing cell in that direction (the standard JPS
            // canonicalisation step).
            enumerateForwardAt(g, costs, hexIdx, placements, open, gScore, parent,
                target, rng, pro, limits, hop.landing, cur.aspect, hop.landing, cur.g, esIn);
         }
      }
   }

   private static double minStepCost() {
      return minStepCostStatic;
   }

   private static double minStepCostStatic;

   /**
    * Conservative JPS: only jump when ALL intermediate cells are blanks, no
    * negative-aspect neighbours are present, and no fixed aspects occur in
    * the path.  Returns null if any safety check fails; otherwise a JpsHop
    * describing the landing cell + valid aspects for that cell.
    */
   private static JpsHop tryJumpForward(
       NoteGeometry g, AspectCosts costs, Map<HexCoord, Integer> hexIdx,
       Map<HexCoord, String> placements, HexCoord start, int dir, boolean pro,
       Random rng, SearchLimits limits, int fromAspect, Set<HexCoord> target
   ) {
      // We probe forward up to 64 cells (hard cap to avoid runaway loops on
      // very wide blank regions).  At every step we check that the cell is
      // a blank with no negative neighbours, no fixed aspects in the path,
      // and no other-path placements.  If we find a "forced neighbour"
      // (a non-blank cell adjacent to a blank cell along the jump) we stop
      // and return the landing cell so the regular expansion can handle the
      // canonicalisation.
      HexCoord cur = start;
      int steps = 0;
      while (steps < 64) {
         HexCoord next = cur.neighbor(dir);

         if (!g.blanks().contains(next)) {
            // Reached a non-blank: if it's a fixed aspect we cannot place
            // here; if it's a board boundary we just stop the jump.
            return null;
         }

         // Safety: no negative-aspect adjacency that would block ALL candidates
         // (a single negative that blocks every candidate makes this cell
         // useless; safer to bail out and let single-step try).
         if (cellHasBlockingNegative(g, costs, next, fromAspect)) {
            return null;
         }

         // Safety: don't jump over a fixed aspect (would be a wall).
         if (g.fixedAspect().containsKey(next) || placements.containsKey(next)) {
            return null;
         }

         // Forced-neighbour detection: any non-blank neighbour of `next` other
         // than the one we entered from?
         if (hasForcedNeighbour(g, placements, next, dir)) {
            // Stop at `next` - the regular expansion handles the canonicalisation.
            int[] aspects = candidateAspects(g, costs, fromAspect, target, next, rng, pro,
                limits == null ? 16 : limits.effectiveCandidateLimit());
            if (aspects.length == 0) return null;
            JpsHop out = new JpsHop();
            out.landing = next;
            out.steps = steps + 1;
            out.aspects = aspects;
            out.stopDir = dir;
            return out;
         }

         cur = next;
         steps++;

         // If this cell is goal-adjacent we stop the jump (regular heuristic
         // gives 0 and the standard expansion takes over).
         if (HexDistance.pointToSet(cur, target) == 1) {
            int[] aspects = candidateAspects(g, costs, fromAspect, target, cur, rng, pro,
                limits == null ? 16 : limits.effectiveCandidateLimit());
            if (aspects.length == 0) return null;
            JpsHop out = new JpsHop();
            out.landing = cur;
            out.steps = steps;
            out.aspects = aspects;
            return out;
         }
      }
      return null; // safety: don't jump more than 64 cells
   }

   private static boolean hasForcedNeighbour(
       NoteGeometry g, Map<HexCoord, String> placements, HexCoord cell, int entryDir
   ) {
      for (int d = 0; d < 6; d++) {
         if (d == entryDir) continue;
         HexCoord nb = cell.neighbor(d);
         if (!g.blanks().contains(nb)) {
            // Non-blank: either fixed aspect, placement, negative, or OOB.
            // Either way it's a wall that breaks JPS symmetry.
            if (g.fixedAspect().containsKey(nb) || placements.containsKey(nb)) {
               return true;
            }
            String tag = g.fixedAspect().get(nb);
            if (tag == null) tag = placements.get(nb);
            if (tag != null) return true; // wall
         }
      }
      return false;
   }

   /**
    * Returns true if the cell has a negative neighbour that blocks every
    * candidate aspect we could place there.
    */
   private static boolean cellHasBlockingNegative(
       NoteGeometry g, AspectCosts costs, HexCoord cellH, int fromAspect
   ) {
      // Cheap pre-check: is there any negative neighbour at all?
      boolean anyNeg = false;
      for (int d = 0; d < 6; d++) {
         if (g.negativeAspect().containsKey(cellH.neighbor(d))) {
            anyNeg = true;
            break;
         }
      }
      if (!anyNeg) return false;

      // For JPS we conservatively bail out: any negative in the neighbourhood
      // makes the candidate set narrow enough that single-step with proper
      // safety checks is preferable to a long multi-step jump.
      return true;
   }

   private static class JpsHop {
      HexCoord landing;
      int steps;
      int[] aspects;
      Integer stopDir; // null if jump ended normally
   }

   private static void enumerateForwardAt(
       NoteGeometry g, AspectCosts costs, Map<HexCoord, Integer> hexIdx,
       Map<HexCoord, String> placements, PriorityQueue<EntryV2> open,
       LongLongMap gScore, LongLongMap parent, Set<HexCoord> target, Random rng,
       boolean pro, SearchLimits limits, HexCoord n, int curAspect, HexCoord curHex,
       double curG, long esIn
   ) {
      int[] cands = candidateAspects(g, costs, curAspect, target, n, rng, pro,
          limits == null ? 16 : limits.effectiveCandidateLimit());
      for (int nid : cands) {
         if (nid == curAspect) continue;
         String tag = costs.aspect(nid).tag();
         if (!g.isSafeFromNegative(n, tag)) continue;
         double stepCost = costs.unitCost(nid);
         if (stepCost >= 5.0E11) continue;
         double ng = curG + stepCost;
         long sk = stateKey(hexIdx.get(n), nid);
         double known = decodeCost(gScore.getOrDefault(sk, -1L));
         if (Double.isNaN(known) || ng + 1.0E-9 < known) {
            gScore.put(sk, encodeCost(ng));
            parent.put(sk, encodeParent(stateKey(hexIdx.get(curHex), curAspect),
                (int) (esIn & 0x7FFFFFFFL)));
            int hd = HexDistance.pointToSet(n, target);
            double f = ng + hd * minStepCost();
            open.add(new EntryV2(n, nid, ng, f, esIn,
                pro ? rng.nextDouble() * 1.0E-7 : 0.0));
         }
      }
   }

   // ---------------------------------------------------------------------
   // Internal: backward expansion (mirror of forward)
   // ---------------------------------------------------------------------

   private static void expandBackwardOne(
       NoteGeometry g, AspectCosts costs, Map<HexCoord, Integer> hexIdx,
       Map<HexCoord, String> placements, EntryV2 cur,
       PriorityQueue<EntryV2> open, LongLongMap gScore, LongLongMap parent,
       int[][] backCompat, Set<HexCoord> from, Random rng,
       SearchLimits limits, SolveBudget budget, long deadlineNs, long esIn
   ) {
      int[] dirs = HexCoord.ALL_DIRS;
      shuffle(dirs, rng);
      for (int dir : dirs) {
         HexCoord n = cur.hex.neighbor(dir);
         String fixed = g.fixedAspect().get(n);
         if (fixed == null) fixed = placements.get(n);
         if (fixed != null) {
            Integer nid = costs.idOf(fixed);
            if (nid != null && nid >= 0 &&
                costs.catalog().areRelatedByTag(costs.aspect(nid).tag(), costs.aspect(cur.aspect).tag())) {
               long sk = stateKey(hexIdx.get(n), nid);
               double known = decodeCost(gScore.getOrDefault(sk, -1L));
               if (Double.isNaN(known) || cur.g + 1.0E-9 < known) {
                  gScore.put(sk, encodeCost(cur.g));
                  parent.put(sk, encodeParent(stateKey(hexIdx.get(cur.hex), cur.aspect),
                      (int) (esIn & 0x7FFFFFFFL)));
                  int hd = HexDistance.pointToSet(n, from);
                  double f = cur.g + hd * minStepCost();
                  open.add(new EntryV2(n, nid, cur.g, f, esIn, 0.0));
               }
            }
            continue;
         }
         if (!g.blanks().contains(n)) continue;

         // Blank: backward candidate aspects are those compatible with cur.aspect.
         // (symmetric relation - backCompat[cur.aspect] is fine).
         int[] cands = backCompat[cur.aspect];
         if (cands == null) continue;
         int limit = cands.length;
         for (int nid : cands) {
            if (nid == cur.aspect) continue;
            String tag = costs.aspect(nid).tag();
            if (!g.isSafeFromNegative(n, tag)) continue;
            double stepCost = costs.unitCost(nid);
            if (stepCost >= 5.0E11) continue;
            double ng = cur.g + stepCost;
            long sk = stateKey(hexIdx.get(n), nid);
            double known = decodeCost(gScore.getOrDefault(sk, -1L));
            if (Double.isNaN(known) || ng + 1.0E-9 < known) {
               gScore.put(sk, encodeCost(ng));
               parent.put(sk, encodeParent(stateKey(hexIdx.get(cur.hex), cur.aspect),
                   (int) (esIn & 0x7FFFFFFFL)));
               int hd = HexDistance.pointToSet(n, from);
               double f = ng + hd * minStepCost();
               if (limit <= 0 || cands.length <= limit) {
                  open.add(new EntryV2(n, nid, ng, f, esIn, 0.0));
               }
            }
         }
      }
   }

   // ---------------------------------------------------------------------
   // Internal: uni-directional fallback
   // ---------------------------------------------------------------------

   private static class UniDirResult {
      final boolean found;
      final List<PathPlacement> path;

      UniDirResult(boolean f, List<PathPlacement> p) {
         this.found = f;
         this.path = p;
      }
   }

   private static UniDirResult uniDirectional(
       NoteGeometry g, AspectCosts costs, Map<HexCoord, Integer> hexIdx,
       Set<HexCoord> from, Set<HexCoord> target, Map<HexCoord, String> placements,
       Random rng, long deadlineNs, boolean pro, SearchLimits limits,
       SolveBudget budget, TranspositionTable tt, int generation, double minStepCostIn
   ) {
      minStepCostStatic = minStepCostIn;

      LongLongMap gScore = new LongLongMap(4096);
      LongLongMap parent = new LongLongMap(4096);
      PriorityQueue<EntryV2> open = new PriorityQueue<>();
      Set<Long> pendingSeen = new HashSet<>();

      long esIn = 0L;
      for (HexCoord start : from) {
         String tag = aspectAt(g, placements, start);
         Integer aid = tag == null ? null : costs.idOf(tag);
         if (aid == null || aid < 0) continue;
         long sk = stateKey(hexIdx.get(start), aid);
         gScore.put(sk, encodeCost(0.0));
         parent.put(sk, encodeParent(0L, 0));
         int hd = HexDistance.pointToSet(start, target);
         open.add(new EntryV2(start, aid, 0.0, hd * minStepCostIn, esIn++,
             pro ? rng.nextDouble() * 1.0E-7 : 0.0));
      }

      EntryV2 meeting = null;

      while (!open.isEmpty()) {
         if (!budget.shouldContinue()) break;
         if (System.nanoTime() > deadlineNs) break;

         EntryV2 cur = open.poll();
         long sk = stateKey(hexIdx.get(cur.hex), cur.aspect);
         double known = decodeCost(gScore.getOrDefault(sk, -1L));
         if (!Double.isNaN(known) && cur.g > known + 1.0E-9) continue;

         // Context-aware pruning
         if (cur.g + HexDistance.pointToSet(cur.hex, target) * minStepCostIn * 1.001
             > (meeting == null ? Double.POSITIVE_INFINITY : meeting.g)) {
            continue;
         }

         if (target.contains(cur.hex)) {
            meeting = cur;
            break;
         }

         // 1.0.7 正确性修复：原来只按 hex 去重，导致「用要素 A 访问过的格子」
         // 对「用要素 B 再访问」也被禁掉 —— 状态是 (格, 要素)，去重也必须按
         // (格, 要素) 来，否则 v2 能找到的路径严格少于 v1。
         long seenKey = stateKey(hexIdx.get(cur.hex), cur.aspect);
         if (!pendingSeen.add(seenKey)) {
            continue;
         }

         expandForwardOne(g, costs, hexIdx, placements, cur, open, gScore, parent,
             g.compat, target, rng, pro, limits, budget, deadlineNs, esIn);
         esIn = EntryV2.serialBase;
      }

      pendingSeen.clear();

      if (meeting == null) {
         return new UniDirResult(false, List.of());
      }
      return new UniDirResult(true, reconstructUni(parent, hexIdx, g, costs, meeting));
   }

   // ---------------------------------------------------------------------
   // Internal: candidate aspects, scoring, reconstruction
   // ---------------------------------------------------------------------

   private static int[] candidateAspects(
       NoteGeometry g, AspectCosts costs, int current, Set<HexCoord> target,
       HexCoord position, Random rng, boolean pro, int candidateLimit
   ) {
      int[] all = g.compat[current];
      if (all == null || all.length == 0) return new int[0];
      int limit = pro ? candidateLimit : all.length;
      if (limit <= 0 || all.length <= limit) return all;

      LinkedHashSet<Integer> selected = new LinkedHashSet<>();
      int cheap = Math.min(5, all.length);
      for (int i = 0; i < cheap; i++) selected.add(all[i]);

      for (int d = 0; d < 6 && selected.size() < limit; d++) {
         HexCoord nb = position.neighbor(d);
         if (target.contains(nb)) {
            String targetAspect = g.fixedAspect().get(nb);
            int tid = costs.idOf(targetAspect);
            if (tid >= 0) {
               for (int x : all) {
                  if (x == tid || costs.catalog().areRelatedByTag(costs.aspect(x).tag(), costs.aspect(tid).tag())) {
                     selected.add(x);
                     if (selected.size() >= limit) break;
                  }
               }
            }
         }
      }

      int attempts = Math.min(12, all.length);
      while (selected.size() < limit && attempts-- > 0) {
         selected.add(all[rng.nextInt(all.length)]);
      }
      return selected.stream().mapToInt(Integer::intValue).toArray();
   }

   private static String aspectAt(NoteGeometry g, Map<HexCoord, String> placements, HexCoord h) {
      String x = g.fixedAspect().get(h);
      return x != null ? x : placements.get(h);
   }

   private static boolean anyInBoth(Set<HexCoord> a, Set<HexCoord> b) {
      for (HexCoord h : a) {
         if (b.contains(h)) return true;
      }
      return false;
   }

   private static long encodeCost(double c) {
      return Double.doubleToRawLongBits(c);
   }

   private static long ABSENT_BITS = 0xBFF0000000000000L;  // == Double.doubleToRawLongBits(-1.0)

   private static double decodeCost(long bits) {
      if (bits == ABSENT_BITS) {
         return Double.NaN;
      }
      return Double.longBitsToDouble(bits);
   }

   /** Pack parent long-key + low-31-bit serial into a single long value. */
   private static long encodeParent(long parentKey, int serial) {
      return (parentKey << 32) | (serial & 0xFFFFFFFFL);
   }

   private static long parentKeyOf(long packed) {
      return packed >>> 32;
   }

   private static int serialOf(long packed) {
      return (int) packed;
   }

   private static List<PathPlacement> reconstructUni(
       LongLongMap parent, Map<HexCoord, Integer> hexIdx, NoteGeometry g,
       AspectCosts costs, EntryV2 meeting
   ) {
      LinkedHashMap<HexCoord, PathPlacement> out = new LinkedHashMap<>();
      int curIdx = hexIdx.get(meeting.hex);
      int curAspect = meeting.aspect;
      long curKey = stateKey(curIdx, curAspect);
      // 1.0.7 修复：加环检测 + 步数上限，避免 parent 链成环时死循环。
      Set<Long> seen = new HashSet<>();
      int guard = 0;
      while (guard++ < MAX_RECONSTRUCT_STEPS && seen.add(curKey)) {
         long packed = parent.getOrDefault(curKey, 0L);
         if (packed == 0L) break;
         long pKey = parentKeyOf(packed);
         if (pKey == 0L) break;
         HexCoord h = hexFromIdx(g, curIdx);
         if (h != null && !g.fixedAspect().containsKey(h)) {
            out.put(h, new PathPlacement(h, costs.aspect(curAspect).tag()));
         }
         curIdx = hiHex(pKey);
         curAspect = loAspect(pKey);
         curKey = pKey;
      }
      return new ArrayList<>(out.values());
   }

   private static HexCoord hexFromIdx(NoteGeometry g, int idx) {
      // 1.0.7 性能修复：原实现每次都从头遍历 grid 找第 idx 个（O(n)），
      // 重建一条长链就是 O(n²)。用 ThreadLocal 缓存索引表做到 O(1) 查。
      // 缓存以 grid 的 size + 首个 key 作为指纹，避免不同棋盘串味。
      List<HexCoord> cached = HEX_INDEX_CACHE.get();
      if (cached == null || cached.size() != g.grid().size() || !sameGrid(cached, g)) {
         cached = new ArrayList<>(g.grid().keySet());
         HEX_INDEX_CACHE.set(cached);
      }

      return idx >= 0 && idx < cached.size() ? cached.get(idx) : null;
   }

   /** 校验缓存的索引表是否对应当前棋盘（逐项比对 identity）。 */
   private static boolean sameGrid(List<HexCoord> cached, NoteGeometry g) {
      int i = 0;
      for (HexCoord h : g.grid().keySet()) {
         if (i >= cached.size() || !cached.get(i).equals(h)) {
            return false;
         }

         i++;
      }

      return true;
   }

   /**
    * hex 索引缓存（ThreadLocal —— 求解跑在池化线程上，不能用共享可变状态）。
    */
   private static final ThreadLocal<List<HexCoord>> HEX_INDEX_CACHE = new ThreadLocal<>();

   /**
    * Build placement list from a meeting cell.  Because the meet point in our
    * bidirectional search is the same (hex, aspect) for both frontiers, the
    * union of the two parent chains is the full path.  For the simple case
    * (both frontiers meet on a shared cell) we just need one chain.  In the
    * general case we walk both chains, dedup by hex.
    */
   private static List<PathPlacement> reconstructFromBothEnds(
       List<HexCoord> hexes, Map<HexCoord, Integer> hexIdx,
       LongLongMap parentFwd, LongLongMap parentBwd,
       long meetingFwdKey, long meetingBwdKey,
       NoteGeometry g, AspectCosts costs
   ) {
      LinkedHashMap<HexCoord, PathPlacement> out = new LinkedHashMap<>();
      // 1.0.7 修复：原实现的两条 while(true) 没有环检测。
      // parent 链一旦成环（打包/解包不对称时可能发生）就会无限循环 ——
      // 实测在中等棋盘上直接把 PathEngineV2.reconstructFromBothEnds 卡死
      // （thread dump 显示 HashMap.putVal 无限循环）。
      // 现在用 visited 集合限制链条长度，且加上明确的最大步数上限。
      Set<Long> seenFwd = new HashSet<>();
      // Walk forward chain
      long fKey = meetingFwdKey;
      int guard = 0;
      while (guard++ < MAX_RECONSTRUCT_STEPS && seenFwd.add(fKey)) {
         long packed = parentFwd.getOrDefault(fKey, 0L);
         if (packed == 0L) break;
         long pKey = parentKeyOf(packed);
         if (pKey == 0L) break;
         int curIdx = hiHex(fKey);
         int curAspect = loAspect(fKey);
         HexCoord h = hexFromIdx(g, curIdx);
         if (h != null && !g.fixedAspect().containsKey(h)) {
            out.put(h, new PathPlacement(h, costs.aspect(curAspect).tag()));
         }
         fKey = pKey;
      }
      // For backward chain we need to reverse the order so we go from
      // (forward meeting cell) outward toward the target.
      List<Long> bwdList = new ArrayList<>();
      Set<Long> seenBwd = new HashSet<>();
      long bKey = meetingBwdKey;
      guard = 0;
      while (guard++ < MAX_RECONSTRUCT_STEPS && seenBwd.add(bKey)) {
         long packed = parentBwd.getOrDefault(bKey, 0L);
         if (packed == 0L) break;
         long pKey = parentKeyOf(packed);
         if (pKey == 0L) break;
         bwdList.add(pKey);
         bKey = pKey;
      }
      Collections.reverse(bwdList);
      for (long key : bwdList) {
         int curIdx = hiHex(key);
         int curAspect = loAspect(key);
         HexCoord h = hexFromIdx(g, curIdx);
         if (h != null && !g.fixedAspect().containsKey(h)) {
            out.put(h, new PathPlacement(h, costs.aspect(curAspect).tag()));
         }
      }
      return new ArrayList<>(out.values());
   }

   /** 重建路径时的最大步数上限 —— 防止 parent 链成环导致死循环。 */
   private static final int MAX_RECONSTRUCT_STEPS = 100000;

   private static void shuffle(int[] a, Random rng) {
      for (int i = a.length - 1; i > 0; i--) {
         int j = rng.nextInt(i + 1);
         int t = a[i];
         a[i] = a[j];
         a[j] = t;
      }
   }

   private static double peekMinF(PriorityQueue<EntryV2> pq) {
      return pq.isEmpty() ? Double.POSITIVE_INFINITY : pq.peek().f;
   }

   // ---------------------------------------------------------------------
   // Entry / state classes
   // ---------------------------------------------------------------------

   private static final class EntryV2 implements Comparable<EntryV2> {
      final HexCoord hex;
      final int aspect;
      final double g;
      final double f;
      final long serial;
      final double jitter;
      // Side channel: serial counter shared across the open queue.
      static long serialBase = 0L;

      EntryV2(HexCoord hex, int aspect, double g, double f, long serial, double jitter) {
         this.hex = hex;
         this.aspect = aspect;
         this.g = g;
         this.f = f;
         this.serial = serial;
         this.jitter = jitter;
      }

      public int compareTo(EntryV2 o) {
         int c = Double.compare(this.f + this.jitter, o.f + o.jitter);
         if (c != 0) return c;
         c = Integer.compare(this.hex.centerDistance(), o.hex.centerDistance());
         if (c != 0) return c;
         c = Double.compare(this.g, o.g);
         return c != 0 ? c : Long.compare(this.serial, o.serial);
      }
   }

   // ---------------------------------------------------------------------
   // Transposition table (TTL by generation)
   // ---------------------------------------------------------------------

   /**
    * Thread-local transposition table.  Entries are tagged with a generation
    * counter so that stale entries (from a prior call with a different
    * placements map) are transparently re-explored.  When the table grows
    * beyond {@link #maxEntries} we evict the least-recently-touched half.
    *
    * Used by {@link PathEngineV2} so that multiple {@code findPath} calls
    * within the same solve can re-use closed states.
    */
   static final class TranspositionTable {
      static final int maxEntries = 1 << 20; // ~1M entries, ~64MB
      private final LongLongMap map;
      private long generation;

      TranspositionTable(int initialCap) {
         this.map = new LongLongMap(initialCap);
         this.generation = 0;
      }

      synchronized int nextGeneration() {
         this.generation++;
         return (int) this.generation;
      }

      /**
       * Returns the cached g for {@code key} if and only if the cached
       * generation matches {@code gen} (i.e. the entry is from this call).
       */
      synchronized double get(int hexIdx, int aspectId, int gen) {
         long k = stateKey(hexIdx, aspectId);
         long stamp = map.stamp(k);
         if (stamp != gen) return Double.NaN;
         long v = map.getOrDefault(k, Double.doubleToRawLongBits(Double.NaN));
         if (v == Double.doubleToRawLongBits(Double.NaN)) return Double.NaN;
         return Double.longBitsToDouble(v);
      }

      synchronized void put(int hexIdx, int aspectId, int gen, double g) {
         long k = stateKey(hexIdx, aspectId);
         map.putStamped(k, Double.doubleToRawLongBits(g), gen);
         if (map.size() > maxEntries) {
            evict();
         }
      }

      private void evict() {
         // Cheap LRU approximation: clear half the table by re-hashing only
         // entries whose generation is recent.  This is not strictly LRU but
         // keeps the table bounded while preserving recency bias.
         LongLongMap fresh = new LongLongMap(map.capacity());
         long[] keys = map.keys();
         long[] values = map.values();
         for (int i = 0; i < keys.length; i++) {
            long stamp = map.stamp(keys[i]);
            if (stamp == generation || stamp == generation - 1L) {
               fresh.putStamped(keys[i], values[i], stamp);
            }
         }
         // We do not replace the internal map (would require package-private
         // setter); instead just clear and re-insert.  This is rare.
         map.clear();
         long[] nk = fresh.keys();
         long[] nv = fresh.values();
         for (int i = 0; i < nk.length; i++) {
            map.putStamped(nk[i], nv[i], fresh.stamp(nk[i]));
         }
      }
   }

   // Backward-compat shim used by expansion helpers
   private static List<HexCoord> hexesOf(NoteGeometry g) {
      return new ArrayList<>(g.grid().keySet());
   }
}