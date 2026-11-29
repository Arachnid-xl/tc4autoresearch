package com.github.tc4auto.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 面板背景绘制工具。
 * <p>统一「磨砂玻璃」观感：底部投影 + 半透明面板 + 细描边 + 顶部渐变条。</p>
 */
public final class ModernBackground {
   private static final int SHADOW_DY = 2;
   private static final int SHADOW_ALPHA = 1073741824;
   private static final int SHADOW_COLOR = ModernShapes.withAlpha(0x000000, SHADOW_ALPHA >>> 24);

   private ModernBackground() {
   }

   /** 全屏压暗。 */
   public static void dimScreen(GuiGraphics g, int screenW, int screenH, float dimStrength) {
      if (dimStrength > 0.0F) {
         int alpha = (int)(Math.min(1.0F, dimStrength) * 204.0F);
         g.fill(0, 0, screenW, screenH, ModernShapes.withAlpha(0x000000, alpha));
      }
   }

   /** 屏幕居中的磨砂面板。 */
   public static void frostPanel(GuiGraphics g, int screenW, int screenH, int panelW, int panelH) {
      frostPanelAt(g, (screenW - panelW) / 2, (screenH - panelH) / 2, panelW, panelH);
   }

   /** 指定位置的磨砂面板（投影 + 底板 + 描边）。 */
   public static void frostPanelAt(GuiGraphics g, int x, int y, int panelW, int panelH) {
      if (panelW <= 0 || panelH <= 0) {
         return;
      }
      ModernShapes.roundedRect(g, x, y + SHADOW_DY, panelW, panelH, SHADOW_COLOR);
      ModernShapes.roundedRect(g, x, y, panelW, panelH, ModernPalette.BG_PANEL);
      ModernShapes.roundedBorder(g, x, y, panelW, panelH, ModernPalette.BG_PANEL_EDGE);
   }

   /** 带顶部渐变条的面板。 */
   public static void frostPanelWithHeaderBar(GuiGraphics g, int x, int y, int panelW, int panelH, int barY, int barH) {
      frostPanelAt(g, x, y, panelW, panelH);
      int barX = x + 12;
      int barW = panelW - 24;
      if (barW > 0 && barH > 0) {
         ModernShapes.vGradient(
            g, barX, y + barY, barX + barW, y + barY + barH,
            ModernPalette.HEADER_GRADIENT, ModernShapes.withAlpha(ModernPalette.HEADER_GRADIENT, 0)
         );
      }
   }
}
