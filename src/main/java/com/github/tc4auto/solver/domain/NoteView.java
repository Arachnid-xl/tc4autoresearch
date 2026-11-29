package com.github.tc4auto.solver.domain;

import java.util.Map;

public interface NoteView {
   Map<HexCoord, CellView> cells();

   default CellView cellAt(HexCoord c) {
      CellView v = this.cells().get(c);
      return v == null ? CellView.oob() : v;
   }

   default boolean isOnBoard(HexCoord c) {
      return this.cellAt(c).kind() != CellView.Kind.OUT_OF_BOARD;
   }
}
