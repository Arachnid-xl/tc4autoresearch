package com.github.tc4auto.solver.adapter;

import com.github.tc4auto.solver.domain.CellView;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.solver.domain.NoteView;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import tc4revival.research.ResearchHex;
import tc4revival.research.ResearchNote;
import tc4revival.research.ResearchNote.Cell;

public final class Tc4NoteAdapter implements NoteView {
   private static final java.lang.reflect.Method NEGATIVE_PROBE = probeNegative();
   private final Map<HexCoord, CellView> cells;

   // 本体 0.4.68 引入负片要素；0.4.7~0.4.67 的 Cell 没有 negative()。
   // 反射探测：方法不存在视为无负片，保证宽版本兼容（方案乙：反射兜底）。
   private static java.lang.reflect.Method probeNegative() {
      try {
         return Cell.class.getMethod("negative");
      } catch (NoSuchMethodException e) {
         return null;
      }
   }

   private static boolean isNegative(Cell cell) {
      if (NEGATIVE_PROBE == null) {
         return false;
      }
      try {
         return Boolean.TRUE.equals(NEGATIVE_PROBE.invoke(cell));
      } catch (ReflectiveOperationException | RuntimeException e) {
         return false;
      }
   }

   public Tc4NoteAdapter(ResearchNote note) {
      Map<HexCoord, CellView> m = new HashMap<>();
      Map<ResearchHex, Cell> grid = note.grid();
      if (grid != null) {
         for (Entry<ResearchHex, Cell> e : grid.entrySet()) {
            HexCoord k = new HexCoord(e.getKey().q(), e.getKey().r());
            m.put(k, toCellView(e.getValue()));
         }
      }

      this.cells = Collections.unmodifiableMap(m);
   }

   @Override
   public Map<HexCoord, CellView> cells() {
      return this.cells;
   }

   private static CellView toCellView(Cell cell) {
      if (cell == null) {
         return CellView.free();
      } else if (isNegative(cell)) {
         // 负片格（0.4.68+）：不可填入、不可穿过，寻路层自然避开。
         // tag 一并保留，供 safe() 邻接规则（与本体 ResearchDragSolver 对齐）使用。
         return CellView.blocked(cell.aspect());
      } else if (cell.anchor()) {
         return CellView.anchor(cell.aspect());
      } else {
         return cell.occupied() ? CellView.fixed(cell.aspect()) : CellView.free();
      }
   }
}
