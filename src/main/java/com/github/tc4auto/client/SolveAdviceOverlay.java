package com.github.tc4auto.client;

import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.SolveAdvicePacket;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.ScreenEvent;
import tc4revival.client.ResearchTableScreen;

/**
 * 1.0.8：解题建议卡叠加层。
 *
 * <p>在研究台界面弹出一张卡片，说明「为什么解不出来、缺什么、怎么补」。
 * 只在收到服务端的 {@link SolveAdvicePacket} 后显示，30 秒后自动淡出。</p>
 *
 * <p><b>位置</b>：默认<b>左上角</b> —— JEI 的物品列表默认渲染在屏幕右侧，
 * 原本贴右上角会被整个盖住。左上角是 JEI 默认不占的位置。</p>
 *
 * <p><b>可拖动</b>：在卡片上按住左键即可拖到任意位置，松手后位置持久化
 * 到客户端配置（见 {@link FloatingPanel}）。</p>
 *
 * <p>设计取向：<b>不遮挡棋盘</b>。宽度自适应文本，且总高度有上限 ——
 * 建议行太多时截断并提示「还有 N 条」。</p>
 */
public final class SolveAdviceOverlay {
   /** 卡片有效期（毫秒）。 */
   private static final long TTL_MS = 30_000L;
   /** 卡片最大宽度。 */
   private static final int MAX_W = 220;
   /** 卡片最小宽度。 */
   private static final int MIN_W = 140;
   /** 卡片最大高度（超出则截断）。 */
   private static final int MAX_H = 120;
   /** 行高。 */
   private static final int LINE_H = 10;
   /** 内边距。 */
   private static final int PAD = 5;
   /** 拖拽提示条高度。 */
   private static final int HINT_H = 9;

   /**
    * 标题色 —— 1.0.11b 改成<b>纯白</b>（原来橙金）。
    *
    * <p>和轨迹图（H）、预览图（G）的标题统一。</p>
    */
   private static final int TITLE_COLOR = 0xFFFFFFFF;
   /** 普通文本色。 */
   private static final int BODY_COLOR = 0xFFE8EDF2;
   /** 缺口行颜色。 */
   private static final int MISSING_COLOR = 0xFFFF9C7A;
   /** 路线行颜色。 */
   private static final int ROUTE_COLOR = 0xFF8FD8FF;
   /** 行动建议颜色。 */
   private static final int ACTION_COLOR = 0xFF9CE8A8;
   /**
    * 面板底色 —— 1.0.11b 改成<b>深青</b>。
    *
    * <p>之前是近黑 (0xE0141018)，玩家反馈「不建议用黑色的框」——
    * 黑底在米色羊皮纸上很脏。深青底和白/青描边更清爽。</p>
    */
   private static final int PANEL_BG = 0xE0101A22;
   /** 面板描边色 —— 1.0.11b 改成<b>青色</b>（原来橙金）。 */
   private static final int PANEL_EDGE = 0x80B8F0FF;

   private static volatile SolveAdvicePacket packet;
   private static volatile long receivedAtMs;
   /** 1.0.8：可拖动的面板位置。 */
   private static final FloatingPanel PANEL = new FloatingPanel(FloatingPanel.Slot.ADVICE);

   private SolveAdviceOverlay() {
   }

   /** 收到服务端的建议卡。 */
   public static void accept(SolveAdvicePacket p) {
      if (p == null || p.isEmpty()) {
         clear();
      } else {
         packet = p;
         receivedAtMs = System.currentTimeMillis();
      }
   }

   public static void clear() {
      packet = null;
      receivedAtMs = 0L;
   }

   public static boolean hasAdvice() {
      SolveAdvicePacket p = packet;
      if (p == null || p.isEmpty()) {
         return false;
      }

      long age = System.currentTimeMillis() - receivedAtMs;
      return age >= 0L && age <= TTL_MS;
   }

   /**
    * 在研究台界面渲染建议卡。
    */
   public static void onScreenRender(ScreenEvent.Render.Post event) {
      Screen screen = event.getScreen();
      if (!(screen instanceof ResearchTableScreen)) {
         return;
      }

      SolveAdvicePacket p = packet;
      if (!hasAdvice() || p == null) {
         return;
      }

      renderCard(event.getGuiGraphics(), screen, p);
   }

   /**
    * 1.0.8：鼠标按下（开始拖动）。
    *
    * @return 是否消费了事件
    */
   public static boolean onMousePress(double mx, double my) {
      if (!hasAdvice()) {
         return false;
      }

      return PANEL.onMousePress(mx, my);
   }

   /**
    * 1.0.8：鼠标拖动。
    */
   public static boolean onMouseDrag(double mx, double my, int screenW, int screenH) {
      if (!hasAdvice()) {
         return false;
      }

      return PANEL.onMouseDrag(mx, my, screenW, screenH);
   }

