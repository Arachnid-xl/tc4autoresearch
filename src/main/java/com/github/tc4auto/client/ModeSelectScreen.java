package com.github.tc4auto.client;

import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.network.Msg;
import com.github.tc4auto.solver.ModeRecommender;
import com.github.tc4auto.solver.NoteStats;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 「解算模式」选择屏。
 * <p>1.0.7 视觉重构：卡片式布局，当前模式带高亮边框 + 左侧色条，
 * 描述行分两级着色（首行强调 / 其余次要），底部显示当前模式。</p>
 *
 * <p><b>1.0.11</b>：新增<b>解算目标</b>区（连通优先 / 平衡 / 省料优先）。
 * 目标与档位是<b>正交</b>的两个旋钮，所以分成两段 UI：
 * 上半段选「算多少」（档位），下半段选「怎么算」（目标）。</p>
 *
 * <p><b>1.0.11b（bug 修复）</b>：</p>
 * <ul>
 *   <li><b>描述文字自动换行</b> —— 原来用 {@code drawString} 单行绘制，
 *       长文案直接溢出卡片边界、和下一行文字<b>撞在一起</b>（用户报的 bug 3）。
 *       现在按显示宽度断行，卡片高度随行数自适应；</li>
 *   <li><b>内容区可滚动</b> —— 面板内容装不下时（推荐横幅 + 4 档位 + 3 目标）
 *       用滚轮上下滚动，右侧带滚动条；超出可视区的内容被裁剪（scissor），
 *       不会再糊到面板外面。</li>
 *   <li><b>门禁未解锁时直接关闭</b> —— 玩家在没研究出「自动研究装置」之前
 *       不该看到这个界面（用户报的 bug 2）。</li>
 * </ul>
 */
public final class ModeSelectScreen extends Screen {
   private final Screen parent;
   private ModeSelectScreen.Layout cached;
   private AnimatedButton[] buttons;
   /** 1.0.11：目标选择按钮。 */
   private AnimatedButton[] goalButtons;
   /** 1.0.8：档位推荐（读不到笔记时为 null）。 */
   private ModeRecommender.Recommendation recommendation;
   /** 1.0.11b：内容区滚动偏移（像素）。 */
   private int scrollOffset = 0;
   /** 1.0.11b：内容总高度（> 可视高度时才需要滚动）。 */
   private int contentHeight = 0;
   /** 1.0.11b：内容可视高度。 */
   private int viewportHeight = 0;
   /** 1.0.11b：内容区顶边（屏幕坐标）。 */
   private int viewportTop = 0;

   // ===== 尺寸 =====
   private static final int PANEL_W_MIN = 200;
   private static final int PANEL_W_MAX = 460;
   private static final int CARD_INSET = 8;
   private static final int DESC_PAD_X = 5;
   private static final int BTN_H = 20;
   private static final int DESC_LINE_H = 11;
   private static final int DESC_PAD_TOP = 5;
   private static final int CARD_PAD_BOTTOM = 8;
   private static final int CARD_GAP = 8;
   private static final int TITLE_Y = 13;
   private static final int SUBTITLE_Y = 25;
   private static final int BAR_Y = 37;
   private static final int BAR_H = 2;
   private static final int HEADER_H = 47;
   private static final int FOOTER_H = 30;
   /** 1.0.8：推荐横幅高度（标题行 + 最多 2 条理由行）。 */
   private static final int RECOMMEND_H = 40;
   /** 推荐横幅最多显示几条理由。 */
   private static final int RECOMMEND_MAX_REASONS = 2;
   /** 1.0.11：目标区标题行高度。 */
   private static final int GOAL_TITLE_H = 20;
   /** 1.0.11：每个目标按钮的高度。 */
   private static final int GOAL_BTN_H = 20;
   /** 1.0.11b：目标区与档位区之间的间距。 */
   private static final int GOAL_GAP = 10;
   /**
    * 1.0.11b：目标按钮的<b>左内边距</b>。
    *
    * <p>目标按钮是「名字 + 说明」并排布局：名字靠左（开 {@code withLeftAlign}），
    * 说明紧跟在名字右边。所以<b>渲染说明时必须用同一个内边距</b>，
    * 否则说明的起点和名字对不上 —— 会直接压在一起。</p>
    */
   private static final int GOAL_BTN_PAD_X = 10;
   /** 1.0.11b：名字和说明之间的间距。 */
   private static final int GOAL_NAME_DESC_GAP = 8;
   /** 1.0.11b：目标按钮之间的间距。 */
   private static final int GOAL_BTN_GAP = 4;
   /** 1.0.11b：内容区可视高度上限 —— 超过就滚动。 */
   private static final int VIEWPORT_MAX_H = 190;
   /** 1.0.11b：滚动条宽度。 */
   private static final int SCROLLBAR_W = 4;
   /** 1.0.11b：滚轮每格滚动的像素数。 */
   private static final int SCROLL_STEP = 18;

   public ModeSelectScreen(Screen parent) {
      super(Msg.translatable("tc4auto.gui.screen_title"));
      this.parent = parent;
   }

