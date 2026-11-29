package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;

public final class CostAnalyzer {
   private CostAnalyzer() {
   }

   public static CostAnalyzer.Bill of(Map<String, Integer> requiredTagToCount, CatalogView catalog, KnowledgeView knowledge, int combineSteps, int placeSteps) {
      Map<String, int[]> split = new TreeMap<>();
      Map<String, Integer> insufficient = new LinkedHashMap<>();

      for (Entry<String, Integer> e : requiredTagToCount.entrySet()) {
         if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
            charge(split, insufficient, e.getKey(), e.getValue(), catalog, knowledge, new HashSet<>());
         }
      }

      List<CostAnalyzer.AspectCost> out = new ArrayList<>();

      for (Entry<String, int[]> e : split.entrySet()) {
         int[] s = e.getValue();
         out.add(new CostAnalyzer.AspectCost(e.getKey(), s[0], s[1], s[2]));
      }

      return new CostAnalyzer.Bill(List.copyOf(out), combineSteps, placeSteps, insufficient.isEmpty() ? Map.of() : Map.copyOf(insufficient));
   }

   private static void charge(
      Map<String, int[]> split, Map<String, Integer> insufficient, String tag, int count, CatalogView catalog, KnowledgeView knowledge, Set<String> visiting
   ) {
      if (count > 0) {
         int[] bucket = split.computeIfAbsent(tag, t -> new int[3]);
         int have = safePool(knowledge, tag, catalog);
         int use = Math.min(have, count);
         bucket[0] += use;
         int deficit = count - use;
         if (deficit > 0) {
            Aspect a = catalog.find(tag).orElse(null);
            if (a == null) {
               insufficient.merge(tag, deficit, Integer::sum);
            } else if (!a.canSynthesize()) {
               bucket[2] += deficit;
               insufficient.merge(tag, deficit, Integer::sum);
            } else if (!visiting.add(tag)) {
               insufficient.merge(tag, deficit, Integer::sum);
            } else {
               try {
                  bucket[1] += deficit;
                  List<String> comps = a.components();
                  if (comps.size() >= 2) {
                     int each = deficit / 2;
                     int extra = deficit - each * 2;
                     charge(split, insufficient, comps.get(0), each * 2, catalog, knowledge, visiting);
                     charge(split, insufficient, comps.get(1), deficit, catalog, knowledge, visiting);
                     if (extra > 0) {
                        charge(split, insufficient, comps.get(0), extra, catalog, knowledge, visiting);
                     }

                     return;
                  }

                  insufficient.merge(tag, deficit, Integer::sum);
               } finally {
                  visiting.remove(tag);
               }
            }
         }
      }
   }

   private static int safePool(KnowledgeView knowledge, String tag, CatalogView catalog) {
      try {
         Aspect a = catalog.find(tag).orElse(null);
         return a == null ? 0 : knowledge.pool(a);
      } catch (RuntimeException e) {
         return 0;
      }
   }

   public record AspectCost(String tag, int fromStock, int synthesized, int fromPrimal) {
      public int total() {
         return this.fromStock + this.synthesized + this.fromPrimal;
      }

      public boolean needsInk() {
         return this.synthesized > 0;
      }
   }

   public record Bill(List<CostAnalyzer.AspectCost> aspects, int combineSteps, int placeSteps, Map<String, Integer> insufficient) {
      public int distinctAspects() {
         return this.aspects.size();
      }

      public int totalAspects() {
         int n = 0;

         for (CostAnalyzer.AspectCost c : this.aspects) {
            n += c.total();
         }

         return n;
      }

      public int totalCombines() {
         return this.combineSteps;
      }

      public int kindsNeedingInk() {
         int n = 0;

         for (CostAnalyzer.AspectCost c : this.aspects) {
            if (c.needsInk()) {
               n++;
            }
         }

         return n;
      }

      public double score() {
         return this.totalAspects() + 0.5 * this.combineSteps;
      }

      public boolean hasInsufficient() {
         return this.insufficient != null && !this.insufficient.isEmpty();
      }
   }
}
