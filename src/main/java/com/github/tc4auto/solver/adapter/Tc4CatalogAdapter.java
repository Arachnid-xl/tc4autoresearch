package com.github.tc4auto.solver.adapter;

import com.github.tc4auto.solver.domain.CatalogView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tc4revival.aspect.Aspect;
import tc4revival.aspect.AspectCatalog;

public final class Tc4CatalogAdapter implements CatalogView {
   private final Map<String, Aspect> srcByTag;
   private final Map<String, com.github.tc4auto.solver.domain.Aspect> domainByTag;
   private final AspectCatalog src;

   public Map<String, Aspect> srcByTagView() {
      return this.srcByTag;
   }

   public Tc4CatalogAdapter(AspectCatalog src) {
      this.src = src;
      this.srcByTag = new HashMap<>();
      this.domainByTag = new HashMap<>();

      for (Aspect a : src.all()) {
         this.srcByTag.put(a.tag(), a);
         this.domainByTag.put(a.tag(), toDomain(a));
      }
   }

   public List<com.github.tc4auto.solver.domain.Aspect> allAspects() {
      return List.copyOf(this.domainByTag.values());
   }

   @Override
   public Optional<com.github.tc4auto.solver.domain.Aspect> find(String tag) {
      return Optional.ofNullable(this.domainByTag.get(tag));
   }

   @Override
   public boolean areRelatedByTag(String tagA, String tagB) {
      Aspect a = this.srcByTag.get(tagA);
      Aspect b = this.srcByTag.get(tagB);
      return a != null && b != null ? this.src.areRelated(a, b) : false;
   }

   private static com.github.tc4auto.solver.domain.Aspect toDomain(Aspect a) {
      boolean primal = a.isPrimal();
      List<String> comps = a.components();
      return new com.github.tc4auto.solver.domain.Aspect(a.tag(), primal, comps);
   }
}