   /**
    * 1.0.8：读取当前棋盘统计并算出推荐档位。
    *
    * <p>读不到笔记（没开研究台 / 槽位为空 / NBT 异常）时返回 null ——
    * UI 上就不显示推荐横幅，一切照旧。</p>
    */
   private ModeRecommender.Recommendation computeRecommendation() {
      try {
         java.util.Optional<NoteStats.Board> stats = ClientNoteReader.currentStats();
         if (stats.isEmpty()) {
            return null;
         }

         NoteStats.Board board = stats.get();
         if (board.anchors() <= 1) {
            // 没有可解的棋盘 —— 不给推荐，避免误导。
            return null;
         }

         return ModeRecommender.recommend(board, board.components());
      } catch (RuntimeException e) {
         return null;
      }
   }

   /**
    * 1.0.11b：把一段文案按面板可用宽度切成若干行。
    *
    * <p>这是 bug 3 的根因修复：原来 {@code drawString} 单行绘制，
    * 长文案会溢出卡片、和下一张卡片的内容撞在一起。</p>
    */
   private List<String> wrapText(String text, int maxWidth) {
      List<String> lines = TextWrap.wrap(text, maxWidth, s -> this.font.width(s));
      TextWrap.fixLineStarts(lines);
      return lines;
   }

   private int computePanelW() {
      int maxText = 0;

      for (SolveMode mode : SolveMode.values()) {
         maxText = Math.max(maxText, this.font.width(Msg.translatable(mode.shortNameKey())));

         for (String key : mode.descriptionKeys()) {
            maxText = Math.max(maxText, this.font.width(Msg.translatable(key)));
         }
      }

      maxText = Math.max(maxText, this.font.width(Msg.translatable("tc4auto.gui.screen_title")));
      maxText = Math.max(maxText, this.font.width(Msg.translatable("tc4auto.gui.screen_subtitle")));
      maxText = Math.max(maxText, this.font.width(Msg.translatable("tc4auto.gui.footer", this.currentModeShortName())));

      // 1.0.11：目标区的文字也要算进宽度。
      maxText = Math.max(maxText, this.font.width(Msg.translatable("tc4auto.gui.goal_title")));

      for (SolveGoal goal : SolveGoal.values()) {
         maxText = Math.max(maxText, this.font.width(Msg.translatable(goal.shortNameKey())));
         maxText = Math.max(maxText, this.font.width(Msg.translatable(goal.descriptionKey())));
      }

      // 1.0.8：推荐横幅也要算进面板宽度，否则长理由会被裁掉。
      if (this.recommendation != null) {
         maxText = Math.max(maxText, this.font.width(this.recommendTitle()));

         for (String reason : this.recommendation.reasons()) {
            maxText = Math.max(maxText, this.font.width(Msg.translatable(reason)));
         }
      }

      int needed = maxText + 5 + 14 + 16;
      int cap = Math.min(PANEL_W_MAX, Math.max(PANEL_W_MIN, this.width - 16));
      return Math.min(needed, cap);
   }

   private String recommendTitle() {
      SolveMode m = this.recommendation == null ? SolveMode.DEFAULT : this.recommendation.mode();
      return Msg.translatable("tc4auto.recommend.banner", Msg.translatable(m.shortNameKey()).getString()).getString();
   }

