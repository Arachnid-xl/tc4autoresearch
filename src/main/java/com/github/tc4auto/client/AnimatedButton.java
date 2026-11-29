package com.github.tc4auto.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Button.OnPress;
import net.minecraft.network.chat.Component;

/**
 * 带悬停渐变动画的按钮。
 * <p>进度 {@link #progress} 每帧向目标值（悬停=1 / 否则=0）插值，
 * 背景/描边/文字三色同步插值，形成平滑过渡。</p>
 */
public class AnimatedButton extends Button {
   /** 动画插值速度（与 {@link ModernShapes#LERP_SPEED} 一致）。 */
   protected static final float lerpSpeed = ModernShapes.LERP_SPEED;

   /** 当前动画进度：0 = 未悬停，1 = 已悬停。 */
   protected float progress;

   /** 主题配色。 */
   protected final AnimatedButton.Theme theme;

   /**
    * 1.0.11b：<b>可见性检查</b>回调。
    *
    * <p>用于滚动列表：按钮滚出可视区时<b>根本不画</b>，
    * 而不是依赖 GL 裁剪兜底。</p>
    *
    * <p><b>为什么需要这个</b>：1.0.11b 第一版滚动时，
    * 玩家报告"整个屏幕的内容都画出来了"—— GL 裁剪在那个环境没生效。
    * 所以改成"看不见就不画"，不依赖任何 GL 状态。</p>
    *
    * <p>回调签名：{@code (top, bottom) -> 该区间是否可见}。{@code null} = 永远可见。</p>
    */
   protected AnimatedButton.VisibilityCheck visibilityCheck = null;

   /** 设置可见性检查回调。 */
   public AnimatedButton withVisibilityCheck(AnimatedButton.VisibilityCheck check) {
      this.visibilityCheck = check;
      return this;
   }

   /**
    * 1.0.11b：<b>左对齐模式</b>。
    *
    * <p>默认按钮文字是<b>居中</b>（{@code drawCenteredString}）。
    * 但目标按钮是「名字 + 说明」并排的布局 ——
    * 说明文字的起点必须<b>紧跟在名字后面</b>，
    * 而居中画的文字右边位置是算不出来的（会随按钮宽度变化）。
    * 所以给目标按钮开左对齐：文字从 {@code x + padX} 开始画。</p>
    *
    * <p>没有这个开关时，说明文字的 x 是拿「名字宽度」硬算的，
    * 结果和居中的名字<b>错位</b> —— 两者直接压在一起。</p>
    */
   protected boolean leftAligned = false;
   /** 左对齐模式下的左内边距。 */
   protected int leftAlignPadX = 10;

   /** 开启左对齐（文字从左侧内边距开始画）。 */
   public AnimatedButton withLeftAlign(int padX) {
      this.leftAligned = true;
      this.leftAlignPadX = padX;
      return this;
   }

   /**
    * 1.0.11b：可见性判定函数。
    *
    * @param top 内容块顶边
    * @param bottom 内容块底边
    * @return 是否可见
    */
   @FunctionalInterface
   public interface VisibilityCheck {
      boolean isVisible(int top, int bottom);
   }

   public static AnimatedButton ofAccent(int x, int y, int width, int height, Component message, OnPress onPress) {
      return new AnimatedButton(
         x, y, width, height, message, onPress,
         new AnimatedButton.Theme(
            ModernPalette.BTN_DEFAULT, ModernPalette.BTN_HOVER,
            ModernPalette.BTN_EDGE, ModernPalette.BTN_EDGE_HOVER,
            ModernPalette.BTN_TEXT, ModernPalette.BTN_TEXT_HOVER, null
         )
      );
   }

