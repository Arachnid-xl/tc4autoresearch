package com.github.tc4auto.client;

import net.minecraft.client.Minecraft;
import com.github.tc4auto.network.Msg;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 可拖拽的模式切换按钮（画在研究台屏上的浮层按钮）。
 * <p>支持点击（快速 tap）与拖拽移动位置。位置持久化到客户端配置。</p>
 */
final class DraggableButton {
   static final int WIDTH = 64;
   static final int HEIGHT = 22;
   private static final long TAP_TIMEOUT_MS = 600L;
   private static final double DRAG_THRESHOLD_PX = 6.0;
   private static final int SHADOW_DY = 2;
   private static final int SHADOW_ALPHA = 1711276032;
   private static final int SHADOW_COLOR = ModernShapes.withAlpha(0x000000, SHADOW_ALPHA >>> 24);

   private int offX;
   private int offY;
   private boolean pressing;
   private boolean dragging;
   private boolean lastReleaseWasDragging;
   private double pressX;
   private double pressY;
   private double dragOffX;
   private double dragOffY;
   private long pressTimeMs;
   private float hoverProgress;

   DraggableButton(int initialOffX, int initialOffY) {
      this.offX = initialOffX;
      this.offY = initialOffY;
   }

   int offX() {
      return this.offX;
   }

   int offY() {
      return this.offY;
   }

   void render(GuiGraphics g, int screenWidth, int screenHeight, double mouseX, double mouseY, String label, String hoverHint, Minecraft mc) {
      boolean hoverOrDrag = this.dragging || this.hitTest(mouseX, mouseY, screenWidth, screenHeight);
      float target = hoverOrDrag ? 1.0F : 0.0F;
      this.hoverProgress = this.hoverProgress + (target - this.hoverProgress) * ModernShapes.LERP_SPEED;
      if (Math.abs(this.hoverProgress - target) < 0.001F) {
         this.hoverProgress = target;
      }

      int x = screenWidth / 2 + this.offX;
      // 拖拽时上移 1px + 悬停浮起，制造"被拎起"的视觉反馈
      int y = screenHeight / 2 + this.offY - (this.dragging ? 1 : 0) - (int)(this.hoverProgress * 1.0F);

      // 投影 → 底板 → 描边
      ModernShapes.roundedRect(g, x, y + SHADOW_DY, WIDTH, HEIGHT, SHADOW_COLOR);
      int bg = ModernShapes.lerpColor(ModernPalette.BTN_DEFAULT, ModernPalette.BTN_HOVER, this.hoverProgress);
      ModernShapes.roundedRect(g, x, y, WIDTH, HEIGHT, bg);
      int edgeColor = ModernShapes.lerpColor(ModernPalette.ACCENT_VIOLET, ModernPalette.ACCENT_GOLD, this.hoverProgress);
      ModernShapes.roundedBorder(g, x, y, WIDTH, HEIGHT, edgeColor);

      int fg = ModernShapes.lerpColor(ModernPalette.BTN_TEXT, ModernPalette.BTN_TEXT_HOVER, this.hoverProgress);
      g.drawCenteredString(mc.font, label, x + WIDTH / 2, y + 7, fg);

      // 右侧提示文字：拖拽中 / 悬停 / 常驻
      //
      // 1.0.11b（bug 3 修复）：<b>改画在按钮下方</b>。
      // 原来画在右侧（x + WIDTH + 6），按钮靠左时这段文字会压到
      // 研究台界面本体的其它元素上（用户截图里就是这样）。
      // 画在下方居中 → 永远不会横向溢出，也就不会撞到旁边的 UI。
      String hint = this.dragging ? Msg.translatable("tc4auto.gui.button_dragging").getString() : hoverHint;
      int hintColor = this.dragging
         ? ModernPalette.ACCENT_GOLD
         : (hoverOrDrag ? ModernPalette.BTN_TEXT_HOVER : ModernPalette.BTN_TEXT_SUBTLE);
      int hintY = y + HEIGHT + 3;
      g.drawCenteredString(mc.font, hint, x + WIDTH / 2, hintY, hintColor);
   }

   boolean hitTest(double mx, double my, int screenWidth, int screenHeight) {
      int x = screenWidth / 2 + this.offX;
      int y = screenHeight / 2 + this.offY;
      return mx >= x && mx < x + WIDTH && my >= y && my < y + HEIGHT;
   }

   boolean onMousePress(double mx, double my, int screenWidth, int screenHeight) {
      if (!this.hitTest(mx, my, screenWidth, screenHeight)) {
         return false;
      }

      this.pressing = true;
      this.dragging = false;
      this.pressX = mx;
      this.pressY = my;
      this.dragOffX = mx - (screenWidth / 2 + this.offX);
      this.dragOffY = my - (screenHeight / 2 + this.offY);
      this.pressTimeMs = System.currentTimeMillis();
      return true;
   }

   boolean onMouseDrag(double mx, double my, int screenWidth, int screenHeight) {
      if (!this.pressing) {
         return false;
      }

      double dx = mx - this.pressX;
      double dy = my - this.pressY;
      if (!this.dragging && dx * dx + dy * dy > DRAG_THRESHOLD_PX * DRAG_THRESHOLD_PX) {
         this.dragging = true;
      }

      if (this.dragging) {
         this.offX = clamp((int)(mx - screenWidth / 2 - this.dragOffX), -screenWidth / 2, screenWidth / 2 - WIDTH);
         this.offY = clamp((int)(my - screenHeight / 2 - this.dragOffY), -screenHeight / 2, screenHeight / 2 - HEIGHT);
         return true;
      }
      return false;
   }

   boolean onMouseRelease(double mx, double my, int screenWidth, int screenHeight, DraggableButton.ClickHandler onClick) {
      if (!this.pressing) {
         return false;
      }

      this.pressing = false;
      boolean wasDragging = this.dragging;
      this.dragging = false;
      this.lastReleaseWasDragging = wasDragging;
      boolean quickTap = System.currentTimeMillis() - this.pressTimeMs < TAP_TIMEOUT_MS;
      boolean releasedOnButton = this.hitTest(mx, my, screenWidth, screenHeight);
      if (!wasDragging && quickTap && releasedOnButton) {
         SoundFx.click();
         onClick.onClick();
      } else if (wasDragging) {
         SoundFx.dragEnd();
      }

      return releasedOnButton;
   }

   boolean justDragged() {
      return this.lastReleaseWasDragging;
   }

   /**
    * 1.0.11：强行结束当前按压/拖拽状态（不清位置）。
    *
    * <p>场景：玩家正在拖动按钮时，服务端把门禁撤销了（研究数据被重置等），
    * 按钮已经不再渲染 —— 这时必须把 {@code pressing}/{@code dragging} 清掉，
    * 否则「按下 → 门禁撤销 → 松手」会触发一次意外的模式切换。</p>
    */
   void abortPress() {
      this.pressing = false;
      this.dragging = false;
      this.lastReleaseWasDragging = false;
   }

   void savePosition() {
      ClientConfig.setModeButtonPosition(this.offX, this.offY);
   }

   void loadPosition() {
      ClientConfig.ButtonPosition pos = ClientConfig.modeButtonPosition();
      this.offX = pos.offX();
      this.offY = pos.offY();
   }

   private static int clamp(int v, int min, int max) {
      return Math.max(min, Math.min(max, v));
   }

   @FunctionalInterface
   interface ClickHandler {
      void onClick();
   }
}