   private ModeSelectScreen.Layout layout() {
      if (this.cached != null) {
         return this.cached;
      }

      int panelW = this.computePanelW();
      int cardW = panelW - 16;
      int btnW = cardW - 8;
      SolveMode[] modes = SolveMode.values();
      SolveGoal[] goals = SolveGoal.values();
      ModeSelectScreen.CardLayout[] cards = new ModeSelectScreen.CardLayout[modes.length];
      int y = HEADER_H;

      // 1.0.8：推荐横幅占用一段固定高度（有推荐时才占）。
      int recommendH = this.recommendation == null ? 0 : RECOMMEND_H;
      int recommendY = y;
      y += recommendH;

      // 1.0.11b：卡片高度随<b>换行后</b>的实际行数走 —— 这才是 bug 3 的正解。
      int descMaxWidth = cardW - DESC_PAD_X * 2;

      for (int i = 0; i < modes.length; i++) {
         int descLines = 0;

         for (String key : modes[i].descriptionKeys()) {
            descLines += this.wrapText(Msg.translatable(key).getString(), descMaxWidth).size();
         }

         int descStartY = y + 20 + DESC_PAD_TOP;
         int cardH = 25 + descLines * DESC_LINE_H + CARD_PAD_BOTTOM;
         cards[i] = new ModeSelectScreen.CardLayout(12, y, CARD_INSET, y, cardW, cardH, btnW, descStartY);
         y += cardH + CARD_GAP;
      }

      // 1.0.11：目标区 —— 分隔线 + 标题 + 三个目标按钮。
      y += GOAL_GAP;
      int goalTitleY = y;
      y += GOAL_TITLE_H;
      int goalBtnY = y;

      // 1.0.11b：<b>目标按钮高度按说明的实际行数走</b>。
      //
      // 之前是固定 GOAL_BTN_H(20) —— 只放得下 1 行说明，
      // 遇上长说明换行到第 2 行就会<b>溢出按钮</b>，压到下一个按钮上。
      //
      // 这里先算出每个目标的高度，再累加。
      int[] goalHeights = new int[goals.length];

      for (int i = 0; i < goals.length; i++) {
         goalHeights[i] = this.goalButtonHeight(goals[i], cardW);
      }

      for (int i = 0; i < goals.length; i++) {
         y += goalHeights[i] + GOAL_BTN_GAP;
      }

      // 1.0.11b：<b>内容高度 = 最后一个元素的底边</b>（相对 HEADER_H）。
      //
      // <b>为什么不能靠累加出来的 y 反推</b>：累加时每个元素后面都加了
      // 「间距」（CARD_GAP / GOAL_BTN_GAP），这些间距<b>不属于内容本身</b> ——
      // 它们是元素之间的空隙。用累加值当内容高度，末尾会<b>多算一个间距</b>，
      // 于是滚到底时最后一块内容<b>差几像素显示不全</b>（玩家报告：
      // 「滑动划不到最低」）。
      //
      // 唯一正确的口径：<b>最后一个可见元素的底边</b>。
      int contentBottom = goalBtnY;

      if (goals.length > 0) {
         for (int j = 0; j < goals.length; j++) {
            contentBottom += goalHeights[j] + GOAL_BTN_GAP;
         }

         contentBottom -= GOAL_BTN_GAP;   // 最后一个按钮后面没有间距
      }

      int contentH = contentBottom - HEADER_H;

      // 1.0.11b：内容区可视高度固定（上限 VIEWPORT_MAX_H），
      // 内容超出就滚动 —— 面板尺寸不再被内容顶大。
      int viewportH = Math.min(contentH, Math.min(VIEWPORT_MAX_H, this.height - HEADER_H - FOOTER_H - 20));
      int panelH = HEADER_H + viewportH + FOOTER_H;
      int panelX = (this.width - panelW) / 2;
      int panelY = (this.height - panelH) / 2;
      ModeSelectScreen.CardLayout[] abs = new ModeSelectScreen.CardLayout[cards.length];

      for (int i = 0; i < cards.length; i++) {
         ModeSelectScreen.CardLayout c = cards[i];
         abs[i] = new ModeSelectScreen.CardLayout(
            panelX + c.btnX(), panelY + c.btnY(), panelX + c.cardX(), panelY + c.cardY(),
            c.cardW(), c.cardH(), c.btnW(), panelY + c.descStartY()
         );
      }

      // 目标按钮的绝对坐标。
      ModeSelectScreen.GoalLayout[] goalAbs = new ModeSelectScreen.GoalLayout[goals.length];
      int gy = panelY + goalBtnY;

      for (int i = 0; i < goals.length; i++) {
         goalAbs[i] = new ModeSelectScreen.GoalLayout(panelX + CARD_INSET, gy, cardW, goalHeights[i]);
         gy += goalHeights[i] + GOAL_BTN_GAP;
      }

      this.contentHeight = contentH;
      this.viewportHeight = viewportH;

      this.cached = new ModeSelectScreen.Layout(
         panelX, panelY, panelW, panelH, abs, panelY + recommendY, recommendH,
         panelY + goalTitleY, goalAbs,
         panelY + HEADER_H, viewportH
      );
      return this.cached;
   }

