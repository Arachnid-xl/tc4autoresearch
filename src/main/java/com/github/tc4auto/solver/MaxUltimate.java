package com.github.tc4auto.solver;

import java.util.Map;

public final class MaxUltimate {
   private static final long MAX_SEED_BUDGET_MS = 700L;
   private static final int MAX_PORTFOLIO_ROUNDS = 4;
   private static final int MAX_REFINEMENT_ROUNDS = 6;
   private static final int EARLY_STOP_NO_IMPROVE_ROUNDS = 2;

   private MaxUltimate() {
   }

   public static SolveStrategy.Result solve(SolverContext ctx, long deadlineNs) {
      return solve(ctx, deadlineNs, SearchLimits.defaults(), false);
   }

   public static SolveStrategy.Result solve(SolverContext ctx, long deadlineNs, SearchLimits limits) {
      return solve(ctx, deadlineNs, limits, false);
   }

   /**
    * @param earlyExitOnFirstSolution true = 找到第一个解就停（probe 拿"找到解时步数"用）；
    *                                 false = 跑完 portfolio + refinement（按 V 后真实求解用，保留 quality）
    *
    * <p>按 V 后真实求解用默认 false（保留 portfolio 找更优解），preview/probe 用 true
    * 拿"找到解时步数"——保证 preview 数字不超过按 V 实际数字。</p>
    */
   public static SolveStrategy.Result solve(SolverContext ctx, long deadlineNs, SearchLimits limits, boolean earlyExitOnFirstSolution) {
      SolveStrategy.Result best = null;
      int totalExpansions = 0;
      SolveBudget budget = new SolveBudget(deadlineNs, 0);
      long now = System.nanoTime();
      long seedDeadline = Math.min(deadlineNs, now + ms(Math.min(700L, Math.max(1L, (deadlineNs - now) / 1000000L))));
      SolveStrategy.Result seed = ProStrategy.solve(ctx, seedDeadline, 7160152L, limits == null ? SearchLimits.defaults() : limits);
      totalExpansions += seed.expansions();
      if (seed != null && seed.success()) {
         best = seed;
      }

      int noImprove = 0;

      for (int round = 0; round < 4 && budget.shouldContinue(); round++) {
         long leftNs = deadlineNs - System.nanoTime();
         if (leftNs <= 0L) {
            break;
         }

         long sliceMs = Math.max(1L, Math.min(7000L, leftNs / 1000000L / Math.max(1, 4 - round)));
         boolean improvedThisRound = false;
         SolveStrategy.Result candidate = MaxStrategy.solve(ctx, System.nanoTime() + ms(sliceMs));
         totalExpansions += candidate.expansions();
         if (improves(candidate, best)) {
            best = candidate;
            improvedThisRound = true;
         }

         if (best != null && budget.shouldContinue()) {
            int refinements = Math.min(6, 1 + round);

            for (int i = 0; i < refinements && budget.shouldContinue(); i++) {
               // 早退语义：seed 或 round-0 MAX 已找到解 → 不再 refinement
               if (earlyExitOnFirstSolution && best != null && round == 0) {
                  break;
               }
               long remainingMs = Math.max(1L, (deadlineNs - System.nanoTime()) / 1000000L);
               long refineSlice = Math.min(300L, remainingMs);
               SolveStrategy.Result improved = MaxStrategy.solve(ctx, System.nanoTime() + ms(refineSlice));
               totalExpansions += improved.expansions();
               if (improves(improved, best)) {
                  best = improved;
                  improvedThisRound = true;
               }
            }
         }

         noImprove = improvedThisRound ? 0 : noImprove + 1;
         // probe（早退语义）vs 真实求解（继续 refine）
         if (earlyExitOnFirstSolution && best != null) {
            break;
         }
         if (noImprove >= 2 && best != null) {
            break;
         }
      }

      if (best == null && budget.shouldContinue()) {
         long leftMs = Math.max(1L, (deadlineNs - System.nanoTime()) / 1000000L);
         SolveStrategy.Result finalAttempt = MaxStrategy.solve(ctx, System.nanoTime() + ms(leftMs));
         totalExpansions += finalAttempt.expansions();
         if (finalAttempt != null && finalAttempt.success()) {
            best = finalAttempt;
         }
      }

      if (Thread.currentThread().isInterrupted()) {
         return SolveStrategy.Result.fail(SolveFailure.Code.CANCELLED, totalExpansions);
      } else {
         return best != null ? new SolveStrategy.Result(true, best.placements(), best.failure(), totalExpansions) : SolveStrategy.Result.fail(SolveFailure.Code.NO_FEASIBLE_PLAN, totalExpansions);
      }
   }

   private static boolean improves(SolveStrategy.Result candidate, SolveStrategy.Result incumbent) {
      if (candidate == null || !candidate.success()) {
         return false;
      } else {
         return incumbent == null ? true : score(candidate) < score(incumbent);
      }
   }

   public static long score(SolveStrategy.Result r) {
      if (r != null && r.success()) {
         Map<?, String> placements = r.placements();
         long place = placements == null ? 0L : placements.size();
         return place * 1000000L;
      } else {
         return Long.MAX_VALUE;
      }
   }

   private static long ms(long v) {
      return v * 1000000L;
   }
}
