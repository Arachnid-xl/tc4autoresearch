package com.github.tc4auto.solver.adapter;

import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.Map;
import java.util.Objects;
import tc4revival.aspect.Aspect;
import tc4revival.research.PlayerKnowledge;

public final class Tc4KnowledgeAdapter implements KnowledgeView {
   private final PlayerKnowledge src;
   private final Map<String, Aspect> srcByTag;

   public Tc4KnowledgeAdapter(PlayerKnowledge src, Tc4CatalogAdapter catalog) {
      this.src = src;
      this.srcByTag = catalog.srcByTagView();
   }

   @Override
   public int pool(com.github.tc4auto.solver.domain.Aspect aspect) {
      Objects.requireNonNull(aspect, "aspect");
      Aspect srcAspect = this.srcByTag.get(aspect.tag());
      return srcAspect == null ? 0 : this.src.pool(srcAspect);
   }

   @Override
   public com.github.tc4auto.solver.domain.Aspect lookup(String tag) {
      Aspect a = this.srcByTag.get(tag);
      return a == null ? null : new com.github.tc4auto.solver.domain.Aspect(a.tag(), a.isPrimal(), a.components());
   }
}
