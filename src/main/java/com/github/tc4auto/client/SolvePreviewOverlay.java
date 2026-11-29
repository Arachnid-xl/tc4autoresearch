package com.github.tc4auto.client;

import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.SolvePlanPacket;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.ScreenEvent;
import tc4revival.aspect.Aspect;
import tc4revival.aspect.AspectCatalog;
import tc4revival.aspect.TCAspects;
import tc4revival.client.ResearchTableScreen;
import tc4revival.client.ResearchTableView;
import tc4revival.research.ResearchHex;

/**
 * 1.0.8 新增：解算结果可视化叠加层。
 *
 * <p>两种形态（按 G 键切换）：</p>
 * <ul>
 *   <li><b>轻量面板</b>（默认）—— 屏幕角落一块紧凑卡片，显示步数 / 要素 / 墨水 / 耗时。
 *       不遮挡棋盘，适合边看边操作。</li>
 *   <li><b>完整叠加层</b> —— 在研究台棋盘上高亮所有待放置的格子 + 画出连线，
 *       直观展示「系统打算怎么摆」。</li>
 * </ul>
 *
 * <p>坐标换算复用本体的 {@link ResearchTableView#pixel(ResearchHex)}，
 * 不自己重算六边形几何 —— 本体改布局时我们自动跟随。</p>
 *
 * <p>生命周期：服务端解算成功后发 {@link SolvePlanPacket} → 本类缓存计划 →
 * 在研究台渲染时消费。计划在关掉研究台或 30 秒后过期，避免陈旧数据一直挂着。</p>
 */
public final class SolvePreviewOverlay {
   /** 完整叠加层的描边色（要素本体色会覆盖它）。 */
   private static final int OUTLINE_FALLBACK = 0xFFB8F0FF;
   /**
    * 1.0.11c：连线色 —— <b>改成羊皮纸反色调</b>。
    *
    * <p>之前是浅青 (0x88B8F0FF)，玩家反馈「颜色偏浅、看不清楚」——
    * 浅色叠在棋盘背景上会糊在一起。</p>
    *
    * <p>★ 实测本体贴图后发现<b>羊皮纸是深褐色的</b> RGB(34,26,21)，
    * 所以「反色调」= <b>亮色</b>（深色叠上去会彻底隐形）。
    * 现在连线走 {@link HexCellRenderer#drawInkLine}
    * （深色描边 + 近白主体），颜色常量不再单独维护。</p>
    */
   private static final int LINK_COLOR = HexCellRenderer.INK_COLOR;
   /**
    * 面板底色 —— 1.0.11b 改成<b>深青</b>。
    *
    * <p>之前是近黑 (0xD0101418)，玩家反馈「不建议用黑色的框」——
    * 黑底在米色羊皮纸上很脏。深青底和白/青描边更清爽。</p>
    */
   private static final int PANEL_BG = 0xE0101A22;
   /** 面板描边色 —— 1.0.11b 改成<b>青色</b>（原来金色）。 */
   private static final int PANEL_EDGE = 0x80B8F0FF;
   /** 标题色 —— 1.0.11b 改成<b>纯白</b>（原来米黄）。 */
   private static final int TITLE_COLOR = 0xFFFFFFFF;
   /** 正文字色。 */
   private static final int BODY_COLOR = 0xFFE8EDF2;
   /** 次要文字色 —— 1.0.11b 改成和轨迹图（H）一致。 */
   private static final int SUBTLE_COLOR = 0xFFA8B4C0;
   /** 需要现场合成（消耗墨水）的要素标记色。 */
   private static final int SYNTH_COLOR = 0xFFFFAA7F;

   /**
    * 本体渲染格子的偏移量 —— <b>请用 {@link BoardGeometry} 统一管理</b>。
    *
    * <p>1.0.11b：这里原来写死 {@code 161} / {@code 169}，
    * 而本体真实值是 <b>169 / 83</b> —— 而且只把 {@code pt} 乘了 scale、
    * 没把偏移量乘。<b>三个错误叠加</b>，叠加层根本对不上棋盘。</p>
    */
   private static final int HEX_X_OFFSET = BoardGeometry.HEX_X_OFFSET;
   private static final int HEX_Y_OFFSET = BoardGeometry.HEX_Y_OFFSET;

