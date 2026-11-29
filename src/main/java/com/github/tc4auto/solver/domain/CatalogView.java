package com.github.tc4auto.solver.domain;

import java.util.Optional;

public interface CatalogView {
   Optional<Aspect> find(String var1);

   default boolean areRelated(Aspect a, Aspect b) {
      return a != null && b != null ? this.areRelatedByTag(a.tag(), b.tag()) : false;
   }

   boolean areRelatedByTag(String var1, String var2);
}
