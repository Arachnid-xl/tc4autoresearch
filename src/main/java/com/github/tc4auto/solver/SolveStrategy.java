package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.HexCoord;
import java.util.Map;

public interface SolveStrategy {
   SolveStrategy.Result solve(SolverContext var1, long var2, long var4);

   record Placement(HexCoord coord, String aspect) {
      public Placement(int q, int r, String aspect) {
         this(new HexCoord(q, r), aspect);
      }

      public int q() {
         return this.coord.q();
      }

      public int r() {
         return this.coord.r();
      }
   }

   record Result(boolean success, Map<HexCoord, String> placements, SolveFailure failure, int expansions) {
      public Result(boolean success, Map<HexCoord, String> placements, SolveFailure failure) {
         this(success, placements, failure, 0);
      }

      public static SolveStrategy.Result ok(Map<HexCoord, String> p) {
         return new SolveStrategy.Result(true, p, SolveFailure.none(), 0);
      }

      public static SolveStrategy.Result ok(Map<HexCoord, String> p, int expansions) {
         return new SolveStrategy.Result(true, p, SolveFailure.none(), expansions);
      }

      public static SolveStrategy.Result fail(SolveFailure.Code code) {
         return new SolveStrategy.Result(false, Map.of(), SolveFailure.of(code), 0);
      }

      public static SolveStrategy.Result fail(SolveFailure.Code code, int expansions) {
         return new SolveStrategy.Result(false, Map.of(), SolveFailure.of(code), expansions);
      }

      public static SolveStrategy.Result fail(SolveFailure f) {
         return new SolveStrategy.Result(false, Map.of(), f, 0);
      }

      public static SolveStrategy.Result fail(SolveFailure f, int expansions) {
         return new SolveStrategy.Result(false, Map.of(), f, expansions);
      }
   }
}