   /** 计划有效期（毫秒）—— 超时自动清除，避免陈旧预览一直挂着。 */
   private static final long TTL_MS = 30_000L;

   private static volatile SolvePlanPacket plan;
   private static volatile long receivedAtMs;
   /** 完整叠加层开关（客户端本地状态，不跨端）。 */
   private static volatile boolean fullOverlay = false;
   /** 1.0.8：轻量面板的可拖动位置。 */
   private static final FloatingPanel PANEL = new FloatingPanel(FloatingPanel.Slot.PREVIEW);

   private SolvePreviewOverlay() {
   }

   // ===== 状态 =====

   /** 收到服务端的解算结果。 */
   public static void accept(SolvePlanPacket packet) {
      if (packet == null || packet.isEmpty()) {
         // 空包 = 服务端在「清掉上一轮预览」。
         clear();
      } else {
         plan = packet;
         receivedAtMs = System.currentTimeMillis();
      }
   }

   public static void clear() {
      plan = null;
      receivedAtMs = 0L;
   }

   /** 是否有可用计划（且未过期）。 */
   public static boolean hasPlan() {
      SolvePlanPacket p = plan;
      if (p == null || p.isEmpty()) {
         return false;
      }

      long age = System.currentTimeMillis() - receivedAtMs;
      return age >= 0L && age <= TTL_MS;
   }

   /** 切换轻量面板 / 完整叠加层。 */
   public static void toggleFullOverlay() {
      fullOverlay = !fullOverlay;
      SoundFx.click();
   }

   public static boolean isFullOverlay() {
      return fullOverlay;
   }

   /** 当前计划（可能为 null）。 */
   public static SolvePlanPacket current() {
      return hasPlan() ? plan : null;
   }

   // ===== 渲染入口 =====

   /**
    * 在研究台界面渲染预览。
    *
    * <p>挂在 {@code ScreenEvent.Render.Post} —— 本体界面自身的元素已经画完，
    * 我们画在最上层。</p>
    */
   public static void onScreenRender(ScreenEvent.Render.Post event) {
      Screen screen = event.getScreen();
      if (!(screen instanceof ResearchTableScreen)) {
         return;
      }

      SolvePlanPacket p = current();
      if (p == null) {
         return;
      }

      GuiGraphics g = event.getGuiGraphics();

      if (fullOverlay) {
         renderFullOverlay(g, screen, p);
      } else {
         renderMiniPanel(g, screen, p);
      }
   }

   // ===== 完整叠加层 =====

