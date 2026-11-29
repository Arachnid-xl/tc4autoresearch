package com.github.tc4auto.solver;

import com.github.tc4auto.config.Tc4Config;

public record SearchLimits(int maxExpansions, int candidateLimit) {
   public static final int DEFAULT_MAX_EXPANSIONS = 120000;
   public static final int DEFAULT_CANDIDATE_LIMIT = 16;

   public static SearchLimits defaults() {
      return new SearchLimits(120000, 16);
   }

   public static SearchLimits from(Tc4Config cfg) {
      return cfg != null && cfg.budget != null ? new SearchLimits(cfg.budget.maxExpansions, cfg.budget.candidateLimit) : defaults();
   }

   public int effectiveMaxExpansions() {
      return this.maxExpansions <= 0 ? 0 : this.maxExpansions;
   }

   public int effectiveCandidateLimit() {
      return this.candidateLimit <= 0 ? Integer.MAX_VALUE : this.candidateLimit;
   }
}
