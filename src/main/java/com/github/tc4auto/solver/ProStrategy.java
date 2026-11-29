package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.HexCoord;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class ProStrategy {
   public static final int PRO_CANDIDATE_LIMIT = 16;
   public static final int PRO_MAX_EXPANSIONS = 120000;
   public static final int PRO_RANDOM_RETRIES = 60;

   private ProStrategy() {
   }

   public static SolveStrategy.Result solve(SolverContext ctx, long deadlineNs, long seed) {
      return solve(ctx, deadlineNs, seed, SearchLimits.defaults());
   }

   public static SolveStrategy.Result solve(SolverContext ctx, long deadlineNs, long seed, SearchLimits limits) {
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

      while (FlashStrategy.countAnchorComponents(todo, g) > 1) {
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

         ProPathSearch.PathResult search = ProPathSearch.findAStarPath(ctx, big, bestOther, placements, rng, deadlineNs, true, limits);
         totalExpansions += search.expansions();
         if (!search.found()) {
            return SolveStrategy.Result.fail(search.failure(), totalExpansions);
         }

         List<ProPathSearch.Placement> path = search.path();

         for (ProPathSearch.Placement p : path) {
            placements.put(p.hex(), p.aspect());
         }

         big.addAll(bestOther);

         for (ProPathSearch.Placement p : path) {
            big.add(p.hex());
         }

         todo.remove(bestOther);
      }

      return SolveStrategy.Result.ok(placements, totalExpansions);
   }

   private static Set<HexCoord> chooseBigComponent(List<Set<HexCoord>> todo, NoteGeometry g) {
      Set<HexCoord> best = null;

      for (Set<HexCoord> c : todo) {
         if (g.isAnchorComponent(c)) {
            if (best == null || c.size() > best.size()) {
               best = c;
            } else if (c.size() == best.size() && boundaryCount(c) > boundaryCount(best)) {
               best = c;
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
