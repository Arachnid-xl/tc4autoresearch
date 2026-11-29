package com.github.tc4auto.solver.domain;

public interface KnowledgeView {
   int pool(Aspect var1);

   default int poolByTag(String tag) {
      Aspect a = this.lookup(tag);
      return a == null ? 0 : this.pool(a);
   }

   Aspect lookup(String var1);
}
