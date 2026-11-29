package com.github.tc4auto.solver;

public final class SolveBudget {
   public static final int CHECK_MASK_BITS = 6;
   private static final int CHECK_MASK = 63;
   public static final int DEFAULT_MAX_EXPANSIONS = 120000;
   private final long deadlineNs;
   private final int maxExpansions;
   private long expansions;
   private boolean stopped;
   private SolveFailure.Code stopCode;

   public SolveBudget(long deadlineNs) {
      this(deadlineNs, 120000);
   }

   public SolveBudget(long deadlineNs, int maxExpansions) {
      this.deadlineNs = deadlineNs;
      this.maxExpansions = maxExpansions;
   }

   public boolean shouldContinue() {
      if (this.stopped) {
         return false;
      } else {
         long n = ++this.expansions;
         if ((n & 63L) != 0L) {
            return true;
         } else if (Thread.currentThread().isInterrupted()) {
            return this.stop(SolveFailure.Code.CANCELLED);
         } else if (this.maxExpansions > 0 && n > this.maxExpansions) {
            return this.stop(SolveFailure.Code.EXPANSION_LIMIT);
         } else {
            return System.nanoTime() > this.deadlineNs ? this.stop(SolveFailure.Code.TIMEOUT) : true;
         }
      }
   }

   private boolean stop(SolveFailure.Code code) {
      this.stopped = true;
      this.stopCode = code;
      return false;
   }

   public int expansions() {
      return (int)Math.min(2147483647L, this.expansions);
   }

   public int maxExpansions() {
      return this.maxExpansions;
   }

   public SolveFailure.Code stopReason() {
      if (this.stopCode != null) {
         return this.stopCode;
      } else {
         return Thread.currentThread().isInterrupted() ? SolveFailure.Code.CANCELLED : SolveFailure.Code.TIMEOUT;
      }
   }

   public boolean wasCancelled() {
      return this.stopCode == SolveFailure.Code.CANCELLED ? true : Thread.currentThread().isInterrupted();
   }

   public long deadlineNs() {
      return this.deadlineNs;
   }
}
