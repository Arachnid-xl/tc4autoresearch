package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AspectCosts {
   public static final double INF = 1.0E12;
   public static final double EPS = 1.0E-9;
   private final List<Aspect> aspects;
   private final Map<String, Integer> aspectId;
   private final CatalogView catalog;
   private final KnowledgeView knowledge;
   private final double[] unitCost;
   private final Map<String, Double> memo = new HashMap<>();

   public AspectCosts(List<Aspect> aspects, CatalogView catalog, KnowledgeView knowledge) {
      this.aspects = aspects;
      this.catalog = catalog;
      this.knowledge = knowledge;
      this.aspectId = new HashMap<>();

      for (int i = 0; i < aspects.size(); i++) {
         this.aspectId.put(aspects.get(i).tag(), i);
      }

      this.unitCost = new double[aspects.size()];
   }

   public void compute() {
      for (int i = 0; i < this.aspects.size(); i++) {
         this.unitCost[i] = this.costById(i, new HashSet<>());
      }
   }

   public double minimumReachableCost() {
      double best = 1.0E12;

      for (double c : this.unitCost) {
         if (c < best) {
            best = c;
         }
      }

      return best;
   }

   public double unitCost(int aspectId) {
      return this.unitCost[aspectId];
   }

   public double[] unitCosts() {
      return this.unitCost;
   }

   public boolean isReachable(int aspectId) {
      return this.unitCost[aspectId] < 5.0E11;
   }

   public int idOf(String tag) {
      Integer id = this.aspectId.get(tag);
      return id == null ? -1 : id;
   }

   public Aspect aspect(int id) {
      return this.aspects.get(id);
   }

   public List<Aspect> aspects() {
      return this.aspects;
   }

   public Map<String, Integer> aspectId() {
      return this.aspectId;
   }

   public CatalogView catalog() {
      return this.catalog;
   }

   public KnowledgeView knowledge() {
      return this.knowledge;
   }

   private double costById(int id, Set<String> visiting) {
      String tag = this.aspects.get(id).tag();
      Double cached = this.memo.get(tag);
      if (cached != null) {
         return cached;
      }

      if (!visiting.add(tag)) {
         return 1.0E12;
      }

      Aspect a = this.aspects.get(id);
      double result;
      if (this.knowledge.pool(a) > 0) {
         result = 1.0;
      } else if (a.primal()) {
         result = 1.0E12;
      } else {
         List<String> c = a.components();
         if (!a.canSynthesize()) {
            result = 1.0E12;
         } else {
            double x = this.costByTag(c.get(0), visiting);
            double y = this.costByTag(c.get(1), visiting);
            result = !(x >= 5.0E11) && !(y >= 5.0E11) ? 1.0 + x + y : 1.0E12;
         }
      }

      visiting.remove(tag);
      this.memo.put(tag, result);
      return result;
   }

   private double costByTag(String tag, Set<String> visiting) {
      Double cached = this.memo.get(tag);
      if (cached != null) {
         return cached;
      } else {
         Integer id = this.aspectId.get(tag);
         if (id == null) {
            this.memo.put(tag, 1.0E12);
            return 1.0E12;
         } else {
            return this.costById(id, visiting);
         }
      }
   }
}
