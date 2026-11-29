package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.KnowledgeView;
import com.github.tc4auto.solver.domain.NoteView;

public record SolverContext(NoteView note, NoteGeometry geometry, AspectCosts costs, KnowledgeView knowledge, SolveFailure failure) {
   public static SolverContext build(NoteView note, AspectCosts costs) {
      NoteGeometry.BuildResult br = NoteGeometry.build(note, costs.catalog(), costs);
      return !br.valid()
         ? new SolverContext(note, null, costs, costs.knowledge(), br.failure())
         : new SolverContext(note, br.geometry(), costs, costs.knowledge(), SolveFailure.none());
   }

   public boolean valid() {
      return this.geometry != null;
   }
}
