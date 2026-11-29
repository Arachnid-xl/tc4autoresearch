package com.github.tc4auto.client;

import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.SolveTracePacket;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.ScreenEvent;
import tc4revival.aspect.AspectCatalog;
import tc4revival.aspect.TCAspects;
import tc4revival.client.ResearchTableScreen;
import tc4revival.client.ResearchTableView;
import tc4revival.research.ResearchHex;

/**
 * 1.0.11 新增：<b>解算轨迹回放</b>（功能 A，客户端部分）。
 *
 * <p><b>它做什么</b>：解算成功后，服务端把解算过程录成一条轨迹
 * （见 {@link SolveTracePacket}）发过来。本类把它<b>逐步回放</b>：</p>
 * <ul>
 *   <li>棋盘上<b>高亮当前这一步</b>要放的格子（用要素本体色）；</li>
 *   <li>已经走过的那几步用<b>淡色</b>留在棋盘上 —— 一眼看出
 *       「解是从这儿开始的、往这边走的」；</li>
 *   <li>底部一条<b>进度条</b> + 「第 N / M 步」；</li>
 *   <li>按 <b>空格</b>前进 / 后退，按 <b>R</b> 重播，按 <b>Esc</b> 关闭。</li>
 * </ul>
 *
 * <p><b>为什么不让它自动播放</b>：解算路径动辄几十上百步，
 * 自动播放会晃得玩家看不清。手动步进让玩家<b>自己控制节奏</b>，
 * 想看哪一步看哪一步。</p>
 *
 * <p><b>坐标换算</b>复用本体的 {@link ResearchTableView#pixel(ResearchHex)}
 * 与 {@link ResearchTableView#cellOutline()} —— 不自己重算六边形几何，
 * 本体改缩放/布局时我们自动跟随。</p>
 */
public final class SolveTraceReplay {
   /** 本体渲染格子的 X 偏移（相对容器界面 leftPos）。 */
   private static final int HEX_X_OFFSET = BoardGeometry.HEX_X_OFFSET;
   /** 本体渲染格子的 Y 偏移（相对容器界面 topPos）。 */
   private static final int HEX_Y_OFFSET = BoardGeometry.HEX_Y_OFFSET;

   /**
    * 面板底色 —— 1.0.11b 改成<b>深青</b>。
    *
    * <p>之前是近黑 (0xE0101418)，玩家反馈「不建议用黑色的框」——
    * 黑底在米色羊皮纸上很脏。深青底和白/青描边更清爽，
    * 也和本体画面的暖色调区分开，一眼就知道是我们的 UI。</p>
    */
   private static final int PANEL_BG = 0xE0101A22;
   /** 面板描边色 —— 1.0.11b 改成<b>青色</b>（原来金色）。 */
   private static final int PANEL_EDGE = 0x80B8F0FF;
   /** 标题色。 */
   private static final int TITLE_COLOR = 0xFFFFFFFF;
   /** 正文字色。 */
   private static final int BODY_COLOR = 0xFFE8EDF2;
   /** 次要文字色。 */
   private static final int SUBTLE_COLOR = 0xFFA8B4C0;
   /** 当前步高亮色 —— 1.0.11b 改成<b>纯白</b>（原来金色）。 */
   private static final int CURRENT_COLOR = 0xFFFFFFFF;
   /**
    * 已走过的步的颜色 —— 1.0.11b 新增，<b>淡青</b>。
    *
    * <p>用来和当前步的纯白框区分开，也让玩家一眼看出「已经走过 / 还没走到」。</p>
    */
   private static final int PAST_COLOR = 0xFF7FD4E8;
   /** 进度条底色。 */
   private static final int BAR_BG = 0x40606A76;
   /** 进度条前景色。 */
   private static final int BAR_FG = 0xFF7FD4E8;
   /** 1.0.11b：诊断行颜色（醒目，方便玩家截图反馈）。 */
   private static final int DIAG_COLOR = 0xFF7FD1FF;

   // ===== 1.0.11b：控制条可拖动 =====

   /** 控制条相对屏幕左边缘的偏移。 */
   private static int barOffX = Integer.MIN_VALUE;
   /** 控制条相对屏幕底边的偏移（向上为正）。 */
   private static int barOffY = 8;
   /** 正在拖动控制条。 */
   private static boolean barDragging = false;
   /** 拖动起点（鼠标）。 */
   private static double dragStartX;
   private static double dragStartY;
   /** 拖动起点（控制条偏移）。 */
   private static int dragStartOffX;
   private static int dragStartOffY;

   private static volatile SolveTracePacket trace;
   private static volatile int cursor;
   /** 是否正在回放（未展开 = 不占用界面）。 */
   private static volatile boolean active;
   /** 1.0.11b：诊断日志是否已打过（避免每帧刷屏）。 */
   private static boolean diagLogged = false;

   private SolveTraceReplay() {
   }

   // ===== 状态 =====

   /** 收到服务端的轨迹。 */
   public static void accept(SolveTracePacket packet) {
      if (packet == null || packet.isEmpty()) {
         clear();
      } else {
         trace = packet;
         cursor = 0;
         active = true;
         diagLogged = false;
         // 1.0.11b：记一条 —— 玩家报「面板不出现」时，日志里能立刻确认
         // 包到底有没有到客户端、带了几个格子。
         com.github.tc4auto.TC4AutoResearch.LOGGER.info(
            "[TC4Auto] 收到解算轨迹：{} 步（总 {} 步{}），首格 q={} r={} tag={}",
            packet.steps().size(),
            packet.summary().totalSteps(),
            packet.summary().truncated() ? "，已截断" : "",
            packet.steps().get(0).q(),
            packet.steps().get(0).r(),
            packet.steps().get(0).tag()
         );
      }
   }

   public static void clear() {
      trace = null;
      cursor = 0;
      active = false;
   }

   /**
    * 1.0.11b：切换「在格子上标 hex 坐标」（按 <b>Shift+H</b>）。
    *
    * @return 切换后的状态
    */
   public static boolean toggleHexLabels() {
      return TraceVisualToggle.toggleHexLabels();
   }

   public static boolean isShowHexLabels() {
      return TraceVisualToggle.hexLabelsEnabled();
   }

   /**
    * 1.0.11b：切换「棋盘上的轨迹视觉效果」（按 <b>H</b>）。
    *
    * <p>关掉后 {@link #renderTraceOnBoard} 直接跳过 ——
    * 棋盘上不画格子高亮、不画连线、不画步号，
    * 只保留下方的文字控制条（步数、当前要素、T/Shift+T 提示）。</p>
    *
    * @return 切换后的状态
    */
   public static boolean toggleBoardVisuals() {
      return TraceVisualToggle.toggleBoardVisuals();
   }

   /**
    * 1.0.11b：棋盘视觉效果是否开启。
    */
   public static boolean isBoardVisualsEnabled() {
      return TraceVisualToggle.boardVisualsEnabled();
   }

