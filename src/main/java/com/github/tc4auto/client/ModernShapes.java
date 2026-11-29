package com.github.tc4auto.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 轻量绘制工具：圆角矩形、渐变、胶囊、进度条。
 * <p>全部基于 {@link GuiGraphics#fill} 逐像素绘制，不依赖任何外部贴图/着色器，
 * 保证在 1.20.1 Forge 各环境一致表现。</p>
 */
public final class ModernShapes {
   /** 默认圆角半径（像素）。 */
   public static final int RADIUS = 2;
   /** 动画插值速度。 */
   public static final float LERP_SPEED = 0.2F;

   private ModernShapes() {
   }

   /**
    * 圆角矩形填充。
    * <p>用「中间实心方块 + 上下收窄两行」的方式近似圆角，视觉上比纯方块柔和。</p>
    */
   public static void roundedRect(GuiGraphics g, int x, int y, int w, int h, int color) {
      if (w <= 0 || h <= 0) {
         return;
      }
      if (w >= 6 && h >= 6) {
         int x2 = x + w;
         int y2 = y + h;
         g.fill(x + 2, y, x2 - 2, y + 1, color);
         g.fill(x + 2, y2 - 1, x2 - 2, y2, color);
         g.fill(x, y + 2, x2, y2 - 2, color);
      } else {
         g.fill(x, y, x + w, y + h, color);
      }
   }

   /** 圆角描边（只画边，不填充内部）。 */
   public static void roundedBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
      if (w <= 0 || h <= 0) {
         return;
      }
      if (w >= 6 && h >= 6) {
         int x2 = x + w;
         int y2 = y + h;
         g.fill(x + 2, y, x2 - 2, y + 1, color);
         g.fill(x + 2, y2 - 1, x2 - 2, y2, color);
         g.fill(x, y + 2, x + 1, y2 - 2, color);
         g.fill(x2 - 1, y + 2, x2, y2 - 2, color);
         g.fill(x + 1, y + 1, x + 2, y + 2, color);
         g.fill(x2 - 2, y + 1, x2 - 1, y + 2, color);
         g.fill(x + 1, y2 - 2, x + 2, y2 - 1, color);
         g.fill(x2 - 2, y2 - 2, x2 - 1, y2 - 1, color);
      } else {
         g.fill(x, y, x + w, y + 1, color);
         g.fill(x, y + h - 1, x + w, y + h, color);
         g.fill(x, y, x + 1, y + h, color);
         g.fill(x + w - 1, y, x + w, y + h, color);
      }
   }

   /** 胶囊形（两端半圆）填充 —— 用于徽章 / 计数标签。 */
   public static void pill(GuiGraphics g, int x, int y, int w, int h, int color) {
      if (w <= 0 || h <= 0) {
         return;
      }
      if (h < 3 || w < 6) {
         g.fill(x, y, x + w, y + h, color);
         return;
      }
      int r = h / 2;
      int x2 = x + w;
      int y2 = y + h;
      // 中间矩形
      g.fill(x + r, y, x2 - r, y2, color);
      // 上下收窄
      g.fill(x + 1, y, x2 - 1, y + 1, color);
      g.fill(x + 1, y2 - 1, x2 - 1, y2, color);
      // 左右端头
      g.fill(x, y + 1, x + 1, y2 - 1, color);
      g.fill(x2 - 1, y + 1, x2, y2 - 1, color);
   }

   /** 垂直渐变（top → bottom）。 */
   public static void vGradient(GuiGraphics g, int x1, int y1, int x2, int y2, int top, int bottom) {
      int h = y2 - y1;
      if (h <= 0 || x2 <= x1) {
         return;
      }
      for (int i = 0; i < h; i++) {
         float t = h == 1 ? 0.0F : (float)i / (h - 1);
         g.fill(x1, y1 + i, x2, y1 + i + 1, lerpColor(top, bottom, t));
      }
   }

   /** 水平渐变（left → right）。 */
   public static void hGradient(GuiGraphics g, int x1, int y1, int x2, int y2, int left, int right) {
      int w = x2 - x1;
      if (w <= 0 || y2 <= y1) {
         return;
      }
      for (int i = 0; i < w; i++) {
         float t = w == 1 ? 0.0F : (float)i / (w - 1);
         g.fill(x1 + i, y1, x1 + i + 1, y2, lerpColor(left, right, t));
      }
   }

   /**
    * 发光描边（外圈半透明 + 内圈实色）。
    * <p>用于「当前选中 / 需强调」的行，视觉上比单色描边更突出。</p>
    */
   public static void glowBorder(GuiGraphics g, int x, int y, int w, int h, int color, int alpha) {
      roundedBorder(g, x - 1, y - 1, w + 2, h + 2, withAlpha(color, alpha / 2));
      roundedBorder(g, x, y, w, h, withAlpha(color, alpha));
   }

   /**
    * 细进度条。
    * @param value 0..1，超出范围自动夹紧；<=0 或 >=1 时不绘制。
    */
   public static void progressBar(GuiGraphics g, int x, int y, int w, int h, float value, int bg, int fg) {
      if (w <= 0 || h <= 0) {
         return;
      }
      g.fill(x, y, x + w, y + h, bg);
      float v = Math.max(0.0F, Math.min(1.0F, value));
      int fillW = Math.round(w * v);
      if (fillW > 0) {
         g.fill(x, y, x + fillW, y + h, fg);
      }
   }

   /** 颜色线性插值。 */
   public static int lerpColor(int from, int to, float t) {
      if (t <= 0.0F) {
         return from;
      }
      if (t >= 1.0F) {
         return to;
      }
      int a = lerpByte(from >>> 24 & 0xFF, to >>> 24 & 0xFF, t);
      int r = lerpByte(from >>> 16 & 0xFF, to >>> 16 & 0xFF, t);
      int g = lerpByte(from >>> 8 & 0xFF, to >>> 8 & 0xFF, t);
      int b = lerpByte(from & 0xFF, to & 0xFF, t);
      return a << 24 | r << 16 | g << 8 | b;
   }

   private static int lerpByte(int from, int to, float t) {
      return (int)(from + (to - from) * t);
   }

   /** 替换 alpha 通道。 */
   public static int withAlpha(int argb, int alpha) {
      int a = Math.max(0, Math.min(255, alpha));
      return a << 24 | argb & 16777215;
   }

   /** 取 alpha 通道。 */
   public static int alphaOf(int argb) {
      return argb >>> 24 & 0xFF;
   }

   /** 把 alpha 通道按系数缩放（factor > 1 提亮，< 1 变淡）。 */
   public static int fade(int argb, float factor) {
      int a = (int)(alphaOf(argb) * factor);
      return withAlpha(argb, Math.max(0, Math.min(255, a)));
   }
}
