package com.github.tc4auto.solver.adapter;

import com.github.tc4auto.solver.domain.SolverInput;
import tc4revival.aspect.AspectCatalog;
import tc4revival.research.PlayerKnowledge;
import tc4revival.research.ResearchNote;

public final class Tc4InputSnapshot {
   private Tc4InputSnapshot() {
   }

   public static SolverInput of(AspectCatalog catalog, PlayerKnowledge knowledge, ResearchNote note) {
      Tc4CatalogAdapter cat = new Tc4CatalogAdapter(catalog);
      Tc4KnowledgeAdapter kn = new Tc4KnowledgeAdapter(knowledge, cat);
      Tc4NoteAdapter n = new Tc4NoteAdapter(note);
      return new SolverInput(cat.allAspects(), cat, kn, n);
   }
}
