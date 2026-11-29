package com.github.tc4auto.solver.domain;

import java.util.List;

public record SolverInput(List<Aspect> aspects, CatalogView catalog, KnowledgeView knowledge, NoteView note) {
   public SolverInput {
      aspects = List.copyOf(aspects);
   }
}
