package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;

public final class InventoryPlanner {
   public static final int COMBINE = 0;
   public static final int PLACE = 1;
   private final CatalogView catalog;
   private final KnowledgeView knowledge;
   private final Map<String, Integer> inventory = new HashMap<>();
   private final Set<String> visiting = new HashSet<>();

   public InventoryPlanner(CatalogView catalog, KnowledgeView knowledge) {
      this.catalog = catalog;
      this.knowledge = knowledge;
   }

   public InventoryPlanner.Result build(Map<String, Integer> required) {
      List<InventoryPlanner.Step> combines = new ArrayList<>();
      Map<String, Integer> insufficient = new HashMap<>();

      for (Entry<String, Integer> e : required.entrySet()) {
         this.require(e.getKey(), e.getValue(), combines, insufficient);
      }

      return new InventoryPlanner.Result(combines, insufficient);
   }

   private void require(String tag, int count, List<InventoryPlanner.Step> out, Map<String, Integer> insufficient) {
      if (count > 0) {
         int have = this.inventory.computeIfAbsent(tag, t -> {
            Aspect ax = this.catalog.find(t).orElse(null);
            return ax == null ? 0 : this.knowledge.pool(ax);
         });
         int use = Math.min(have, count);
         this.inventory.put(tag, have - use);
         int deficit = count - use;
         if (deficit > 0) {
            Aspect a = this.catalog.find(tag).orElse(null);
            if (a == null) {
               insufficient.merge(tag, deficit, Integer::sum);
            } else if (a.canSynthesize() && this.visiting.add(tag)) {
               String x = a.components().get(0);
               String y = a.components().get(1);
               this.require(x, deficit, out, insufficient);
               this.require(y, deficit, out, insufficient);

               for (int i = 0; i < deficit; i++) {
                  out.add(InventoryPlanner.Step.combine(x, y));
               }

               this.visiting.remove(tag);
            } else {
               insufficient.merge(tag, deficit, Integer::sum);
            }
         }
      }
   }

   public record Result(List<InventoryPlanner.Step> combines, Map<String, Integer> insufficient) {
   }

   public record Step(int type, String a, String b, int q, int r) {
      public static InventoryPlanner.Step combine(String x, String y) {
         return new InventoryPlanner.Step(0, x, y, 0, 0);
      }

      public static InventoryPlanner.Step place(String tag, int q, int r) {
         return new InventoryPlanner.Step(1, tag, "", q, r);
      }
   }
}