   @Override
   protected void init() {
      super.init();
      // 1.0.11b（bug 2 修复）：<b>门禁未解锁 → 直接退出这个界面</b>。
      //
      // 用户报的 bug：「没有研究出来之前研究台为什么还会有更换等级的按键」。
      // 浮层按钮已经藏起来了，但玩家还可能通过别的途径（比如旧版本的
      // 配置残留 / 别的 mod 触发）打开这个界面 —— 这里再兜一层底：
      // 没解锁就不该让他看到这个界面。
      if (!GateState.canShowModeButton()) {
         Minecraft.getInstance().setScreen(this.parent);
         return;
      }

      // 1.0.8：进界面时读一次棋盘统计，算出推荐档位。
      this.recommendation = this.computeRecommendation();
      this.cached = null;
      ModeSelectScreen.Layout L = this.layout();
      SolveMode[] modes = SolveMode.values();
      this.buttons = new AnimatedButton[modes.length];

      for (int i = 0; i < modes.length; i++) {
         SolveMode mode = modes[i];
         ModeSelectScreen.CardLayout c = L.cards()[i];
         boolean current = mode.id().equals(TC4AutoResearch.getModeId());
         Component msg = Msg.translatable(mode.shortNameKey());
         int accent = ModeColors.of(mode);
         AnimatedButton btn = current
            ? AnimatedButton.ofActive(c.btnX(), c.btnY(), c.btnW(), BTN_H, msg, b -> this.onPick(mode), accent)
            : AnimatedButton.ofAccent(c.btnX(), c.btnY(), c.btnW(), BTN_H, msg, b -> this.onPick(mode), accent);
         // 1.0.11b：滚出可视区的按钮不画（不依赖 GL 裁剪）。
         btn.withVisibilityCheck(this::isVisible);
         this.addRenderableWidget(btn);
         this.buttons[i] = btn;
      }

      // 1.0.11：目标按钮。
      SolveGoal[] goals = SolveGoal.values();
      this.goalButtons = new AnimatedButton[goals.length];

      for (int i = 0; i < goals.length; i++) {
         SolveGoal goal = goals[i];
         ModeSelectScreen.GoalLayout g = L.goals()[i];
         boolean current = goal.id().equals(TC4AutoResearch.getGoalId());
         Component msg = Msg.translatable(goal.shortNameKey());
         int accent = GoalColors.of(goal);
         AnimatedButton btn = current
            ? AnimatedButton.ofActive(g.x(), g.y(), g.w(), g.h(), msg, b -> this.onPickGoal(goal), accent)
            : AnimatedButton.ofAccent(g.x(), g.y(), g.w(), g.h(), msg, b -> this.onPickGoal(goal), accent);
         // 1.0.11b：<b>左对齐</b> —— 目标按钮是「名字 + 说明」并排布局。
         //
         // 名字如果居中画，说明文字的起点就没法确定
         // （居中文字的右边缘随按钮宽度变化，算不准），
         // 硬算出来的起点会直接压在名字上 —— 这就是玩家报的「选择和介绍重叠」。
         btn.withLeftAlign(GOAL_BTN_PAD_X);
         // 1.0.11b：同上。
         btn.withVisibilityCheck(this::isVisible);
         this.addRenderableWidget(btn);
         this.goalButtons[i] = btn;
      }

      // 1.0.11b：滚到顶部 + 按钮位置按滚动偏移修正。
      this.scrollOffset = 0;
      this.applyScroll();
   }

   /**
    * 1.0.11b：把滚动偏移应用到所有按钮。
    *
    * <p>按钮是 {@code Screen} 的 renderable widget，坐标固定；
    * 滚动时必须同步挪位置，否则按钮和卡片会错位。</p>
    */
   private void applyScroll() {
      ModeSelectScreen.Layout L = this.layout();

      if (this.buttons != null) {
         for (int i = 0; i < this.buttons.length; i++) {
            ModeSelectScreen.CardLayout c = L.cards()[i];
            this.buttons[i].setPosition(c.btnX(), c.btnY() - this.scrollOffset);
         }
      }

      if (this.goalButtons != null) {
         for (int i = 0; i < this.goalButtons.length; i++) {
            ModeSelectScreen.GoalLayout gl = L.goals()[i];
            this.goalButtons[i].setPosition(gl.x(), gl.y() - this.scrollOffset);
         }
      }
   }

   /** 1.0.11b：最大滚动量。 */
   private int maxScroll() {
      return Math.max(0, this.contentHeight - this.viewportHeight);
   }

   private void onPick(SolveMode mode) {
      if (!mode.id().equals(TC4AutoResearch.getModeId())) {
         TC4AutoResearch.setModeId(mode.id());
         // 1.0.8：持久化档位 —— UI 上写着「切换模式自动保存」，
         // 1.0.7 实际上只改了内存里的 static 字段，关掉游戏就丢。
         ClientConfig.setMode(mode);
         SoundFx.modeSwitch();
      } else {
         SoundFx.click();
      }

      this.clearWidgets();
      this.init();
   }

   /**
    * 1.0.11：选择解算目标。
    *
    * <p>目标和档位一样<b>持久化到客户端配置</b> ——
    * 玩家多半会长期用同一个目标（比如「省料优先」党），
    * 每次开界面重选很烦。</p>
    *
    * <p>但目标<b>只影响客户端</b>：解算真正跑在服务端，
    * 客户端在发请求包时把 goal id 一起带上（见 {@code RequestAutoSolvePacket}），
    * 服务端按包里的目标决定取舍标准。</p>
    */
   private void onPickGoal(SolveGoal goal) {
      if (!goal.id().equals(TC4AutoResearch.getGoalId())) {
         TC4AutoResearch.setGoalId(goal.id());
         ClientConfig.setGoal(goal);
         SoundFx.modeSwitch();
      } else {
         SoundFx.click();
      }

      this.clearWidgets();
      this.init();
   }

   /**
    * 1.0.11b：<b>某个目标按钮的说明文字布局</b>。
    *
    * <p>把「说明起点 / 可用宽度 / 换行后的行」三件事<b>集中到一处</b>算 ——
    * 之前 {@code layout()}（算按钮高度）和 {@code renderGoals()}（算绘制位置）
    * 各算一遍，两边很容易对不上。</p>
    *
    * @param goal 目标
    * @param buttonWidth 按钮宽度
    * @return 说明布局
    */
   private GoalDescLayout goalDescLayout(SolveGoal goal, int buttonWidth) {
      int nameW = this.font.width(Msg.translatable(goal.shortNameKey()));
      int nameX = GOAL_BTN_PAD_X;
      int descX = nameX + nameW + GOAL_NAME_DESC_GAP;
      // 右边留出「当前目标标记 ●」的位置。
      int descMaxWidth = buttonWidth - 14 - descX;
      String desc = Msg.translatable(goal.descriptionKey()).getString();
      List<String> lines = descMaxWidth > 20 ? this.wrapText(desc, descMaxWidth) : List.of();
      return new GoalDescLayout(descX, descMaxWidth, lines);
   }

