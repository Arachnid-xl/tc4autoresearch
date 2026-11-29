package com.github.tc4auto.solver.domain;

import java.util.List;
import java.util.Objects;

public record Aspect(String tag, boolean primal, List<String> components) {
   public Aspect(String tag, boolean primal, List<String> components) {
      Objects.requireNonNull(tag, "tag");
      Objects.requireNonNull(components, "components");
      if (primal) {
         if (!components.isEmpty()) {
            throw new IllegalArgumentException("primal aspect must have empty components: " + tag);
         }
      } else if (components.size() != 2) {
         throw new IllegalArgumentException("compound aspect must have exactly 2 components: " + tag + " -> " + components);
      }

      components = List.copyOf(components);
      this.tag = tag;
      this.primal = primal;
      this.components = components;
   }

   public boolean canSynthesize() {
      return !this.primal && this.components.size() == 2;
   }
}
