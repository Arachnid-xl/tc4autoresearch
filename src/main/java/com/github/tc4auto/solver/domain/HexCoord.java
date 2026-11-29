package com.github.tc4auto.solver.domain;

public record HexCoord(int q, int r) {
   public static final int[] ALL_DIRS = new int[]{0, 1, 2, 3, 4, 5};

   public HexCoord neighbor(int dir) {
      return switch (dir) {
         case 0 -> new HexCoord(this.q + 1, this.r - 1);
         case 1 -> new HexCoord(this.q + 1, this.r);
         case 2 -> new HexCoord(this.q, this.r + 1);
         case 3 -> new HexCoord(this.q - 1, this.r + 1);
         case 4 -> new HexCoord(this.q - 1, this.r);
         case 5 -> new HexCoord(this.q, this.r - 1);
         default -> throw new IllegalArgumentException("dir out of range [0,5]: " + dir);
      };
   }

   // 与本体 ResearchDragSolver 相同的中心距离定义（等长路径优先靠近中心用）
   public int centerDistance() {
      return this.q * this.q + this.q * this.r + this.r * this.r;
   }

   public int distanceTo(HexCoord o) {
      int dq = this.q - o.q;
      int dr = this.r - o.r;
      int ds = -(dq + dr);
      int absDq = Math.abs(dq);
      int absDr = Math.abs(dr);
      int absDs = Math.abs(ds);
      return (Math.max(absDq, Math.max(absDr, absDs)) + 1) / 2;
   }
}