   /**
    * 1.0.11b：目标按钮的高度 —— <b>按说明的实际行数</b>算。
    *
    * @param goal 目标
    * @param buttonWidth 按钮宽度
    * @return 按钮高度（像素）
    */
   private int goalButtonHeight(SolveGoal goal, int buttonWidth) {
      GoalDescLayout dl = this.goalDescLayout(goal, buttonWidth);
      int descLines = Math.max(1, dl.lines().size());
      // 说明行 + 上下内边距（名字和说明在同一行，所以按说明行数算高度就够）
      return Math.max(GOAL_BTN_H, 6 + descLines * DESC_LINE_H + 4);
   }

   /**
    * 1.0.11b：目标说明的布局结果。
    *
    * @param descX 说明的起始 x（相对按钮左边缘）
    * @param maxWidth 说明的可用宽度
    * @param lines 换行后的行
    */
   private record GoalDescLayout(int descX, int maxWidth, List<String> lines) {
   }

   /**
    * 1.0.11b：某个纵向区间是否与内容视口相交。
    *
    * <p><b>为什么要做这个判断</b>：1.0.11b 第一版只靠 GL 裁剪，
    * 结果玩家报告<b>整个屏幕的内容都画出来了</b> —— 裁剪在那个环境里没生效。
    * 与其赌裁剪一定work，不如<b>根本不画看不见的东西</b>：
    * 每一块内容（卡片 / 描述行 / 目标按钮）在画之前先问一句
    * 「你还看得见吗」，看不见就跳过。</p>
    *
    * <p>这和 vanilla 的 {@code AbstractSelectionList} 是一个思路 ——
    * 列表条目本来就是<b>按可见区间挑出来</b>再画的，不依赖裁剪兜底。</p>
    *
    * <p>GL 裁剪仍然保留，作为第二道保险（防止边缘像素溢出半个字）。</p>
    *
    * @param top 内容块的顶边（已减去滚动偏移）
    * @param bottom 内容块的底边（已减去滚动偏移）
    */
   private boolean isVisible(int top, int bottom) {
      int viewTop = this.viewportTop;
      int viewBottom = this.viewportTop + this.viewportHeight;

      // 完全在视口上方 / 下方 → 不可见
      return bottom > viewTop && top < viewBottom;
   }

   @Override
   public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
      // 1.0.11b：门禁未解锁时这个界面根本不该存在 —— 万一被渲染了一帧，
      // 直接画空（按钮数组是 null，访问会 NPE）。
      if (this.buttons == null) {
         super.render(g, mouseX, mouseY, partial);
         return;
      }

      this.renderBackground(g);
      ModernBackground.dimScreen(g, this.width, this.height, 0.35F);
      ModeSelectScreen.Layout L = this.layout();
      int cx = this.width / 2;

      ModernBackground.frostPanelWithHeaderBar(g, L.panelX(), L.panelY(), L.panelW(), L.panelH(), BAR_Y, BAR_H);

      // 标题
      g.drawCenteredString(this.font, Msg.translatable("tc4auto.gui.screen_title"), cx, L.panelY() + TITLE_Y, ModernPalette.TITLE_MAIN);
      g.drawCenteredString(this.font, Msg.translatable("tc4auto.gui.screen_subtitle"), cx, L.panelY() + SUBTITLE_Y, ModernPalette.TITLE_SUB);

      // 标题区分隔线
      g.fill(L.panelX() + 14, L.panelY() + HEADER_H - 8, L.panelX() + L.panelW() - 14, L.panelY() + HEADER_H - 7, ModernPalette.BG_DIVIDER);

      // 1.0.11b：内容区裁剪 —— 超出可视区的部分不画（不会糊到面板外面）。
      //
      // <b>两道保险</b>：
      // <ol>
      //   <li><b>GL 裁剪</b>（{@code RenderSystem.enableScissor}，自己算坐标）——
      //       精确到像素，防止边缘半个字溢出；</li>
      //   <li><b>逐块可见性判断</b>（{@link #isVisible}）——
   //       看不见的内容<b>根本不画</b>。1.0.11b 第一版只做了第 1 步，
      //       结果玩家报告"整个屏幕的内容都画出来了"（裁剪在那个环境没生效）。
      //       第 2 步不依赖任何 GL 状态，<b>在任何环境下都有效</b>。</li>
      // </ol>
      int viewTop = L.viewTop();
      int viewBottom = viewTop + L.viewportH();
      this.viewportTop = viewTop;
      this.viewportHeight = L.viewportH();

      this.enableViewportScissor(L.panelX(), viewTop, L.panelX() + L.panelW(), viewBottom);