   /**
    * 1.0.8：鼠标松开（落盘位置）。
    */
   public static boolean onMouseRelease() {
      if (!hasAdvice()) {
         return false;
      }

      return PANEL.onMouseRelease();
   }

   private static void renderCard(GuiGraphics g, Screen screen, SolveAdvicePacket p) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.font == null) {
         return;
      }

      String headline = p.headlineKey().isEmpty()
         ? ""
         : (p.headlineArgs() == null || p.headlineArgs().isEmpty()
            ? Msg.translatable(p.headlineKey()).getString()
            : Msg.translatable(p.headlineKey(), p.headlineArgs()).getString());

      // 先算出所有行文本，再决定卡片尺寸
      List<String> texts = new java.util.ArrayList<>();
      List<Integer> colors = new java.util.ArrayList<>();

      if (!headline.isEmpty()) {
         texts.add(headline);
         colors.add(TITLE_COLOR);
      }

      for (SolveAdvicePacket.Line line : p.lines()) {
         texts.add(resolve(line));
         colors.add(colorOf(line.kind()));
      }

      if (p.actionKey() != null && !p.actionKey().isEmpty()) {
         texts.add(Msg.translatable(p.actionKey()).getString());
         colors.add(ACTION_COLOR);
      }

      if (texts.isEmpty()) {
         return;
      }

      int contentW = 0;

      for (String t : texts) {
         contentW = Math.max(contentW, mc.font.width(t));
      }

      int w = Math.min(MAX_W, Math.max(MIN_W, contentW + PAD * 2));

      // 宽度受限时可能需要换行 —— 这里简单处理：超宽就截断加省略号。
      int maxLines = Math.max(1, (MAX_H - LINE_H * 2 - PAD * 2 - HINT_H) / LINE_H);
      boolean truncated = texts.size() > maxLines;

      if (truncated) {
         texts = new java.util.ArrayList<>(texts.subList(0, maxLines));
         colors = new java.util.ArrayList<>(colors.subList(0, maxLines));
      }

      int h = texts.size() * LINE_H + PAD * 2 + HINT_H + (truncated ? LINE_H : 0);

      // 1.0.8：位置由玩家决定（默认左上角，避开 JEI 的右侧区域）。
      PANEL.setSize(w, h, screen.width, screen.height);
      int x = PANEL.x();
      int y = PANEL.y();

      ModernShapes.roundedRect(g, x, y, w, h, PANEL_BG);
      ModernShapes.roundedBorder(g, x, y, w, h, PANEL_EDGE);
      g.fill(x + 2, y + 2, x + 3, y + h - 2, TITLE_COLOR);

      int dy = y + PAD;

      for (int i = 0; i < texts.size(); i++) {
         String t = texts.get(i);
         int color = colors.get(i);
         // 超宽的文本用省略号收尾，绝不越出卡片。
         g.drawString(mc.font, ellipsize(mc.font, t, w - PAD * 2 - 2), x + PAD, dy, color, false);
         dy += LINE_H;
      }

      if (truncated) {
         g.drawString(mc.font, Msg.translatable("tc4auto.advice.more").getString(), x + PAD, dy, BODY_COLOR, false);
         dy += LINE_H;
      }

      // 底部提示条：告诉玩家可以拖动（同时也是拖动热区的视觉提示）。
      String hint = Msg.translatable(
         PANEL.isDragging() ? "tc4auto.advice.dragging" : "tc4auto.advice.drag_hint"
      ).getString();
      g.drawString(
         mc.font, ellipsize(mc.font, hint, w - PAD * 2 - 2), x + PAD, dy,
         PANEL.isDragging() ? TITLE_COLOR : 0xFF7E8A96, false
      );
   }

   /** 解析一行建议的显示文本。 */
   private static String resolve(SolveAdvicePacket.Line line) {
      if (line.textKey() == null || line.textKey().isEmpty()) {
         return "";
      }

      if (line.args() == null || line.args().isEmpty()) {
         return Msg.translatable(line.textKey()).getString();
      }

      return Msg.translatable(line.textKey(), line.args()).getString();
   }
   private static int colorOf(SolveAdvicePacket.Kind kind) {
      if (kind == null) {
         return BODY_COLOR;
      }

      return switch (kind) {
         case TITLE -> TITLE_COLOR;
         case MISSING -> MISSING_COLOR;
         case ROUTE -> ROUTE_COLOR;
         case ACTION -> ACTION_COLOR;
         case INFO -> BODY_COLOR;
      };
   }

   /** 把过宽的文本截断并加省略号。 */
   private static String ellipsize(net.minecraft.client.gui.Font font, String text, int maxWidth) {
      if (font.width(text) <= maxWidth) {
         return text;
      }

      String suffix = "…";
      int suffixW = font.width(suffix);
      String out = text;

      while (out.length() > 1 && font.width(out) + suffixW > maxWidth) {
         out = out.substring(0, out.length() - 1);
      }

      return out + suffix;
   }
}