   public static boolean isActive() {
      return active && trace != null && !trace.isEmpty();
   }

   public static int cursor() {
      return cursor;
   }

   public static int totalSteps() {
      SolveTracePacket t = trace;
      return t == null ? 0 : t.steps().size();
   }

   // ===== 交互 =====

   /**
    * 前进一步。
    *
    * <p><b>1.0.11b</b>：如果面板被玩家按 H 关掉了，
    * 这一步会把面板<b>唤回来</b> —— 因为玩家既然在步进，
    * 就说明他还想看轨迹。</p>
    */
   public static void stepForward() {
      if (!isActive()) {
         return;
      }

      TraceVisualToggle.setPanelVisible(true);

      if (cursor < trace.steps().size() - 1) {
         cursor++;
         SoundFx.click();
      }
   }

   /**
    * 后退一步。
    *
    * <p><b>1.0.11b</b>：和 {@link #stepForward()} 一样，
    * 面板被关掉时会被唤回来。</p>
    */
   public static void stepBack() {
      if (!isActive()) {
         return;
      }

      TraceVisualToggle.setPanelVisible(true);

      if (cursor > 0) {
         cursor--;
         SoundFx.click();
      }
   }

   /** 回到开头重播。 */
   public static void restart() {
      if (!isActive()) {
         return;
      }

      cursor = 0;
      SoundFx.click();
   }

   /** 跳到结尾（看最终摆法）。 */
   public static void jumpToEnd() {
      if (!isActive()) {
         return;
      }

      cursor = Math.max(0, trace.steps().size() - 1);
      SoundFx.click();
   }

   /** 关闭回放。 */
   public static void close() {
      if (active) {
         SoundFx.click();
      }

      clear();
   }

   // ===== 渲染 =====

   /**
    * 1.0.11b：在研究台界面渲染回放。
    *
    * <p>挂在 {@code ScreenEvent.Render.Post} —— 本体界面自身的元素已经画完，
    * 我们画在最上层。</p>
    */
   public static void onScreenRender(ScreenEvent.Render.Post event) {
      Screen screen = event.getScreen();

      if (!(screen instanceof ResearchTableScreen) || !isActive()) {
         return;
      }

      GuiGraphics g = event.getGuiGraphics();

      // 1.0.11b：<b>棋盘视觉效果总开关</b>（按 H 切换）。
      //
      // 关掉时棋盘上完全不画任何轨迹图。
      if (TraceVisualToggle.boardVisualsEnabled()) {
         renderTraceOnBoard(g, screen, trace);
      }

      // 1.0.11b：<b>控制条面板</b>。
      //
      // 玩家原话：「按下 H 键之后，不应该存在这个面板的」——
      // 按 H 之后画面上<b>一个像素都不该留</b>。
      // （之前我自作主张改成了「紧凑小条」，玩家明确否决了。）
      //
      // 所以这里只有一个判断：面板可见就画，不可见就<b>什么都不画</b>。
      // 玩家想再回来，按 <b>T</b> 步进就会把面板唤回来（见 stepForward）。
      if (TraceVisualToggle.panelVisible()) {
         renderControlBar(g, screen, trace);
      }
   }

   // ===== 1.0.11b：控制条拖动 =====

   /**
    * 1.0.11b：鼠标按下 —— 如果点在控制条标题上，开始拖动。
    *
    * @return 是否接管了这次按下（接管了就不要再让本体处理）
    */
   public static boolean onMousePress(Screen screen, double mouseX, double mouseY) {
      if (!(screen instanceof ResearchTableScreen) || !isActive()) {
         return false;
      }

      // 1.0.11b：<b>先看是不是点了步进按钮</b> ——
      // 按钮在标题栏上，和拖动把手重叠，所以必须<b>先判按钮</b>。
      if (clickStepButton(screen, mouseX, mouseY)) {
         return true;
      }

      return onBarPress(screen, mouseX, mouseY);
   }

   /**
    * 1.0.11b：鼠标拖动。
    */
   public static boolean onMouseDrag(Screen screen, double mouseX, double mouseY) {
      if (!isBarDragging()) {
         return false;
      }

      onBarDrag(screen, mouseX, mouseY);
      return true;
   }

   /**
    * 1.0.11b：鼠标松开 —— 结束拖动。
    */
   public static boolean onMouseRelease(Screen screen) {
      if (!isBarDragging()) {
         return false;
      }

      onBarRelease();
      return true;
   }

   // ===== 1.0.11b：Forge 事件入口 =====

   /**
    * 1.0.11b：{@code ScreenEvent.MouseButtonPressed.Pre}。
    *
    * <p>在控制条标题上按下 → 接管这次按下（本体就<b>不会</b>去处理这次点击，
    * 不会出现"点一下控制条，结果棋盘上的要素被拖走了"）。</p>
    */
   public static void onMouseButtonPressed(ScreenEvent.MouseButtonPressed.Pre event) {
      if (onMousePress(event.getScreen(), event.getMouseX(), event.getMouseY())) {
         event.setCanceled(true);
      }
   }

   /**
    * 1.0.11b：{@code ScreenEvent.MouseDragged.Pre}。
    */
   public static void onMouseDragged(ScreenEvent.MouseDragged.Pre event) {
      if (onMouseDrag(event.getScreen(), event.getMouseX(), event.getMouseY())) {
         event.setCanceled(true);
      }
   }

   /**
    * 1.0.11b：{@code ScreenEvent.MouseButtonReleased.Pre}。
    */
   public static void onMouseButtonReleased(ScreenEvent.MouseButtonReleased.Pre event) {
      if (onMouseRelease(event.getScreen())) {
         event.setCanceled(true);
      }
   }