      // 1.0.8：推荐横幅
      this.renderRecommendation(g, L);

      SolveMode[] modes = SolveMode.values();

      for (int i = 0; i < modes.length; i++) {
         SolveMode mode = modes[i];
         ModeSelectScreen.CardLayout c = L.cards()[i];
         int cardTop = c.cardY() - this.scrollOffset;
         int cardBottom = cardTop + c.cardH();

         // 1.0.11b：整块不可见 → 直接跳过（不画底、不画字、不画按钮）。
         if (!this.isVisible(cardTop, cardBottom)) {
            continue;
         }

         boolean current = mode.id().equals(TC4AutoResearch.getModeId());
         AnimatedButton btn = this.buttons[i];
         boolean hovered = btn != null && btn.isHoveredOrFocused();
         int accent = ModeColors.of(mode);

         // 卡片底
         // 1.0.10：悬停时整张卡片淡染该档位主题色，和按钮的悬停高亮同一套语言。
         int cardBg = current
            ? ModernShapes.withAlpha(accent, 28)
            : (hovered ? ModernShapes.withAlpha(accent, 24) : ModernPalette.BG_CARD);
         ModernShapes.roundedRect(g, c.cardX(), cardTop, c.cardW(), c.cardH(), cardBg);

         // 描边：当前模式用实色强调色，悬停用该档位主题色满色
         int cardEdge = current ? accent : (hovered ? accent : ModernPalette.BG_CARD_EDGE);
         ModernShapes.roundedBorder(g, c.cardX(), cardTop, c.cardW(), c.cardH(), cardEdge);

         // 左侧色条（当前模式最亮，悬停次之）
         g.fill(c.cardX() + 1, cardTop + 3, c.cardX() + 4, cardBottom - 3,
            current ? accent : (hovered ? ModernShapes.withAlpha(accent, 180) : ModernShapes.withAlpha(accent, 110)));

         // 当前模式标记
         if (current) {
            String marker = "●";
            g.drawString(this.font, marker, c.cardX() + c.cardW() - 10, cardTop + 3, accent, false);
         }

         // 描述行：首行强调色，其余次要色
         // 1.0.11b：<b>换行绘制</b> —— 单行 drawString 会让长文案溢出卡片。
         int dy = c.descStartY() - this.scrollOffset;
         int descMaxWidth = c.cardW() - DESC_PAD_X * 2;
         boolean firstLine = true;

         for (String key : mode.descriptionKeys()) {
            List<String> lines = this.wrapText(Msg.translatable(key).getString(), descMaxWidth);

            for (String line : lines) {
               // 1.0.11b：逐行判断可见性 —— 看不见的行根本不画。
               if (this.isVisible(dy, dy + DESC_LINE_H)) {
                  g.drawString(
                     this.font, line, c.cardX() + DESC_PAD_X, dy,
                     firstLine ? ModernShapes.withAlpha(accent, 230) : ModernPalette.BTN_TEXT_SUBTLE, false
                  );
               }

               dy += DESC_LINE_H;
               firstLine = false;
            }
         }
      }

      // 1.0.11：目标区
      this.renderGoals(g, L);

      // 1.0.11b：滚动条（画在裁剪区之内，压在内容上方）。
      this.renderScrollbar(g, L);

      // 1.0.11b：<b>按钮也必须在裁剪区里渲染</b>。
      //
      // 按钮是 Screen 的 renderable widget，由 super.render() 绘制。
      // 如果在裁剪区外调用，滚出可视区的按钮会跑到面板外面去
      // （1.0.11b 第一版的截图里就有一个「专业」按钮浮在面板上方）。
      super.render(g, mouseX, mouseY, partial);

      this.disableViewportScissor();

