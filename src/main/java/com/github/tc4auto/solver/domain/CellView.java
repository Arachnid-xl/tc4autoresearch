package com.github.tc4auto.solver.domain;

public interface CellView {
   CellView.Kind kind();

   default String aspectTag() {
      return null;
   }

   default boolean isAnchor() {
      return this.kind() == CellView.Kind.ANCHOR;
   }

   default boolean isFixed() {
      return this.kind() == CellView.Kind.FIXED || this.kind() == CellView.Kind.ANCHOR;
   }

   default boolean isFree() {
      return this.kind() == CellView.Kind.FREE;
   }

   default boolean isBlocked() {
      return this.kind() == CellView.Kind.BLOCKED;
   }

   static CellView anchor(String aspectTag) {
      return new CellView.CellImpl(CellView.Kind.ANCHOR, aspectTag);
   }

   static CellView fixed(String aspectTag) {
      return new CellView.CellImpl(CellView.Kind.FIXED, aspectTag);
   }

   static CellView free() {
      return new CellView.CellImpl(CellView.Kind.FREE, null);
   }

   static CellView blocked() {
      return blocked(null);
   }

   static CellView blocked(String negativeAspectTag) {
      return new CellView.CellImpl(CellView.Kind.BLOCKED, negativeAspectTag);
   }

   static CellView oob() {
      return new CellView.CellImpl(CellView.Kind.OUT_OF_BOARD, null);
   }

   record CellImpl(CellView.Kind kind, String aspectTag) implements CellView {
   }

   enum Kind {
      ANCHOR,
      FIXED,
      FREE,
      BLOCKED,
      OUT_OF_BOARD;
   }
}