   /**
    * 在棋盘上画轨迹。
    *
    * <p>1.0.11b：<b>这不是"只有文字"——是真的在棋盘上画图</b>。
    * 每一���画一个<b>填充的六边形</b>（要素本体色）+ 描边 + 步骤序号，
    * 当前步额外加高亮描边和光晕；相邻步之间用<b>连线</b>串起来，
    * 一眼能看出「解是从这儿开始的、往这边走的」。</p>
    *
    * <p><b>坐标</b>：复用本体的 {@link BoardGeometry} ——
    * 格子中心 {@code (leftPos + 169 + pt.x(), topPos + 83 + pt.y())}，
    * 六边形轮廓绕中心旋转 -90°。</p>
    */
   private static void renderTraceOnBoard(GuiGraphics g, Screen screen, SolveTracePacket t) {
      int leftPos = originXOf(screen);
      int topPos = originYOf(screen);

      // 1.0.11b：<b>不再因为读不到原点就整个放弃</b>。
      //
      // 之前这里是 {@code if (leftPos < 0 || topPos < 0) return;}
      // —— 玩家报告「一点显示都没有」，而这条 early-return
      // 正是唯一能让整个棋盘渲染凭空消失的地方。
      // 现在 originXOf/originYOf 自带兜底（反射 → 标准容器算法 → 屏幕中心），
      // 拿到的值<b>永远可用</b>，所以这里不再拦。
      float scale = layoutScaleOf(screen);
      AspectCatalog catalog = catalogOrNull();
      List<SolveTracePacket.Step> steps = t.steps();

      if (steps.isEmpty()) {
         return;
      }

      // 1.0.11b：<b>诊断日志（只打一次）</b> ——
      // 玩家报「棋盘上一点显示都没有」时，日志里能直接看到
      // 原点 / 缩放 / 算出来的屏幕坐标，不用再猜。
      if (!diagLogged) {
         diagLogged = true;
         SolveTracePacket.Step s0 = steps.get(Math.min(cursor, steps.size() - 1));
         double[] c0 = BoardGeometry.centerOf(leftPos, topPos, new ResearchHex(s0.q(), s0.r()), scale);
         com.github.tc4auto.TC4AutoResearch.LOGGER.info(
            "[TC4Auto] 轨迹渲染诊断：原点=({}, {}) 缩放={} 屏幕={}x{} 步数={} 游标={} 首格=({}, {}) → 屏幕坐标={}",
            leftPos, topPos, scale, screen.width, screen.height, steps.size(), cursor, s0.q(), s0.r(),
            c0 == null ? "null" : String.format("%.0f,%.0f", c0[0], c0[1])
         );
         logVanillaAlignment(screen, leftPos, topPos, steps);
      }

      // 1.0.11b：<b>显式提到最前 + 关掉深度测试</b> ——
      //
      // 这是"一点显示都没有"最可能的第二个原因：
      // GUI 的深度测试在某些渲染状态下是开着的，
      // 我们画的图形（Z=0）会被本体已经画好的图层<b>整个盖住</b>。
      // 提 Z + disableDepthTest 双保险，确保一定能看到。
      com.mojang.blaze3d.systems.RenderSystem.enableBlend();
      com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
      com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();

      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 200.0F);