   /**
    * 在棋盘上高亮待放置的格子并画连线。
    *
    * <p>六边形格子用本体的 {@code cellOutline()} 顶点描边，
    * 位置用本体的 {@code pixel(hex)} —— 这样本体改缩放/布局时我们自动跟随。</p>
    *
    * <p>本体渲染格子的偏移（从其字节码确认）：
    * 中心 = {@code (leftPos + 161 + point.x(), topPos + 169 + point.y())}。</p>
    */
   private static void renderFullOverlay(GuiGraphics g, Screen screen, SolvePlanPacket p) {
      List<ResearchTableView.Point> outline = ResearchTableView.cellOutline();
      if (outline == null || outline.size() < 3) {
         return;
      }

      int originX = originXOf(screen);
      int originY = originYOf(screen);
      if (originX < 0 || originY < 0) {
         // 读不到本体原点 —— 宁可什么都不画，也不要画错位置误导玩家。
         return;
      }

      float scale = layoutScaleOf(screen);
      AspectCatalog catalog = catalogOrNull();

      // 先画连线（在下层），再画格子描边（在上层），避免连线盖住格子
      for (SolvePlanPacket.Placement placement : p.placements()) {
         ResearchHex hex = new ResearchHex(placement.q(), placement.r());
         double[] o = BoardGeometry.outlineOriginOf(originX, originY, hex, scale);
         double[] c = BoardGeometry.centerOf(originX, originY, hex, scale);

         if (o == null || c == null) {
            continue;
         }

         // 1.0.11b：<b>改用本体的像素贴图</b>（gui/hex1 / gui/hex2）。
         //
         // 之前这里是矢量描边（drawLine 拼的多边形），
         // 玩家反馈「G 的还是旧版」—— 和轨迹图（H）不一致：
         // 轨迹图已经换成原版像素贴图了，G 这边还是矢量多边形，
         // 一眼看过去就是两个时代的东西。
         //
         // 现在两边统一用本体的贴图 + 轮廓原点 → 观感完全一致。
         int color = placement.synthesized()
            ? SYNTH_COLOR
            : colorFor(catalog, placement.tag());

         this_drawCell(g, o, c, scale, color, placement.synthesized());
      }

      // 连线：把待放置格子按 6 邻域关系串起来。
      for (SolvePlanPacket.Placement placement : p.placements()) {
         ResearchHex hex = new ResearchHex(placement.q(), placement.r());
         double[] from = BoardGeometry.centerOf(originX, originY, hex, scale);
         if (from == null) {
            continue;
         }

         for (int dir = 0; dir < 6; dir++) {
            ResearchHex nb = hex.neighbor(dir);
            SolvePlanPacket.Placement target = find(p, nb.q(), nb.r());
            if (target == null) {
               continue;
            }

            double[] to = BoardGeometry.centerOf(originX, originY, nb, scale);
            if (to == null) {
               continue;
            }

            // 1.0.11c：<b>连线改成羊皮纸反色调</b> ——
            //
            // 玩家反馈「箭头的颜色偏浅、看不清楚」——
            // 同样的问题在 G 的连线上也存在。
            // ★ 实测本体棋盘背景贴图（gui/guiresearchtable2.png）：
            //   **它是深褐色的** RGB(34,26,21)，不是米色！
            //   所以「反色调」= **亮色**（深色叠上去会彻底隐形）。
            //
            // 现在走共享的 {@link HexCellRenderer#drawInkLine}：
            // **深色描边 + 亮色主体**，暗纸面 / 黑格框 / 金框上都清晰。
            HexCellRenderer.drawInkLine(g,
               (int) Math.round(from[0]), (int) Math.round(from[1]),
               (int) Math.round(to[0]), (int) Math.round(to[1]), 1);
         }
      }
   }

   private static SolvePlanPacket.Placement find(SolvePlanPacket p, int q, int r) {
      for (SolvePlanPacket.Placement placement : p.placements()) {
         if (placement.q() == q && placement.r() == r) {
            return placement;
         }
      }

      return null;
   }

   /**
    * 1.0.11b：画一个格子 —— <b>和轨迹图（H）用同一套画法</b>。
    *
    * <p>优先用本体的像素贴图（{@code gui/hex1} / {@code gui/hex2}），
    * 让 G 的预览和 H 的轨迹<b>观感完全一致</b> ——
    * 之前 G 这边还是矢量多边形，一眼看过去像两个时代的东西。</p>
    *
    * <p>贴图不可用时退回矢量描边，保证不会白屏。</p>
    *
    * @param g          图形上下文
    * @param origin     格子轮廓原点（贴图左上角）
    * @param center     格子中心
    * @param scale      缩放系数
    * @param color      颜色（ARGB）
    * @param synthesized 是否是需要合成的要素（用醒目的高亮框）
    */
   private static void this_drawCell(
      GuiGraphics g, double[] origin, double[] center, float scale, int color, boolean synthesized
   ) {
      // 1.0.11b：<b>和轨迹图（H）共用同一段代码</b>。
      //
      // 之前 G 这边是矢量描边（drawLine 拼的多边形），
      // 玩家反馈「G 的还是旧版」—— 一眼看过去像两个时代的东西。
      // 现在两边统一走 {@link HexCellRenderer}，<b>不可能再分叉</b>。
      HexCellRenderer.drawCell(g, origin, center, scale, color, synthesized);
   }

   // ===== 轻量面板 =====

