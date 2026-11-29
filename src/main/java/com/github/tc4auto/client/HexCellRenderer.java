package com.github.tc4auto.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 1.0.11b：<b>六边形格子的<b>唯一</b>画法</b>（G 键预览 / H 键轨迹共用）。
 *
 * <p><b>为什么抽出来</b>：1.0.11b 修了 H 键之后，玩家反馈
 * 「你改了 H 之后呢，G 的没有改，还是旧版的」——
 * 因为 G 的完整叠加层还在用<b>矢量描边</b>（{@code drawLine} 拼的多边形），
 * 而 H 已经换成本体像素贴图了。一眼看过去像两个时代的东西。</p>
 *
 * <p>抽出来之后：<b>H 和 G 走同一段代码</b>，
 * 以后再改格子样式只会改一处 —— <b>不可能再分叉</b>。</p>
 *
 * <p><b>画法优先级</b>：</p>
 * <ol>
 *   <li><b>本体像素贴图</b>（{@code gui/hex1} / {@code gui/hex2}）——
 *       100% 原版观感，位置由 {@link BoardGeometry#outlineOriginOf} 保证对齐；</li>
 *   <li>贴图不可用时<b>退回矢量多边形</b>（填充 + 双层描边）——
 *       保证不白屏、不一屏洋红。</li>
 * </ol>
 */
public final class HexCellRenderer {
   /**
    * 1.0.11c：<b>羊皮纸反色调</b> —— 连线 / 箭头的主体色。
    *
    * <p>玩家反馈：「箭头的颜色偏浅，有点看不清楚」。</p>
    *
    * <p><b>★ 先纠正一个想当然的假设 ★</b>：我们一直以为羊皮纸是
    * <b>米色</b>的，所以「反色调」= 深色。
    * <b>实测贴图后发现完全相反</b> ——
    * 本体的棋盘背景贴图是 {@code gui/guiresearchtable2.png}，
    * 采样结果是 <b>深褐色</b>：</p>
    * <pre>
    *   左上 32x32  → R=34 G=26 B=21
    *   中心 64x64  → R=40 G=31 B=24
    *   棋盘中带    → R=47 G=37 B=30
    *   最深处       → R=20 G=19 B=15
    * </pre>
    *
    * <p>另外 {@code hex1.png}（普通格）采样下来是<b>纯黑</b> RGB(0,0,0)，
    * {@code hex2.png}（当前步格）是<b>金色边框</b> RGB(254,193,87)。</p>
    *
    * <p><b>也就是说：整个棋盘背景都是暗的。</b>
    * 所以「羊皮纸的反色调」正确的含义是 <b>亮色</b>（而不是深色）——
    * 深墨色叠在深褐纸面上会<b>彻底隐形</b>。</p>
    *
    * <p>这里用<b>近白的浅青白</b>：在暗纸面、暗格框上最醒目，
    * 和金色边框（RGB 254,193,87）也能拉开距离。</p>
    */
   public static final int INK_COLOR = 0xFFF0F4F8;

   /**
    * 1.0.11c：羊皮纸反色调的<b>描边色</b>（深墨）——
    *
    * <p>亮色主体压在<b>金色边框</b>（当前步格子，RGB 254,193,87）上时，
    * 两者的亮度接近，靠深色描边才能保住轮廓。</p>
    */
   public static final int INK_EDGE_COLOR = 0xC0101418;

   private HexCellRenderer() {
   }

   /**
    * 画一个格子 —— <b>和轨迹图（H）用同一套画法</b>。
    *
    * @param g           图形上下文
    * @param origin      格子轮廓原点（贴图左上角）
    * @param center      格子中心
    * @param scale       缩放系数
    * @param color       颜色（ARGB）
    * @param highlight   是否是高亮格（用 {@code hex2} 不透明贴图）
    * @return 是否走了贴图路线（false 表示已降级为矢量绘制）
    */
   public static boolean drawCell(
      GuiGraphics g, double[] origin, double[] center, float scale, int color, boolean highlight
   ) {
      // 贴图路线：16×16 贴在轮廓原点，和本体完全一致
      boolean drawn = highlight
         ? VanillaCellPainter.drawHighlightCell(g, origin[0], origin[1], color)
         : VanillaCellPainter.drawPlainCell(g, origin[0], origin[1], color);

      if (drawn) {
         return true;
      }

      // 降级：矢量多边形（贴图缺失时的老画法）
      if (highlight) {
         fillHexagon(g, center[0], center[1], scale, withAlpha(color, 170));
         strokeHexagon(g, center[0], center[1], scale, color, 2);
         strokeHexagon(g, center[0], center[1], scale, 0xFFFFFFFF, 1);
      } else {
         fillHexagon(g, center[0], center[1], scale,withAlpha(color, 70));
         strokeHexagon(g, center[0], center[1], scale, withAlpha(color, 190), 1);
      }

      return false;
   }

   /**
    * 参照层格子（网格底纹）—— 只画淡框，不填充。
    *
    * @param g      图形上下文
    * @param origin 格子轮廓原点
    * @param center 格子中心
    * @param scale  缩放系数
    * @param color  颜色
    */
   public static void drawReferenceCell(
      GuiGraphics g, double[] origin, double[] center, float scale, int color
   ) {
      // 参照层用本体的 hex1 贴图（淡框）—— 和原版格子完全同源
      if (!VanillaCellPainter.drawPlainCell(g, origin[0], origin[1], color)) {
         strokeHexagon(g, center[0], center[1], scale, color, 1);
      }
   }

   /**
    * 1.0.11c：<b>羊皮纸反色调</b>的双层线 —— <b>深色描边 + 亮色主体</b>。
    *
    * <p>玩家反馈「箭头颜色偏浅、看不清楚」。</p>
    *
    * <p><b>背景实测</b>（本体贴图采样）：羊皮纸是<b>深褐</b> RGB(34,26,21)，
    * 普通格是<b>纯黑</b>，当前步格是<b>金色边框</b> RGB(254,193,87)。
    * 整个棋盘背景都是暗的 → 主体必须用<b>亮色</b>。</p>
    *
    * <p>双层的原因：亮色主体压在<b>金色边框</b>上时两者亮度接近，
    * 靠深色描边才能保住轮廓。
    * 反过来，深色描边在暗纸面上反而是"看不见的黑边" ——
    * 但它只比亮主体粗 2 像素，不影响辨识。</p>
    *
    * <p>画法：先画<b>粗一档的深色描边</b>，再画<b>细一档的亮色主体</b>。</p>
    *
    * @param g      图形上下文
    * @param x0     起点 x
    * @param y0     起点 y
    * @param x1     终点 x
    * @param y1     终点 y
    * @param width  主体粗细
    */
   public static void drawInkLine(GuiGraphics g, int x0, int y0, int x1, int y1, int width) {
      // 第一层：深色描边（比主体粗 2 像素）
      drawLine(g, x0, y0, x1, y1, INK_EDGE_COLOR, width + 2);
      // 第二层：亮色主体
      drawLine(g, x0, y0, x1, y1, INK_COLOR, width);
   }

   /**
    * 1.0.11c：<b>羊皮纸反色调</b>的箭头 —— <b>深色描边 + 亮色主体</b>。
    *
    * <p>H 键的轨迹箭头用它。玩家反馈「箭头颜色偏浅、看不清楚」——
    * 之前用的是<b>要素本体色</b>（金 / 蓝 / 绿 / 橙）叠在深褐纸面上，
    * 亮度接近所以糊在一起。改成反色调后是<b>近白浅青</b>，一眼就看得见。</p>
    *
    * @param g     图形上下文
    * @param ax    起点 x
    * @param ay    起点 y
    * @param bx    终点 x
    * @param by    终点 y
    * @param scale 缩放系数
    */
   public static void drawInkArrow(
      GuiGraphics g, double ax, double ay, double bx, double by, float scale
   ) {
      double dx = bx - ax;
      double dy = by - ay;
      double len = Math.hypot(dx, dy);

      if (len < 1.0) {
         return;
      }

      dx /= len;
      dy /= len;

      // 箭头放在线的 70% 处（靠近终点，但不到终点，避免盖住格子）。
      double tipX = ax + dx * len * 0.7;
      double tipY = ay + dy * len * 0.7;

      int size = Math.max(4, (int) Math.round(5 * scale));

      // 箭杆的两侧翼：垂直于方向
      double px = -dy;
      double py = dx;

      int x0 = (int) Math.round(tipX);
      int y0 = (int) Math.round(tipY);
      int x1 = (int) Math.round(tipX - dx * size + px * size * 0.6);
      int y1 = (int) Math.round(tipY - dy * size + py * size * 0.6);
      int x2 = (int) Math.round(tipX - dx * size - px * size * 0.6);
      int y2 = (int) Math.round(tipY - dy * size - py * size * 0.6);

      // 双层：先深色描边（粗），后亮色主体（细）
      drawLine(g, x0, y0, x1, y1, INK_EDGE_COLOR, 3);
      drawLine(g, x0, y0, x2, y2, INK_EDGE_COLOR, 3);
      drawLine(g, x0, y0, x1, y1, INK_COLOR, 1);
      drawLine(g, x0, y0, x2, y2, INK_COLOR, 1);
   }

   /** 填充六边形（内接多边形，扫描线填充）。 */
   public static void fillHexagon(GuiGraphics g, double cx, double cy, float scale, int color) {
      double[][] poly = BoardGeometry.cellShapeInset(cx, cy, scale, 1.5);

      double minY = Double.MAX_VALUE;
      double maxY = -Double.MAX_VALUE;

      for (double[] p : poly) {
         minY = Math.min(minY, p[1]);
         maxY = Math.max(maxY, p[1]);
      }

      int y0 = (int) Math.floor(minY);
      int y1 = (int) Math.ceil(maxY);

      for (int y = y0; y <= y1; y++) {
         double scan = y + 0.5;
         double[] xs = new double[2];
         int n = 0;

         for (int i = 0; i < poly.length; i++) {
            double[] a = poly[i];
            double[] b = poly[(i + 1) % poly.length];
            double ay = a[1];
            double by = b[1];

            // 跳过水平边
            if (ay == by) {
               continue;
            }

            // 判断扫描线是否落在这条边上
            if ((scan >= ay && scan < by) || (scan >= by && scan < ay)) {
               double t = (scan - ay) / (by - ay);
               double x = a[0] + t * (b[0] - a[0]);

               if (n < 2) {
                  xs[n++] = x;
               }
            }
         }

         if (n == 2) {
            int xa = (int) Math.round(Math.min(xs[0], xs[1]));
            int xb = (int) Math.round(Math.max(xs[0], xs[1]));

            if (xb > xa) {
               g.fill(xa, y, xb, y + 1, color);
            }
         }
      }
   }

   /**
    * 描六边形轮廓。
    *
    * @param g     图形上下文
    * @param cx    中心 x
    * @param cy    中心 y
    * @param scale 缩放
    * @param color 颜色
    * @param width 笔画粗细（1 = 单线，2 = 双线）
    */
   public static void strokeHexagon(
      GuiGraphics g, double cx, double cy, float scale, int color, int width
   ) {
      double[][] poly = BoardGeometry.cellShape(cx, cy, scale);
      int n = poly.length;

      for (int i = 0; i < n; i++) {
         double[] a = poly[i];
         double[] b = poly[(i + 1) % n];
         drawLine(g,
            (int) Math.round(a[0]), (int) Math.round(a[1]),
            (int) Math.round(b[0]), (int) Math.round(b[1]),
            color, width
         );
      }
   }

   /**
    * Bresenham 直线。
    *
    * @param width 笔画粗细（1 = 单线，>1 = 画 {@code width × width} 的方块笔）
    */
   public static void drawLine(
      GuiGraphics g, int x0, int y0, int x1, int y1, int color, int width
   ) {
      int dx = Math.abs(x1 - x0);
      int dy = -Math.abs(y1 - y0);
      int sx = x0 < x1 ? 1 : -1;
      int sy = y0 < y1 ? 1 : -1;
      int err = dx + dy;

      int half = Math.max(0, width / 2);

      while (true) {
         if (half <= 0) {
            g.fill(x0, y0, x0 + 1, y0 + 1, color);
         } else {
            g.fill(x0 - half, y0 - half, x0 + half + 1, y0 + half + 1, color);
         }

         if (x0 == x1 && y0 == y1) {
            break;
         }

         int e2 = 2 * err;

         if (e2 >= dy) {
            err += dy;
            x0 += sx;
         }

         if (e2 <= dx) {
            err += dx;
            y0 += sy;
         }
      }
   }

   /** 取指定 alpha（保留 RGB）。 */
   public static int withAlpha(int color, int alpha) {
      return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
   }
}