   /**
    * 1.0.10：带<b>档位主题色</b>的按钮 —— 悬停时高亮成该档位自己的颜色。
    *
    * <p>用途：「解算模式」选择屏。玩家鼠标移到 FLASH 就该看到蓝色，
    * 移到 PRO 是橙色，而不是所有档位一律紫色（那是按钮调色板的通用色，
    * 和档位主题对不上）。</p>
    *
    * <p><b>实现要点</b>：</p>
    * <ul>
    *   <li>悬停背景 = 主题色淡染（α=56），而不是实心主题色 ——
    *       实心会盖住按钮文字，浅染既能看出色调又不抢文字；</li>
    *   <li>悬停描边 = 主题色满色，和卡片描边同一套语言；</li>
    *   <li>悬停文字 = 主题色（和卡片描述首行一致）。</li>
    * </ul>
    *
    * <p>未悬停时保持与 {@link #ofAccent} 完全一致（通用深色底 + 灰描边），
    * 所以界面整体观感不变，只有「鼠标移上去那一刻」变主题色。</p>
    */
   public static AnimatedButton ofAccent(int x, int y, int width, int height, Component message, OnPress onPress, int accent) {
      return new AnimatedButton(
         x, y, width, height, message, onPress,
         new AnimatedButton.Theme(
            ModernPalette.BTN_DEFAULT, ModernShapes.withAlpha(accent, 56),
            ModernPalette.BTN_EDGE, accent,
            ModernPalette.BTN_TEXT, ModernShapes.withAlpha(accent, 235), null
         )
      );
   }

   public static AnimatedButton ofActive(int x, int y, int width, int height, Component message, OnPress onPress, int accent) {
      return new AnimatedButton(
         x, y, width, height, message, onPress,
         new AnimatedButton.Theme(
            ModernShapes.withAlpha(accent, 51), ModernShapes.withAlpha(accent, 92),
            accent, accent,
            ModernPalette.BTN_TEXT_TINTED, ModernShapes.withAlpha(accent, 235), accent
         )
      );
   }

   protected AnimatedButton(int x, int y, int width, int height, Component message, OnPress onPress, AnimatedButton.Theme theme) {
      super(x, y, width, height, message, onPress, Button.DEFAULT_NARRATION);
      this.theme = theme;
   }

   @Override
   public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
      // 1.0.11b：滚出可视区 → 整个按钮不画（不画底、不画边、不画字）。
      if (this.visibilityCheck != null && !this.visibilityCheck.isVisible(this.getY(), this.getY() + this.height)) {
         return;
      }

      float target = this.isHoveredOrFocused() ? 1.0F : 0.0F;
      this.progress = this.progress + (target - this.progress) * lerpSpeed;
      if (Math.abs(this.progress - target) < 0.001F) {
         this.progress = target;
      }

      int bg = ModernShapes.lerpColor(this.theme.bg(), this.theme.bgHover(), this.progress);
      int edge = ModernShapes.lerpColor(this.theme.edge(), this.theme.edgeHover(), this.progress);
      int fg = ModernShapes.lerpColor(this.theme.text(), this.theme.textHover(), this.progress);
      ModernShapes.roundedRect(g, this.getX(), this.getY(), this.width, this.height, bg);
      ModernShapes.roundedBorder(g, this.getX(), this.getY(), this.width, this.height, edge);

      // 左侧强调条：悬停时从暗到亮
      if (this.theme.hasBar()) {
         int bar = ModernShapes.withAlpha(this.theme.barColor(), (int)(255.0F * (1.0F - this.progress)));
         g.fill(this.getX() + 2, this.getY() + 3, this.getX() + 5, this.getY() + this.height - 3, bar);
      }

      if (this.leftAligned) {
         // 1.0.11b：左对齐 —— 目标按钮的「名字 + 说明」并排布局需要确定的名字右边缘。
         g.drawString(Minecraft.getInstance().font, this.getMessage(),
            this.getX() + this.leftAlignPadX, this.textCenterY(), fg);
      } else {
         g.drawCenteredString(Minecraft.getInstance().font, this.getMessage(), this.getX() + this.width / 2, this.textCenterY(), fg);
      }
   }

   protected int textCenterY() {
      return this.getY() + (this.height - 8) / 2;
   }

   /**
    * 按钮配色方案。
    * @param barColor 左侧强调条颜色；{@code null} 表示不画。
    */
   protected record Theme(int bg, int bgHover, int edge, int edgeHover, int text, int textHover, Integer barColor) {
      public boolean hasBar() {
         return this.barColor != null;
      }
   }
}