   /**
    * 紧凑统计卡片。
    *
    * <p>1.0.8：默认在<b>左上角</b>（JEI 默认渲染在右侧，会挡住右上角），
    * 且可以按住左键拖到任意位置，位置持久化到客户端配置。</p>
    */
   private static void renderMiniPanel(GuiGraphics g, Screen screen, SolvePlanPacket p) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.font == null) {
         return;
      }

      SolvePlanPacket.Summary s = p.summary();
      String title = Msg.translatable("tc4auto.preview.title").getString();
      String line1 = Msg.translatable("tc4auto.preview.steps", s.totalSteps(), s.placeCount(), s.combineCount()).getString();
      String line2 = Msg.translatable("tc4auto.preview.aspects", s.distinctAspects(), s.totalAspects()).getString();
      String line3 = Msg.translatable("tc4auto.preview.ink", s.inkCost(), s.elapsedMs()).getString();

      int pad = 5;
      int lineH = 11;
      int w = Math.max(
         Math.max(mc.font.width(title), mc.font.width(line1)),
         Math.max(mc.font.width(line2), mc.font.width(line3))
      ) + pad * 2;
      int h = lineH * 4 + pad * 2 - 2;

      // 1.0.8：位置由玩家决定（默认左上角，避开 JEI 的右侧区域）。
      PANEL.setSize(w, h, screen.width, screen.height);
      int x = PANEL.x();
      int y = PANEL.y();

      ModernShapes.roundedRect(g, x, y, w, h, PANEL_BG);
      ModernShapes.roundedBorder(g, x, y, w, h, PANEL_EDGE);
      g.fill(x + 2, y + 2, x + 3, y + 3, TITLE_COLOR);

      g.drawString(mc.font, title, x + pad, y + pad, TITLE_COLOR, false);
      g.drawString(mc.font, line1, x + pad, y + pad + lineH, BODY_COLOR, false);
      g.drawString(mc.font, line2, x + pad, y + pad + lineH * 2, BODY_COLOR, false);
      g.drawString(mc.font, line3, x + pad, y + pad + lineH * 3, SUBTLE_COLOR, false);
   }

   // ===== 拖动 =====

   /**
    * 1.0.8：鼠标按下（开始拖动轻量面板）。
    *
    * <p>只有<b>轻量面板</b>模式可拖 —— 完整叠加层画在棋盘上，没有「面板」可言。</p>
    */
   public static boolean onMousePress(double mx, double my) {
      if (fullOverlay || !hasPlan()) {
         return false;
      }

      return PANEL.onMousePress(mx, my);
   }

   public static boolean onMouseDrag(double mx, double my, int screenW, int screenH) {
      if (fullOverlay || !hasPlan()) {
         return false;
      }

      return PANEL.onMouseDrag(mx, my, screenW, screenH);
   }

   public static boolean onMouseRelease() {
      if (fullOverlay || !hasPlan()) {
         return false;
      }

      return PANEL.onMouseRelease();
   }

   // ===== 工具 =====

   private static int colorFor(AspectCatalog catalog, String tag) {
      if (catalog != null && tag != null) {
         try {
            return catalog.find(tag).map(a -> a.color() | 0xFF000000).orElse(OUTLINE_FALLBACK);
         } catch (RuntimeException ignored) {
         }
      }

      return OUTLINE_FALLBACK;
   }

   private static AspectCatalog catalogOrNull() {
      try {
         return TCAspects.catalog();
      } catch (RuntimeException e) {
         return null;
      }
   }

   /**
    * 读取本体的布局缩放系数与棋盘原点。
    *
    * <p>本体的 {@code layoutScale} / {@code leftPos} / {@code topPos} 都是 private/protected，
    * 用反射读；读不到就按保守默认值处理（fail-open，绝不因为读不到就崩）。</p>
    */
   private static float layoutScaleOf(Screen screen) {
      return reflectFloat(screen, "layoutScale", 1.0F);
   }

   /** 读取容器界面的左上角原点 X。 */
   private static int originXOf(Screen screen) {
      // 1.0.11b：走 {@link VanillaLayout} —— 之前用 MCP 名反射，
      // 在混淆过的生产 jar 里<b>永远读不到</b>，直接返回 -1，
      // 导致整个叠加层什么都不画。
      return VanillaLayout.originX(screen);
   }

   /** 读取容器界面的左上角原点 Y。 */
   private static int originYOf(Screen screen) {
      return VanillaLayout.originY(screen);
   }

   private static float reflectFloat(Screen screen, String name, float fallback) {
      return VanillaLayout.scale(screen);
   }
}
