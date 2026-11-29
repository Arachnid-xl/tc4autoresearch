package com.github.tc4auto.solver.v2;

import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.solver.AdaptiveBudget;
import com.github.tc4auto.solver.FlashStrategy;
import com.github.tc4auto.solver.HexDistance;
import com.github.tc4auto.solver.MaxUltimate;
import com.github.tc4auto.solver.NoteGeometry;
import com.github.tc4auto.solver.ProStrategy;
import com.github.tc4auto.solver.SearchLimits;
import com.github.tc4auto.solver.SolveFailure;
import com.github.tc4auto.solver.SolverContext;
import com.github.tc4auto.solver.domain.HexCoord;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 1.0.5+6 「史诗级重构」: Ultimate V2 dispatcher.
 *
 * <p>For a given {@link SolverContext} and deadline, chooses a strategy
 * (FLASH / PRO / MAX) via {@link AdaptiveBudget#suggestMode} and dispatches
 * to the appropriate v2 engine:</p>
 * <ul>
 *   <li>FLASH: chain components via {@link PathEngineV2#findPath} with pro=false</li>
 *   <li>PRO: chain components via {@link PathEngineV2#findPath} with pro=true</li>
 *   <li>MAX: {@link SteinerEngineV2#solve}; on failure, retry once with the
 *       v1 {@link MaxUltimate} dispatcher</li>
 * </ul>
 *
 * <p>Returns a {@link com.github.tc4auto.solver.SolveStrategy.Result}. Strictly
 * ADDITIVE - does not change any existing public API.</p>
 */
public final class UltimateV2 {

   private UltimateV2() {
   }

   public static com.github.tc4auto.solver.SolveStrategy.Result solve(
       SolverContext ctx, long deadlineNs, long seed
   ) {
      if (ctx == null) {
         return com.github.tc4auto.solver.SolveStrategy.Result.fail(SolveFailure.Code.INVALID_CONTEXT);
      }
      if (!ctx.valid()) {
         return com.github.tc4auto.solver.SolveStrategy.Result.fail(ctx.failure());
      }
      NoteGeometry g = ctx.geometry();
      int A = g.anchors().size();
      int blanks = g.blanks().size();
      SolveMode mode = AdaptiveBudget.suggestMode(A, blanks);
      return switch (mode) {
         case FLASH -> chainComponents(ctx, deadlineNs, seed, false);
         case PRO -> chainComponents(ctx, deadlineNs, seed, true);
         case MAX -> maxSolve(ctx, deadlineNs);
         case ULTRA -> chainComponents(ctx, deadlineNs, seed, true);
      };
   }

   private static com.github.tc4auto.solver.SolveStrategy.Result chainComponents(
       SolverContext ctx, long deadlineNs, long seed, boolean pro
   ) {
      NoteGeometry g = ctx.geometry();
      List<Set<HexCoord>> todo = new ArrayList<>();
      for (Set<HexCoord> c : g.components()) {
         todo.add(new HashSet<>(c));
      }
      Random rng = new Random(seed);
      LinkedHashMap<HexCoord, String> placements = new LinkedHashMap<>();

      while (countAnchorComponentsLocal(todo, g) > 1) {
         if (Thread.currentThread().isInterrupted()) {
            return com.github.tc4auto.solver.SolveStrategy.Result.fail(SolveFailure.Code.CANCELLED);
         }
         if (System.nanoTime() > deadlineNs) {
            return com.github.tc4auto.solver.SolveStrategy.Result.fail(SolveFailure.Code.TIMEOUT);
         }
         Set<HexCoord> big = chooseBig(todo, g);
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
            return com.github.tc4auto.solver.SolveStrategy.Result.fail(SolveFailure.Code.NO_TARGET_COMPONENT);
         }
         PathEngineV2.PathResultV2 search = PathEngineV2.findPath(
             ctx, big, bestOther, placements, rng, deadlineNs, pro, SearchLimits.defaults());
         if (!search.found()) {
            // Hard fallback to v1.
            com.github.tc4auto.solver.SolveStrategy.Result fb = pro
                ? ProStrategy.solve(ctx, deadlineNs, seed)
                : FlashStrategy.solve(ctx, deadlineNs, seed);
            return fb;
         }
         for (PathEngineV2.PathPlacement p : search.path()) {
            placements.put(p.hex(), p.aspect());
         }
         big.addAll(bestOther);
         for (PathEngineV2.PathPlacement p : search.path()) {
            big.add(p.hex());
         }
         todo.remove(bestOther);
      }
      return com.github.tc4auto.solver.SolveStrategy.Result.ok(placements);
   }

   private static Set<HexCoord> chooseBig(List<Set<HexCoord>> todo, NoteGeometry g) {
      Set<HexCoord> best = null;
      for (Set<HexCoord> c : todo) {
         if (g.isAnchorComponent(c)) {
            if (best == null || c.size() > best.size()) {
               best = c;
            }
         }
      }
      return best;
   }

   private static int countAnchorComponentsLocal(List<Set<HexCoord>> comps, NoteGeometry g) {
      int n = 0;
      for (Set<HexCoord> c : comps) {
         if (g.isAnchorComponent(c)) n++;
      }
      return n;
   }

   private static com.github.tc4auto.solver.SolveStrategy.Result maxSolve(
       SolverContext ctx, long deadlineNs
   ) {
      // 70% to SteinerEngineV2, 30% to MaxUltimate (v1).
      long v2Deadline = System.nanoTime() + (long) ((deadlineNs - System.nanoTime()) * 0.7);
      SteinerEngineV2.SteinerResult v2 = SteinerEngineV2.solve(ctx, v2Deadline);
      if (v2.success()) {
         return com.github.tc4auto.solver.SolveStrategy.Result.ok(v2.placements());
      }
      // Fallback: original MaxUltimate.
      return MaxUltimate.solve(ctx, deadlineNs);
   }
}