      try {
         // 1.0.11b：<b>先画「网格参照层」</b> ——
         //
         // 把本体笔记网格里所有格子画成极淡的轮廓，
         // 这样玩家一眼就能看出我们的轨迹图有没有落在格子上，
         // 不需要再靠"和旁边的要素比"来猜（那会误判，
         // 因为解算出的要素本来就不在原要素的位置上）。
         this_renderGridOverlay(g, screen, leftPos, topPos, scale);

         // 1.0.11b：先画「连线」—— 压在六边形下面，看起来是"路径"。
         this_renderPathLines(g, leftPos, topPos, scale, steps, cursor);

         // 再画「已走过」的淡色轨迹。
         //
         // 1.0.11b：<b>改用本体的像素贴图</b>（gui/hex1）——
         // 我们之前用矢量多边形画，玩家反馈「格子的像素点太低，
         // 完全看不出是像素的感觉」。本体自己画格子用的就是 16×16 贴图，
         // 直接借用它的贴图和原点，才有 100% 原版观感，也不会有几像素偏移。
         for (int i = 0; i < cursor && i < steps.size(); i++) {
            SolveTracePacket.Step s = steps.get(i);
            ResearchHex hex = new ResearchHex(s.q(), s.r());
            double[] o = BoardGeometry.outlineOriginOf(leftPos, topPos, hex, scale);
            double[] c = BoardGeometry.centerOf(leftPos, topPos, hex, scale);

            if (o == null || c == null) {
               continue;
            }

            // 已走过的步：淡青框（和当前步区分开）
            this_drawCell(g, o, c, scale, withAlpha(PAST_COLOR, 150), false);
            this_drawStepNumber(g, c[0], c[1], scale, s.index() + 1, withAlpha(PAST_COLOR, 220));
         }

         // 最后画「当前步」的高亮 —— 压在最上层。
         if (cursor >= 0 && cursor < steps.size()) {
            SolveTracePacket.Step s = steps.get(cursor);
            ResearchHex hex = new ResearchHex(s.q(), s.r());
            double[] o = BoardGeometry.outlineOriginOf(leftPos, topPos, hex, scale);
            double[] c = BoardGeometry.centerOf(leftPos, topPos, hex, scale);

            if (o != null && c != null) {
               // 当前步：<b>纯白高亮框</b>（本体 hex2 贴图，不透明）
               this_drawCell(g, o, c, scale, 0xFFFFFFFF, true);

               ModernShapes.glowBorder(
                  g, (int) Math.round(c[0]) - 1, (int) Math.round(c[1]) - 1, 2, 2, CURRENT_COLOR, 140
               );

               // 1.0.11b：<b>当前步画一个醒目的十字标记</b> ——
               //
               // 玩家报过「一点显示都没有」。六边形如果因为任何原因画不出来，
               // 这个十字至少能证明"我们确实画到了这个坐标"，
               // 玩家一眼就能看出问题出在形状还是位置。
               int mx = (int) Math.round(c[0]);
               int my = (int) Math.round(c[1]);
               int arm = Math.max(4, (int) Math.round(6 * scale));

               drawLine(g, mx - arm, my, mx + arm, my, CURRENT_COLOR);
               drawLine(g, mx, my - arm, mx, my + arm, CURRENT_COLOR);
               this_drawStepNumber(g, c[0], c[1], scale, s.index() + 1, CURRENT_COLOR);

               // 1.0.11b：<b>当前步标出 hex 坐标</b>（按 G 开关）——
               // 玩家判断"偏没偏"最直接的依据。
               if (TraceVisualToggle.hexLabelsVisible()) {
                  this_drawHexLabel(g, c[0], c[1], scale, s.q(), s.r());
               }
            }
         }
      } finally {
         g.pose().popPose();
         com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
      }
   }

   /**
    * 1.0.11b：画一个格子。
    *
    * <p><b>优先用本体的像素贴图</b>（{@code gui/hex1} / {@code gui/hex2}）——
    * 本体自己画研究台格子用的就是这�� 16×16 贴图，
    * 直接借用它的贴图 + 轮廓原点，才有 100% 原版观感，
    * 也彻底解决「格子的像素点太低」和「偏几个像素」两个问题。</p>
    *
    * <p><b>降级</b>：本体改方法名或贴图缺失时，
    * 退回矢量多边形（现在的老画法）—— 至少还能看见，不至于白屏。</p>
    *
    * @param g        图形上下文
    * @param origin   格子轮廓原点（贴图左上角）
    * @param center   格子中心
    * @param scale    缩放系数
    * @param color    颜色（ARGB）
    * @param highlight 是否用 {@code hex2}（不透明高亮）而不是 {@code hex1}（淡框）
    */
   private static void this_drawCell(
      GuiGraphics g, double[] origin, double[] center, float scale, int color, boolean highlight
   ) {
      // 1.0.11b：<b>统一走 {@link HexCellRenderer}</b>。
      //
      // 之前 H 和 G 各画各的 —— 玩家反馈「你改了 H 之后呢，G 的没有改」。
      // 现在两边共用同一段代码，<b>不可能再分叉</b>。
      HexCellRenderer.drawCell(g, origin, center, scale, color, highlight);
   }
   /**
    * 1.0.11b：<b>极简控制条</b> —— 棋盘视觉关闭时用。
    *
    * <p>玩家反馈「按 H 之后它的框应该也跟着消失掉的，不然的话会很大」。
    * 完整控制条有标题、步数、进度条、提示行、诊断行 —— 四五行文字，
    * 在不需要看图时纯属碍眼。</p>
    *
    * <p>这里只画<b>一行</b>：当前步号 + 三个步进按钮。
    * 保留按钮是为了让玩家不用键盘也能继续步进。</p>
    *

   /**
    * 1.0.11b：紧凑控制条的<b>布局</b>。
    *

   /**
    * 1.0.11b：算紧凑控制条的布局。
    *
      if (barOffX == Integer.MIN_VALUE) {
         barOffX = (screen.width - w) / 2;
      }

      int x = clamp(barOffX, 0, Math.max(0, screen.width - w));
    *
    * <p><b>为什么需要这个</b>：玩家报告「轨迹图往右下角偏」，
    * 但实测坐标和本体逐项一致（中心 = {@code leftPos+169+pt.x()}、
    * 形状 = 本体 {@code cellOutline()} 原始顶点）。
    * 之所以看起来"偏"，是因为玩家拿<b>本体原有的要素图标</b>当参照物 ——
    * 而解算出的要素本来就<b>不在</b>原有要素的格子上，
    * 自然就对不上。</p>
    *
    * <p>画上网格参照后，玩家能直接看到「轨迹图落在格子里」，
    * 不用再靠猜测判断。</p>
    */
   private static void this_renderGridOverlay(
      GuiGraphics g, Screen screen, int leftPos, int topPos, float scale
   ) {
      java.util.Map<?, ?> grid = vanillaNoteGrid(screen);

      if (grid == null || grid.isEmpty()) {
         return;
      }

      // 1.0.11b：<b>参照线改成淡青色</b> ——
      //
      // 之前用半透明黑 (0x60000000)，玩家反馈「不建议用黑色的框」——
      // 黑框在米色羊皮纸上很脏，像"脏东西"，而且和轨迹的高亮框区分度差。
      // 现在改成<b>淡青</b>：和当前步的纯白框、已走过的淡青框都能区分开，
      // 又不会和要素图标混淆。
      int color = 0x50FFFFFF;

      for (Object key : grid.keySet()) {
         if (!(key instanceof ResearchHex h)) {
            continue;
         }

         double[] o = BoardGeometry.outlineOriginOf(leftPos, topPos, h, scale);
         double[] c = BoardGeometry.centerOf(leftPos, topPos, h, scale);

         if (o == null || c == null) {
            continue;
         }

         // 参照层用本体的 hex1 贴图（淡框）—— 和原版格子完全同源
         HexCellRenderer.drawReferenceCell(g, o, c, scale, color);
      }
   }

   /**
    * 1.0.11b：读取本体笔记网格（失败返回 null）。
    */
   private static java.util.Map<?, ?> vanillaNoteGrid(Screen screen) {
      try {
         java.lang.reflect.Field nf = ResearchTableScreen.class.getDeclaredField("note");
         nf.setAccessible(true);
         Object note = nf.get(screen);

         if (note == null) {
            return null;
         }

         Object gridObj = note.getClass().getMethod("grid").invoke(note);

         return gridObj instanceof java.util.Map<?, ?> map ? map : null;
      } catch (Throwable t) {
         return null;
      }
   }

   /**
    * 1.0.11b：在格子中心画<b>步序号</b>。
    *
    * <p>序号让玩家能一眼对上「控制条上的第 N 步」和「棋盘上的第 N 个格子」。</p>
    */
   private static void this_drawStepNumber(
      GuiGraphics g, double cx, double cy, float scale, int number, int color
   ) {
      var mc = Minecraft.getInstance();

      if (mc.font == null) {
         return;
      }

      String s = String.valueOf(number);
      int w = mc.font.width(s);

      // 序号画在格子右下角一点，避免盖住中心十字。
      int x = (int) Math.round(cx + 6 * scale - w);
      int y = (int) Math.round(cy + 8 * scale);

      // 先描个深色底，保证在浅色羊皮纸上也能看清。
      g.drawString(mc.font, s, x + 1, y + 1, 0xB0000000, false);
      g.drawString(mc.font, s, x, y, color, false);
   }

   /**
    * 1.0.11b：<b>画 hex 坐标标注</b>（可选，靠开关）。
    *
    * <p>玩家报告「轨迹图往右下角偏」时，最难判断的就是
    * 「我现在鼠标指着的那个格子，hex 到底是多少」。
    * 标出来后一眼就能和诊断行对照，不用再靠肉眼量像素。</p>
    */
   private static void this_drawHexLabel(
      GuiGraphics g, double cx, double cy, float scale, int q, int r
   ) {
      var mc = Minecraft.getInstance();

      if (mc.font == null) {
         return;
      }

      String s = "(" + q + "," + r + ")";
      int w = mc.font.width(s);

      // 画在格子左上角。
      int x = (int) Math.round(cx - 7 * scale - w);
      int y = (int) Math.round(cy - 12 * scale);

      g.drawString(mc.font, s, x + 1, y + 1, 0xB0000000, false);
      g.drawString(mc.font, s, x, y, 0xFFFFD700, false);
   }

   /**
    * 1.0.11b：画路径连线 —— 把相邻两步连起来。
    *
    * <p>这是"图"和"一堆孤立图标"的关键区别。</p>
    */
   private static void this_renderPathLines(
      GuiGraphics g, int leftPos, int topPos, float scale, List<SolveTracePacket.Step> steps, int cursor
   ) {
      int limit = Math.min(cursor, steps.size());

      for (int i = 1; i < limit; i++) {
         SolveTracePacket.Step a = steps.get(i - 1);
         SolveTracePacket.Step b = steps.get(i);
         double[] ca = BoardGeometry.centerOf(leftPos, topPos, new ResearchHex(a.q(), a.r()), scale);
         double[] cb = BoardGeometry.centerOf(leftPos, topPos, new ResearchHex(b.q(), b.r()), scale);

         if (ca == null || cb == null) {
            continue;
         }

         // 1.0.11c：<b>连线改成羊皮纸反色调</b> ——
         //
         // 玩家反馈：「箭头的颜色偏浅，有点看不清楚」。
         // 根因：箭头 / 连线用的是**要素本体色**（金 / 蓝 / 绿 / 橙 —— 全是浅色系），
         // 叠在棋盘背景上亮度接近，所以糊在一起。
         //
         // ★ 实测本体的棋盘背景贴图（gui/guiresearchtable2.png）后发现
         //   **它是深褐色的** RGB(34,26,21)，不是米色！
         //   所以「反色调」= **亮色**，不是深色。
         //
         // 现在走 {@link HexCellRenderer#drawInkLine} ——
         // **深色描边 + 亮色主体**，在暗纸面 / 黑格框 / 金色边框上都清晰。
         HexCellRenderer.drawInkLine(g,
            (int) Math.round(ca[0]), (int) Math.round(ca[1]),
            (int) Math.round(cb[0]), (int) Math.round(cb[1]), 1);

         // 1.0.11b：<b>箭头</b> —— 指明"往哪走"。
         //
         // 只有连线的话，玩家看得出"连起来了"但看不出方向；
         // 加上箭头后，「解是从这儿开始往那边走」一眼就清楚。
         //
         // 1.0.11c：箭头同样改成<b>羊皮纸反色调</b>。
         HexCellRenderer.drawInkArrow(g, ca[0], ca[1], cb[0], cb[1], scale);
      }
   }

   /**
    * 1.0.11c：粗线（连线用）。
    *
    * <p>实现已搬到 {@link HexCellRenderer} —— H 和 G 共用一份，
    * <b>不可能再分叉</b>。</p>
    */
   private static void drawThickLine(GuiGraphics g, int x0, int y0, int x1, int y1, int color, int thickness) {
      HexCellRenderer.drawLine(g, x0, y0, x1, y1, color, thickness);
   }

   /** 底部控制条：进度 + 当前步信息 + 操作提示。 */
   private static void renderControlBar(GuiGraphics g, Screen screen, SolveTracePacket t) {
      Minecraft mc = Minecraft.getInstance();

      if (mc.font == null) {
         return;
      }

      List<SolveTracePacket.Step> steps = t.steps();

      if (steps.isEmpty()) {
         return;
      }

      SolveTracePacket.Step cur = steps.get(Math.min(cursor, steps.size() - 1));
      String title = Msg.translatable("tc4auto.trace.title").getString();
      String stepLine = Msg.translatable(
         "tc4auto.trace.step", cur.index() + 1, t.summary().totalSteps(), cur.tag()
      ).getString();
      String hint = hintLine();

      // 1.0.11b：<b>诊断行</b> —— 玩家报告「一点显示都没有」，
      // 但光看控制条根本不知道卡在哪一步。
      // 把关键状态（原点 / 缩放 / 当前步的坐标）<b>直接显示出来</b>，
      // 玩家一眼就能看出是坐标读不到，还是坐标算错了。
      String diag = diagnosticLine(screen, cur, steps);

      int pad = 6;
      int lineH = 11;
      int w = Math.max(
         Math.max(mc.font.width(title), mc.font.width(stepLine)),
         Math.max(mc.font.width(hint), mc.font.width(diag))
      ) + pad * 2;
      int h = lineH * 4 + pad * 2 + 4;

      // 1.0.11b：<b>可拖动的位置</b>。
      //
      // 之前是硬编码「屏幕底部居中」，玩家没法挪开 ——
      // 挡着棋盘下沿的时候很碍事。
      // 现在第一次打开时默认底部居中，之后记住玩家拖到哪儿。
      if (barOffX == Integer.MIN_VALUE) {
         barOffX = (screen.width - w) / 2;
      }

      int x = clamp(barOffX, 0, Math.max(0, screen.width - w));
      int y = clamp(screen.height - h - barOffY, 0, Math.max(0, screen.height - h));

      ModernShapes.roundedRect(g, x, y, w, h, PANEL_BG);
      ModernShapes.roundedBorder(g, x, y, w, h, PANEL_EDGE);

      // 1.0.11b：<b>标题栏做成「可拖动的把手」</b>——
      // 提示文字改成「拖动可移动位置」。
      g.drawString(mc.font, title, x + pad, y + pad, TITLE_COLOR, false);

      // 1.0.11b：<b>◀ ▶ 按钮</b> —— 不依赖键盘的可靠操作方式。
      //
      // 玩家报告「按 T 和 Shift+T 一点作用都没有」——
      // 键盘可能被本体的搜索框抢走焦点（本体有 EditBox），
      // 所以必须给一个<b>纯鼠标</b>的入口。
      int btnSize = 11;
      int btnY = y + pad - 2;
      int btnX = x + w - pad - btnSize * 2 - 3;
      drawStepButton(g, btnX, btnY, btnSize, false);
      drawStepButton(g, btnX + btnSize + 3, btnY, btnSize, true);

      // 1.0.11b：<b>「跳到结尾」按钮</b>（▤）—— 一键看最终摆法。
      int endX = btnX - btnSize - 3;
      drawEndButton(g, endX, btnY, btnSize);

      g.drawString(mc.font, stepLine, x + pad, y + pad + lineH, BODY_COLOR, false);

      // 进度条
      int barW = w - pad * 2 - 8;
      int barY = y + pad + lineH * 2;
      float pct = steps.size() <= 1 ? 1.0F : (float) cursor / (float) (steps.size() - 1);
      ModernShapes.progressBar(g, x + pad, barY, barW, 3, pct, BAR_BG, BAR_FG);

      g.drawString(mc.font, hint, x + pad, barY + 6, SUBTLE_COLOR, false);

      // 1.0.11b：诊断行（最下面一行）。
      g.drawString(mc.font, diag, x + pad, barY + 6 + lineH, DIAG_COLOR, false);
   }

   /**
    * 1.0.11b：<b>轨迹状态诊断报告</b>（给 {@code /tc4auto traceinfo} 用）。
    *
    * <p>把运行时状态一次性摊开：轨迹包到没到、原点读到了没、
    * 当前步算出来的屏幕坐标在哪。这样玩家（或我们）不用再猜。</p>
    */
   public static String diagnosticReport() {
      SolveTracePacket t = trace;

      if (t == null) {
         return "[TC4Auto] 轨迹诊断：客户端没有收到任何轨迹包（trace = null）";
      }

      if (t.steps().isEmpty()) {
         return "[TC4Auto] 轨迹诊断：收到的包是空的（0 步）";
      }

      int steps = t.steps().size();
      int cur = Math.min(cursor, steps - 1);
      SolveTracePacket.Step s = t.steps().get(cur);

      StringBuilder sb = new StringBuilder();
      sb.append("[TC4Auto] 轨迹诊断：已收到 ").append(steps).append(" 步（总计 ")
        .append(t.summary().totalSteps()).append(" 步），游标 ").append(cur + 1);

      Screen screen = Minecraft.getInstance().screen;

      if (screen instanceof ResearchTableScreen) {
         int leftPos = originXOf(screen);
         int topPos = originYOf(screen);
         float scale = layoutScaleOf(screen);
         double[] c = BoardGeometry.centerOf(leftPos, topPos, new ResearchHex(s.q(), s.r()), scale);
         sb.append(" | 原点=").append(leftPos).append(',').append(topPos)
           .append(" 缩放=").append(String.format("%.2f", scale))
           .append(" 当前格=(").append(s.q()).append(',').append(s.r()).append(')');
         sb.append(" → 屏幕坐标=");
         sb.append(c == null ? "null" : String.format("%.0f,%.0f", c[0], c[1]));
         sb.append("（屏幕 ").append(screen.width).append('x').append(screen.height).append('）');
      } else {
         sb.append(" | 当前界面不是研究台（").append(screen == null ? "null" : screen.getClass().getSimpleName())
           .append("），轨迹只在研究台界面显示");
      }

      return sb.toString();
   }

   /**
    * 1.0.11b：<b>本体实测对齐诊断</b>。
    *
    * <p>直接读本体 {@code ResearchTableScreen.note} 的网格，
    * 用<b>本体自己的规则</b>（{@code leftPos + 161 + pt.x()} 轮廓原点 +
    * {@code cellOutline()} 中心）算出某个真实格子的屏幕位置，
    * 再和我们的 {@link BoardGeometry#centerOf} 算同一格子的位置对比。</p>
    *
    * <p>如果两者一致 → 公式没问题，偏移另有原因；
    * 如果不一致 → 日志里直接给出差值，不用再猜。</p>
    */
   private static void logVanillaAlignment(Screen screen, int leftPos, int topPos, List<SolveTracePacket.Step> steps) {
      try {
         java.lang.reflect.Field nf = ResearchTableScreen.class.getDeclaredField("note");
         nf.setAccessible(true);
         Object note = nf.get(screen);

         if (note == null) {
            com.github.tc4auto.TC4AutoResearch.LOGGER.info("[TC4Auto] 对齐诊断：本体笔记为 null");
            return;
         }

         java.lang.reflect.Method gm = note.getClass().getMethod("grid");
         Object gridObj = gm.invoke(note);

         if (!(gridObj instanceof java.util.Map<?, ?> grid) || grid.isEmpty()) {
            com.github.tc4auto.TC4AutoResearch.LOGGER.info("[TC4Auto] 对齐诊断：本体网格为空 / 不可读");
            return;
         }

         // 本体网格的 q/r 范围
         int qMin = Integer.MAX_VALUE;
         int qMax = Integer.MIN_VALUE;
         int rMin = Integer.MAX_VALUE;
         int rMax = Integer.MIN_VALUE;

         for (Object key : grid.keySet()) {
            if (key instanceof ResearchHex h) {
               qMin = Math.min(qMin, h.q());
               qMax = Math.max(qMax, h.q());
               rMin = Math.min(rMin, h.r());
               rMax = Math.max(rMax, h.r());
            }
         }

         // 我们的轨迹 q/r 范围
         int tqMin = Integer.MAX_VALUE;
         int tqMax = Integer.MIN_VALUE;
         int trMin = Integer.MAX_VALUE;
         int trMax = Integer.MIN_VALUE;

         for (SolveTracePacket.Step s : steps) {
            tqMin = Math.min(tqMin, s.q());
            tqMax = Math.max(tqMax, s.q());
            trMin = Math.min(trMin, s.r());
            trMax = Math.max(trMax, s.r());
         }

         // 1.0.11b：<b>用 String.format 拼好再打</b> ——
         // SLF4J 的 `{}` 占位符不吃 `{:.1f}` 这种格式，
         // 之前那行日志直接把占位符原样打出来了，等于没信息。
         com.github.tc4auto.TC4AutoResearch.LOGGER.info(String.format(
            "[TC4Auto] 对齐诊断：本体网格 q∈[%d, %d] r∈[%d, %d]（%d 格） | 我们的轨迹 q∈[%d, %d] r∈[%d, %d]（%d 步）",
            qMin, qMax, rMin, rMax, grid.size(),
            tqMin, tqMax, trMin, trMax, steps.size()
         ));

         // 1.0.11b：<b>本体「已占用」格子的真实屏幕位置</b> ——
         //
         // 这是最直接的参照物：本体自己画上去的要素在哪，
         // 我们的轨迹就该画在哪。
         // Cell 有三个方法：occupied() / anchor() / aspect()，
         // 用反射探测，缺哪个就跳过（兼容旧版本本体）。
         StringBuilder occupied = new StringBuilder();

         for (Object entryObj : grid.entrySet()) {
            java.util.Map.Entry<?, ?> entry = (java.util.Map.Entry<?, ?>)entryObj;
            Object key = entry.getKey();
            Object cell = entry.getValue();

            if (!(key instanceof ResearchHex h) || cell == null) {
               continue;
            }

            if (!isOccupied(cell)) {
               continue;
            }

            tc4revival.client.ResearchTableView.Point pt = ResearchTableView.pixel(h);

            if (pt == null) {
               continue;
            }

            // 本体规则：轮廓原点（leftPos+161 / topPos+75）+ cellOutline() 的几何中心 (8, 8)
            double vanillaX = leftPos + 161 + pt.x() + 8.0;
            double vanillaY = topPos + 75 + pt.y() + 8.0;

            occupied.append(String.format("  本体要素 hex=(%d,%d) 屏幕=(%.0f, %.0f)", h.q(), h.r(), vanillaX, vanillaY));

            // 我们的轨迹里有没有同坐标的步？
            for (SolveTracePacket.Step s : steps) {
               if (s.q() == h.q() && s.r() == h.r()) {
                  double[] ours = BoardGeometry.centerOf(leftPos, topPos, h, layoutScaleOf(screen));
                  occupied.append(String.format(
                     " ← 我们的第 %d 步同 hex，位置=(%.0f, %.0f)，差=(%.0f, %.0f)",
                     s.index() + 1, ours[0], ours[1], ours[0] - vanillaX, ours[1] - vanillaY
                  ));
               }
            }

            occupied.append('\n');
         }

         com.github.tc4auto.TC4AutoResearch.LOGGER.info("[TC4Auto] 对齐诊断：本体已占用格子\n" + occupied);

         // 我们的每一步的位置（本体公式）
         StringBuilder ours = new StringBuilder();

         for (SolveTracePacket.Step s : steps) {
            double[] c = BoardGeometry.centerOf(leftPos, topPos, new ResearchHex(s.q(), s.r()), layoutScaleOf(screen));
            ours.append(String.format(
               "  轨迹第 %d 步 hex=(%d,%d) tag=%s → 屏幕=(%.0f, %.0f)%n",
               s.index() + 1, s.q(), s.r(), s.tag(), c[0], c[1]
            ));
         }

         com.github.tc4auto.TC4AutoResearch.LOGGER.info("[TC4Auto] 对齐诊断：我们的轨迹步\n" + ours);
      } catch (Throwable t) {
         com.github.tc4auto.TC4AutoResearch.LOGGER.info("[TC4Auto] 对齐诊断失败（不影响功能）：" + t);
      }
   }

   /**
    * 1.0.11b：本体格子是否「已经有东西」（已摆好的要素 / 锚点）。
    *
    * <p>用反射探测 {@code occupied()} / {@code anchor()}，
    * 方法不存在（老版本本体）就当 false。</p>
    */
   private static boolean isOccupied(Object cell) {
      for (String name : new String[]{"occupied", "anchor"}) {
         try {
            java.lang.reflect.Method m = cell.getClass().getMethod(name);
            Object v = m.invoke(cell);

            if (v instanceof Boolean b && b) {
               return true;
            }
         } catch (ReflectiveOperationException | RuntimeException ignored) {
         }
      }

      return false;
   }

   /**
    * 1.0.11b：<b>诊断行</b> —— 把关键状态直接显示给玩家。
    *
    * <p>玩家报告「一点显示都没有」，但光看控制条根本判断不出卡在哪一步。
    * 这里把<b>原点、缩放、当前步坐标、算出来的屏幕坐标</b>都列出来 ——
    * 坐标算错了、或者算出屏幕外了，一眼就能看出来。</p>
    */
   private static String diagnosticLine(Screen screen, SolveTracePacket.Step cur, List<SolveTracePacket.Step> steps) {
      int leftPos = originXOf(screen);
      int topPos = originYOf(screen);
      float scale = layoutScaleOf(screen);
      double[] c = BoardGeometry.centerOf(leftPos, topPos, new ResearchHex(cur.q(), cur.r()), scale);
      String pos = c == null ? "坐标=??" : String.format("pos=%.0f,%.0f", c[0], c[1]);

      // 1.0.11b：<b>把本体自己的布局参数全打出来</b> ——
      //
      // 「轨迹图偏右下」的根因是<b>坐标换算和本体对不上</b>。
      // 现在把本体自己的 leftPos/topPos/imageWidth/imageHeight/layoutScale
      // 全都列出来，一眼就能看出是哪个值没对上。
      int rawLeft = VanillaLayout.reflectInt(screen, VanillaLayout.LEFT_POS_NAMES, Integer.MIN_VALUE);
      int rawTop = VanillaLayout.reflectInt(screen, VanillaLayout.TOP_POS_NAMES, Integer.MIN_VALUE);
      int rawW = VanillaLayout.reflectInt(screen, VanillaLayout.IMAGE_W_NAMES, Integer.MIN_VALUE);
      int rawH = VanillaLayout.reflectInt(screen, VanillaLayout.IMAGE_H_NAMES, Integer.MIN_VALUE);
      float rawScale = VanillaLayout.rawScale(screen);

      String raw = String.format(
         "本体[原点=%s,%s 尺寸=%s,%s 缩放=%.4f]",
         rawLeft == Integer.MIN_VALUE ? "?" : String.valueOf(rawLeft),
         rawTop == Integer.MIN_VALUE ? "?" : String.valueOf(rawTop),
         rawW == Integer.MIN_VALUE ? "?" : String.valueOf(rawW),
         rawH == Integer.MIN_VALUE ? "?" : String.valueOf(rawH),
         rawScale
      );

      return String.format(
         "[诊断] 原点=%d,%d 缩放=%.2f 步=%d/%d 格子=%d,%d %s %s",
         leftPos, topPos, scale, cursor + 1, steps.size(), cur.q(), cur.r(), pos, raw
      );
   }

   // ===== 1.0.11b：控制条按钮 =====

   /** 按钮尺寸（像素）。 */
   private static final int STEP_BTN_SIZE = 11;

   /**
    * 1.0.11b：画一个「上一步 / 下一步」按钮。
    *
    * @param forward {@code true} = 下一步（▶），{@code false} = 上一步（◀）
    */
   private static void drawStepButton(GuiGraphics g, int x, int y, int size, boolean forward) {
      ModernShapes.roundedRect(g, x, y, size, size, 0x30FFFFFF);
      ModernShapes.roundedBorder(g, x, y, size, size, 0x60FFFFFF);

      int cx = x + size / 2;
      int cy = y + size / 2;
      int r = 3;

      // 画一个小三角（用 fill 拼）
      for (int i = 0; i < r; i++) {
         if (forward) {
            g.fill(cx - 1 + i, cy - r + i, cx + 1 + i, cy + r - i, TITLE_COLOR);
         } else {
            g.fill(cx + 1 - i, cy - r + i, cx - 1 - i, cy + r - i, TITLE_COLOR);
         }
      }
   }

   /**
    * 1.0.11b：画一个「跳到结尾」按钮（▤）。
    */
   private static void drawEndButton(GuiGraphics g, int x, int y, int size) {
      ModernShapes.roundedRect(g, x, y, size, size, 0x30FFFFFF);
      ModernShapes.roundedBorder(g, x, y, size, size, 0x60FFFFFF);

      int cx = x + size / 2;
      int cy = y + size / 2;

      for (int i = 0; i < 3; i++) {
         g.fill(cx - 3 + i, cy - 3, cx - 2 + i, cy + 4, TITLE_COLOR);
      }

      g.fill(cx + 1, cy - 3, cx + 3, cy + 4, TITLE_COLOR);
   }

   /**
    * 1.0.11b：控制条上三个按钮的屏幕矩形。
    *
    * @return {@code {backX, backY, fwdX, fwdY, endX, endY, size}}
    */
   private static int[] stepButtonBounds(Screen screen) {
      // 1.0.11b：<b>面板不可见时没有按钮</b> ——
      // 玩家按 H 之后画面上什么都不剩，鼠标自然也点不到任何东西。
      if (!TraceVisualToggle.panelVisible()) {
         return null;
      }

      int[] b = barBounds(screen);

      if (b == null) {
         return null;
      }

      int pad = 6;
      int size = STEP_BTN_SIZE;
      int btnY = b[1] + pad - 2;
      int btnX = b[0] + b[2] - pad - size * 2 - 3;
      int endX = btnX - size - 3;
      return new int[]{btnX, btnY, btnX + size + 3, btnY, endX, btnY, size};
   }

   /**
    * 1.0.11b：点按钮 → 前进 / 后退 / 跳到结尾。
    *
    * @return 是否处理了这次点击
    */
   private static boolean clickStepButton(Screen screen, double mouseX, double mouseY) {
      int[] b = stepButtonBounds(screen);

      if (b == null) {
         return false;
      }

      int size = b[6];

      // ▶ 下一步
      if (inBox(mouseX, mouseY, b[2], b[3], size, size)) {
         stepForward();
         return true;
      }

      // ◀ 上一步
      if (inBox(mouseX, mouseY, b[0], b[1], size, size)) {
         stepBack();
         return true;
      }

      // ▤ 跳到结尾
      if (inBox(mouseX, mouseY, b[4], b[5], size, size)) {
         jumpToEnd();
         return true;
      }

      return false;
   }

   private static boolean inBox(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   /**
    * 1.0.11b：控制条的屏幕矩形（供拖动命中判定用）。
    *
    * @return {@code {x, y, w, h}}，没有轨迹时返回 {@code null}
    */
   public static int[] barBounds(Screen screen) {
      if (!isActive()) {
         return null;
      }

      Minecraft mc = Minecraft.getInstance();

      if (mc.font == null) {
         return null;
      }

      SolveTracePacket t = trace;

      if (t == null || t.steps().isEmpty()) {
         return null;
      }

      SolveTracePacket.Step cur = t.steps().get(Math.min(cursor, t.steps().size() - 1));
      String title = Msg.translatable("tc4auto.trace.title").getString();
      String stepLine = Msg.translatable(
         "tc4auto.trace.step", cur.index() + 1, t.summary().totalSteps(), cur.tag()
      ).getString();
      String hint = hintLine();
      String diag = diagnosticLine(screen, cur, t.steps());

      int pad = 6;
      int lineH = 11;
      int w = Math.max(
         Math.max(mc.font.width(title), mc.font.width(stepLine)),
         Math.max(mc.font.width(hint), mc.font.width(diag))
      ) + pad * 2;
      int h = lineH * 4 + pad * 2 + 4;

      if (barOffX == Integer.MIN_VALUE) {
         barOffX = (screen.width - w) / 2;
      }

      int x = clamp(barOffX, 0, Math.max(0, screen.width - w));
      int y = clamp(screen.height - h - barOffY, 0, Math.max(0, screen.height - h));
      return new int[]{x, y, w, h};
   }

   private static int clamp(int v, int min, int max) {
      return Math.max(min, Math.min(max, v));
   }

   /**
    * 1.0.11b：控制条的<b>提示行</b> —— 反映当前的视觉开关状态。
    *
    * <p>视觉关闭时，玩家在棋盘上什么都看不到，
    * 提示行必须明确告诉他「按 H 能打开」，否则会以为功能坏了。</p>
    *
    * @return 提示文本
    */
   private static String hintLine() {
      if (!TraceVisualToggle.boardVisualsEnabled()) {
         return Msg.translatable("tc4auto.trace.hint_visual_off").getString();
      }

      return Msg.translatable("tc4auto.trace.hint").getString();
   }

   /**
    * 1.0.11b：控制条被<b>按下</b>（开始拖动）。
    *
    * @return 是否接管了这次按下
    */
   public static boolean onBarPress(Screen screen, double mouseX, double mouseY) {
      if (!isActive()) {
         return false;
      }

      int[] b;

      // 1.0.11b：<b>面板不可见时完全不接管鼠标</b> ——
      // 面板都没了，「拖动面板」这种操作自然也不该存在。
      if (!TraceVisualToggle.panelVisible()) {
         return false;
      }

      b = barBounds(screen);

      if (b == null) {
         return false;
      }

      // 只在<b>标题行</b>上按下才开始拖动 ——
      // 否则点进度条 / 点正文时也会触发拖动，很烦。
      int titleH = 11 + 6;

      if (mouseX < b[0] || mouseX > b[0] + b[2] || mouseY < b[1] || mouseY > b[1] + titleH) {
         return false;
      }

      // 1.0.11b：<b>按钮区域不触发拖动</b> ——
      // 点在 ◀ ▶ ▤ 上是"点按钮"，不是"拖面板"。
      int[] btn = stepButtonBounds(screen);

      if (btn != null) {
         int size = btn[6];

         if (inBox(mouseX, mouseY, btn[0], btn[1], size, size)
            || inBox(mouseX, mouseY, btn[2], btn[3], size, size)
            || inBox(mouseX, mouseY, btn[4], btn[5], size, size)) {
            return false;
         }
      }

      barDragging = true;
      dragStartX = mouseX;
      dragStartY = mouseY;
      dragStartOffX = barOffX;
      dragStartOffY = barOffY;
      return true;
   }

   /**
    * 1.0.11b：控制条拖动中。
    */
   public static void onBarDrag(Screen screen, double mouseX, double mouseY) {
      if (!barDragging) {
         return;
      }

      barOffX = dragStartOffX + (int) Math.round(mouseX - dragStartX);
      // barOffY 是「距屏幕底边」的距离，向上拖 → 数值变小
      barOffY = dragStartOffY - (int) Math.round(mouseY - dragStartY);
      barOffY = Math.max(0, barOffY);
   }

   /**
    * 1.0.11b：控制条拖动结束。
    */
   public static void onBarRelease() {
      barDragging = false;
   }

   /**
    * 1.0.11b：当前是否正在拖动控制条。
    */
   public static boolean isBarDragging() {
      return barDragging;
   }

   /**
    * 1.0.11b：把控制条位置<b>重置</b>回屏幕底部居中。
    */
   public static void resetBarPosition(Screen screen) {
      int[] b = barBounds(screen);

      if (b != null) {
         barOffX = (screen.width - b[2]) / 2;
      }

      barOffY = 8;
   }

   // ===== 工具 =====

   /**
    * 给颜色加 alpha（保留 RGB）。
    *
    * <p><b>1.0.11c</b>：实现搬到了 {@link HexCellRenderer}。</p>
    */
   private static int withAlpha(int color, int alpha) {
      return HexCellRenderer.withAlpha(color, alpha);
   }

   private static void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
      HexCellRenderer.drawLine(g, x0, y0, x1, y1, color, 1);
   }

   private static AspectCatalog catalogOrNull() {
      try {
         return TCAspects.catalog();
      } catch (RuntimeException e) {
         return null;
      }
   }

   private static float layoutScaleOf(Screen screen) {
      return VanillaLayout.scale(screen);
   }

   /**
    * 1.0.11b：取本体的渲染原点 X。
    *
    * <p><b>1.0.11b 重大修正</b> —— 玩家报「轨迹图偏右下」，根因就在这里。</p>
    *
    * <p>本体 {@code ResearchTableScreen.init()} 的真实逻辑：</p>
    * <pre>
    *   layoutScale = min(1.0f, imageWidth / 263.0f, imageHeight / 263.0f);
    *   imageWidth  = ceil(imageWidth  / layoutScale);
    *   imageHeight = ceil(imageHeight / layoutScale);
    *   super.init();   // ← leftPos/topPos 用的是<b>修正后</b>的尺寸
    * </pre>
    *
    * <p>而且字段在生产 jar 里是<b>混淆名</b>（{@code leftPos}），
    * 按 MCP 名读<b>永远读不到</b> → 掉进兜底用硬编码尺寸算 → 整张图偏。</p>
    *
    * <p>现在统一走 {@link VanillaLayout}。</p>
    */
   private static int originXOf(Screen screen) {
      return VanillaLayout.originX(screen);
   }

   /**
    * 1.0.11b：取本体的渲染原点 Y。
    *
    * @see #originXOf(Screen)
    */
   private static int originYOf(Screen screen) {
      return VanillaLayout.originY(screen);
   }
}
