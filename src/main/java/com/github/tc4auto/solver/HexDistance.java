package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.HexCoord;
import java.util.Set;

public final class HexDistance {
   private HexDistance() {
   }

   public static int between(HexCoord a, HexCoord b) {
      int dq = a.q() - b.q();
      int dr = a.r() - b.r();
      return (Math.abs(dq) + Math.abs(dr) + Math.abs(dq + dr)) / 2;
   }

   public static int pointToSet(HexCoord h, Set<HexCoord> target) {
      int best = Integer.MAX_VALUE;

      for (HexCoord t : target) {
         int d = between(h, t);
         if (d < best) {
            best = d;
         }
      }

      return best;
   }

   public static int setToSet(Set<HexCoord> a, Set<HexCoord> b) {
      int best = Integer.MAX_VALUE;

      for (HexCoord x : a) {
         for (HexCoord y : b) {
            int d = between(x, y);
            if (d < best) {
               best = d;
            }
         }
      }

      return best;
   }
}