      // 底部分隔线 + 页脚
      int footY = L.panelY() + L.panelH() - FOOTER_H;
      g.fill(L.panelX() + 14, footY - 4, L.panelX() + L.panelW() - 14, footY - 3, ModernPalette.BG_DIVIDER);
      g.drawCenteredString(this.font, Msg.translatable("tc4auto.gui.footer", this.currentModeShortName()), cx, footY + 5, ModernPalette.HINT_FOOTER);
      // 1.0.11：页脚第二行显示当前目标 —— 玩家一眼能确认「档位 + 目标」两个旋钮的状态。
      g.drawCenteredString(this.font, Msg.translatable("tc4auto.gui.footer_goal", this.currentGoalShortName()), cx, footY + 14, ModernPalette.HINT_FOOTER);
   }

   /**
    * 1.0.11b：开启内容区裁剪（自己算 GL 坐标）。
    *
    * <p>参数是 GUI 缩放坐标系的 {@code (left, top, right, bottom)}。</p>
    *
    * <p>GL 的裁剪框用<b>窗口物理像素</b>，且 y 轴<b>从屏幕底部往上</b>，
    * 所以要换算：glX = left * scale，glY = winH - bottom * scale，
    * glW = (right - left) * scale，glH = (bottom - top) * scale。</p>
    */
   private void enableViewportScissor(int left, int top, int right, int bottom) {
      Minecraft mc = Minecraft.getInstance();

      if (mc == null || mc.getWindow() == null) {
         return;
      }

      // 注意：getGuiScale() 返回的是 double（可能是 1.5 / 2.5 这类分数缩放），
      // 而裁剪框必须是整数像素 —— 统一用 floor 取整。
      int scale = (int)Math.floor(mc.getWindow().getGuiScale());
      int winH = mc.getWindow().getHeight();

      if (scale <= 0) {
         return;
      }

      com.mojang.blaze3d.systems.RenderSystem.enableScissor(
         left * scale,
         winH - bottom * scale,
         (right - left) * scale,
         (bottom - top) * scale
      );
   }

   /** 1.0.11b：关闭内容区裁剪。 */
   private void disableViewportScissor() {
      com.mojang.blaze3d.systems.RenderSystem.disableScissor();
   }

   /**
    * 1.0.11b：渲染滚动条。
    *
    * <p>只有内容超出可视区时才画 —— 否则是噪音。</p>
    */
   private void renderScrollbar(GuiGraphics g, ModeSelectScreen.Layout L) {
      int maxScroll = this.maxScroll();

      if (maxScroll <= 0) {
         return;
      }

      int x = L.panelX() + L.panelW() - 6;
      int top = L.viewTop() + 2;
      int h = L.viewportH() - 4;
      int trackColor = ModernShapes.withAlpha(ModernPalette.BG_DIVIDER, 160);

      g.fill(x, top, x + SCROLLBAR_W, top + h, trackColor);

      // 滑块大小 = 可视比例
      int thumbH = Math.max(12, h * L.viewportH() / Math.max(1, this.contentHeight));
      int maxOffset = maxScroll;
      int thumbY = top + (h - thumbH) * this.scrollOffset / Math.max(1, maxOffset);
      g.fill(x, thumbY, x + SCROLLBAR_W, thumbY + thumbH, ModernPalette.ACCENT_VIOLET);
   }

   /**
    * 1.0.11：渲染解算目标区。
    *
    * <p>结构：一条分隔线 + 标题行 + 三个目标按钮。
    * 按钮左侧有一条目标主题色的色条 —— 和档位卡片用的是同一套视觉语言，
    * 但目标区更紧凑（一行一个），因为目标只有三个、描述也短。</p>
    */
   private void renderGoals(GuiGraphics g, ModeSelectScreen.Layout L) {
      SolveGoal[] goals = SolveGoal.values();

      if (goals.length == 0 || L.goals() == null || L.goals().length != goals.length) {
         return;
      }

      // 分隔线
      int dividerY = L.goalTitleY() - 6 - this.scrollOffset;

      if (this.isVisible(dividerY, dividerY + 1)) {
         g.fill(L.panelX() + 14, dividerY, L.panelX() + L.panelW() - 14, dividerY + 1, ModernPalette.BG_DIVIDER);
      }

      // 标题行
      int goalTitleTextY = L.goalTitleY() + 4 - this.scrollOffset;

      if (this.isVisible(goalTitleTextY, goalTitleTextY + DESC_LINE_H)) {
         g.drawString(
            this.font,
            Msg.translatable("tc4auto.gui.goal_title"),
            L.panelX() + CARD_INSET,
            goalTitleTextY,
            ModernPalette.TITLE_SUB,
            false
         );
      }

      for (int i = 0; i < goals.length; i++) {
         SolveGoal goal = goals[i];
         ModeSelectScreen.GoalLayout gl = L.goals()[i];
         int goalTop = gl.y() - this.scrollOffset;
         int goalBottom = goalTop + gl.h();

         // 1.0.11b：不可见的目标按钮整块跳过。
         if (!this.isVisible(goalTop, goalBottom)) {
            continue;
         }

         boolean current = goal.id().equals(TC4AutoResearch.getGoalId());
         AnimatedButton btn = this.goalButtons == null ? null : this.goalButtons[i];
         boolean hovered = btn != null && btn.isHoveredOrFocused();
         int accent = GoalColors.of(goal);

         // 背景：当前目标淡染主题色，悬停次之
         int bg = current
            ? ModernShapes.withAlpha(accent, 30)
            : (hovered ? ModernShapes.withAlpha(accent, 24) : ModernPalette.BG_CARD);
         ModernShapes.roundedRect(g, gl.x(), goalTop, gl.w(), gl.h(), bg);
         ModernShapes.roundedBorder(
            g, gl.x(), goalTop, gl.w(), gl.h(),
            current ? accent : (hovered ? accent : ModernPalette.BG_CARD_EDGE)
         );

         // 左侧色条
         g.fill(
            gl.x() + 1, goalTop + 3, gl.x() + 4, goalBottom - 3,
            current ? accent : ModernShapes.withAlpha(accent, hovered ? 180 : 110)
         );

         // 目标名（按钮自己画，这里不重复）
         // 目标说明（画在名字右侧的空白处）
         //
         // 1.0.11b：起点/宽度/换行全部走 {@link #goalDescLayout} ——
         // 和 {@code layout()} 里算按钮高度用的是<b>同一份</b>逻辑，
         // 不会出现"高度按 A 算、绘制按 B 画"的错位。
         //
         // 之前的 bug：这里算的是 {@code gl.x() + 10 + nameW + 8}，
         // 但按钮当时是<b>居中</b>画的 —— 名字根本不在那个位置，
         // 于是说明直接压在名字上（玩家报告的「选择和介绍重叠」）。
         GoalDescLayout dl = this.goalDescLayout(goal, gl.w());
         int descX = gl.x() + dl.descX();

         for (int li = 0; li < dl.lines().size(); li++) {
            int lineY = goalTop + 6 + li * DESC_LINE_H;

            if (this.isVisible(lineY, lineY + DESC_LINE_H)) {
               g.drawString(
                  this.font, dl.lines().get(li), descX, lineY,
                  current ? ModernShapes.withAlpha(accent, 235) : ModernPalette.ROW_HINT, false
               );
            }
         }

         // 当前目标标记
         if (current) {
            g.drawString(this.font, "●", gl.x() + gl.w() - 10, goalTop + 5, accent, false);
         }
      }
   }

   private String currentModeShortName() {
      return Msg.translatable(TC4AutoResearch.mode().shortNameKey()).getString();
   }

   /** 1.0.11：当前目标名。 */
   private String currentGoalShortName() {
      return Msg.translatable(TC4AutoResearch.goal().shortNameKey()).getString();
   }

   /**
    * 1.0.8：渲染档位推荐横幅。
    *
    * <p>显示推荐档位 + 最多 2 条理由。若推荐档位正好是当前档位，
    * 用「已匹配」的绿色；否则用琥珀色提示「建议换成 X」。</p>
    */
   private void renderRecommendation(GuiGraphics g, ModeSelectScreen.Layout L) {
      ModeRecommender.Recommendation rec = this.recommendation;
      if (rec == null || L.recommendH() <= 0) {
         return;
      }

      SolveMode recMode = rec.mode();
      boolean matches = recMode.id().equals(TC4AutoResearch.getModeId());
      int accent = ModeColors.of(recMode);
      int edge = matches ? ModernPalette.TYPE_ASPECT : ModernShapes.withAlpha(accent, 180);

      int x = L.panelX() + CARD_INSET;
      int y = L.recommendY() - this.scrollOffset;
      int w = L.panelW() - CARD_INSET * 2;
      int h = L.recommendH() - 4;

      // 1.0.11b：横幅不可见 → 整块跳过。
      if (!this.isVisible(y, y + h)) {
         return;
      }

      ModernShapes.roundedRect(g, x, y, w, h, ModernShapes.withAlpha(accent, 24));
      ModernShapes.roundedBorder(g, x, y, w, h, edge);
      // 左侧强调条
      g.fill(x + 1, y + 3, x + 4, y + h - 3, accent);

      // 标题行
      g.drawString(this.font, this.recommendTitle(), x + DESC_PAD_X, y + 4, ModernShapes.withAlpha(accent, 235), false);

      // 理由行（最多 2 条）
      int dy = y + 16;
      int shown = 0;

      for (String reason : rec.reasons()) {
         if (shown >= RECOMMEND_MAX_REASONS) {
            break;
         }

         if (this.isVisible(dy, dy + DESC_LINE_H)) {
            g.drawString(this.font, Msg.translatable(reason), x + DESC_PAD_X, dy, ModernPalette.ROW_HINT, false);
         }

         dy += DESC_LINE_H;
         shown++;
      }
   }

   /**
    * 1.0.11b：<b>滚轮</b>滚动内容区。
    *
    * <p>鼠标要在内容区上才响应 —— 否则滚轮会同时影响别的界面。</p>
    */
   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
      ModeSelectScreen.Layout L = this.layout();
      int viewTop = L.viewTop();
      int viewBottom = viewTop + L.viewportH();

      if (mouseX < L.panelX() || mouseX > L.panelX() + L.panelW() || mouseY < viewTop || mouseY > viewBottom) {
         return false;
      }

      int maxScroll = this.maxScroll();

      if (maxScroll <= 0) {
         return false;
      }

      int before = this.scrollOffset;
      this.scrollOffset = clamp(this.scrollOffset - (int)Math.signum(delta) * SCROLL_STEP, 0, maxScroll);

      if (this.scrollOffset != before) {
         this.applyScroll();
         return true;
      }

      return false;
   }

   private static int clamp(int v, int min, int max) {
      return Math.max(min, Math.min(max, v));
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private record CardLayout(int btnX, int btnY, int cardX, int cardY, int cardW, int cardH, int btnW, int descStartY) {
   }

   /** 1.0.11：目标按钮的布局。 */
   private record GoalLayout(int x, int y, int w, int h) {
   }

   private record Layout(
      int panelX, int panelY, int panelW, int panelH,
      ModeSelectScreen.CardLayout[] cards,
      int recommendY, int recommendH,
      int goalTitleY, ModeSelectScreen.GoalLayout[] goals,
      int viewTop, int viewportH
   ) {
   }
}
