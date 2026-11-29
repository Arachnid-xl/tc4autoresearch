package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.CellView;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.solver.domain.NoteView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;

public final class NoteGeometry {
   public final int[][] compat;
   private final NoteView note;
   private final CatalogView catalog;
   private final Map<HexCoord, CellView> grid;
   private final List<HexCoord> anchors;
   private final Map<HexCoord, String> fixedAspect;
   private final Map<HexCoord, String> negatives;
   private final Set<HexCoord> blanks;
   private final List<Set<HexCoord>> components;

   private NoteGeometry(
      NoteView note,
      CatalogView catalog,
      Map<HexCoord, CellView> grid,
      List<HexCoord> anchors,
      Map<HexCoord, String> fixedAspect,
      Map<HexCoord, String> negatives,
      Set<HexCoord> blanks,
      List<Set<HexCoord>> components,
      int[][] compat
   ) {
      this.note = note;
      this.catalog = catalog;
      this.grid = grid;
      this.anchors = anchors;
      this.fixedAspect = fixedAspect;
      this.negatives = negatives;
      this.blanks = blanks;
      this.components = components;
      this.compat = compat;
   }

   public static NoteGeometry.BuildResult build(NoteView note, CatalogView catalog, AspectCosts costs) {
      if (note != null && !note.cells().isEmpty()) {
         Map<HexCoord, CellView> grid = note.cells();
         List<HexCoord> anchors = new ArrayList<>();
         Map<HexCoord, String> fixed = new HashMap<>();
         Map<HexCoord, String> negatives = new HashMap<>();
         Set<HexCoord> blanks = new HashSet<>();

         for (Entry<HexCoord, CellView> e : grid.entrySet()) {
            CellView cell = e.getValue();
            HexCoord h = e.getKey();
            switch (cell.kind()) {
               case ANCHOR:
                  anchors.add(h);
                  if (cell.aspectTag() != null) {
                     fixed.put(h, cell.aspectTag());
                  }
                  break;
               case FIXED:
                  if (cell.aspectTag() != null) {
                     fixed.put(h, cell.aspectTag());
                  }
                  break;
               case FREE:
                  blanks.add(h);
               case BLOCKED:
                  if (cell.aspectTag() != null) {
                     negatives.put(h, cell.aspectTag());
                  }
               case OUT_OF_BOARD:
            }
         }

         if (anchors.size() <= 1) {
            return NoteGeometry.BuildResult.invalid(SolveFailure.Code.ANCHORS_INSUFFICIENT);
         }

         int[][] compat = buildCompatibility(costs, catalog);
         List<Set<HexCoord>> comps = buildComponents(fixed, catalog);
         long anchorComps = comps.stream().filter(c -> c.stream().anyMatch(anchors::contains)).count();
         return anchorComps <= 1L
            ? NoteGeometry.BuildResult.invalid(SolveFailure.Code.ALREADY_CONNECTED)
            : NoteGeometry.BuildResult.ok(new NoteGeometry(note, catalog, grid, anchors, fixed, negatives, blanks, comps, compat));
      } else {
         return NoteGeometry.BuildResult.invalid(SolveFailure.Code.NOTE_EMPTY);
      }
   }

   private static int[][] buildCompatibility(AspectCosts costs, CatalogView catalog) {
      List<Aspect> aspects = costs.aspects();
      double[] cost = costs.unitCosts();
      int n = aspects.size();
      int[][] result = new int[n][];

      for (int i = 0; i < n; i++) {
         List<Integer> list = new ArrayList<>();
         String tagI = aspects.get(i).tag();

         for (int j = 0; j < n; j++) {
            if (i != j && !(cost[j] >= 5.0E11)) {
               String tagJ = aspects.get(j).tag();
               if (catalog.areRelatedByTag(tagI, tagJ)) {
                  list.add(j);
               }
            }
         }

         list.sort(Comparator.comparingDouble(jx -> cost[jx]));
         result[i] = list.stream().mapToInt(Integer::intValue).toArray();
      }

      return result;
   }

   private static List<Set<HexCoord>> buildComponents(Map<HexCoord, String> fixed, CatalogView catalog) {
      Map<HexCoord, Integer> compOf = new HashMap<>();
      List<Set<HexCoord>> comps = new ArrayList<>();

      for (HexCoord h : fixed.keySet()) {
         if (!compOf.containsKey(h)) {
            int ci = comps.size();
            Set<HexCoord> comp = new HashSet<>();
            ArrayDeque<HexCoord> q = new ArrayDeque<>();
            q.add(h);
            compOf.put(h, ci);

            while (!q.isEmpty()) {
               HexCoord cur = q.removeFirst();
               comp.add(cur);
               String ca = fixed.get(cur);

               for (int d = 0; d < 6; d++) {
                  HexCoord nb = cur.neighbor(d);
                  String cb = fixed.get(nb);
                  if (cb != null && !compOf.containsKey(nb) && catalog.areRelatedByTag(ca, cb)) {
                     compOf.put(nb, ci);
                     q.addLast(nb);
                  }
               }
            }

            comps.add(comp);
         }
      }

      return comps;
   }

   public NoteView note() {
      return this.note;
   }

   public CatalogView catalog() {
      return this.catalog;
   }

   public Map<HexCoord, CellView> grid() {
      return this.grid;
   }

   public List<HexCoord> anchors() {
      return this.anchors;
   }

   public Map<HexCoord, String> fixedAspect() {
      return this.fixedAspect;
   }

   public Set<HexCoord> blanks() {
      return this.blanks;
   }

   public Map<HexCoord, String> negativeAspect() {
      return this.negatives;
   }

   // 借鑑本体 ResearchDragSolver.safe() 的游戏规则（0.4.68+）：
   // 与负片要素互为关联的要素不得放在负片格的相邻处，
   // 否则解算结果在游戏内实际走不通。
   public boolean isSafeFromNegative(HexCoord h, String tag) {
      if (tag == null) {
         return true;
      } else {
         for (int d = 0; d < 6; d++) {
            String neg = this.negatives.get(h.neighbor(d));
            if (neg != null && this.catalog.areRelatedByTag(tag, neg)) {
               return false;
            }
         }

         return true;
      }
   }

   public List<Set<HexCoord>> components() {
      return this.components;
   }

   public int anchorComponentCount() {
      int n = 0;

      for (Set<HexCoord> c : this.components) {
         if (c.stream().anyMatch(this.anchors::contains)) {
            n++;
         }
      }

      return n;
   }

   public boolean isAnchorComponent(Set<HexCoord> comp) {
      for (HexCoord a : this.anchors) {
         if (comp.contains(a)) {
            return true;
         }
      }

      return false;
   }

   public record BuildResult(boolean valid, NoteGeometry geometry, SolveFailure failure) {
      public static NoteGeometry.BuildResult ok(NoteGeometry g) {
         return new NoteGeometry.BuildResult(true, g, SolveFailure.none());
      }

      public static NoteGeometry.BuildResult invalid(SolveFailure.Code code) {
         return new NoteGeometry.BuildResult(false, null, SolveFailure.of(code));
      }

      public static NoteGeometry.BuildResult invalid(SolveFailure f) {
         return new NoteGeometry.BuildResult(false, null, f);
      }
   }
}
