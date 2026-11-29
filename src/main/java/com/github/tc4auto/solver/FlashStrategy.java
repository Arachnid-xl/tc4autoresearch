package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.HexCoord;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class FlashStrategy {
   private FlashStrategy() {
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

         ProPathSearch.PathResult search = ProPathSearch.findAStarPath(ctx, big, bestOther, placements, rng, deadlineNs, false, limits);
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

   static int countAnchorComponents(List<Set<HexCoord>> comps, NoteGeometry g) {
      int n = 0;

      for (Set<HexCoord> c : comps) {
         if (g.isAnchorComponent(c)) {
            n++;
         }
      }

      return n;
   }

   static Set<HexCoord> chooseBigComponent(List<Set<HexCoord>> todo, NoteGeometry g) {
      Set<HexCoord> best = null;

      for (Set<HexCoord> c : todo) {
         if (g.isAnchorComponent(c) && (best == null || c.size() > best.size())) {
            best = c;
         }
      }

      return best;
   }
}
