package com.github.tc4auto.client;

/**
 * 1.0.11b：<b>轨迹可视化的开关状态机</b>。
 *
 * <p>玩家要求：</p>
 * <ul>
 *   <li><b>H</b> —— 开关整个棋盘视觉效果（格子高亮 / 连线 / 步号）；</li>
 *   <li><b>Shift+H</b> —— 开关 hex 坐标标注。</li>
 * </ul>
 *
 * <p><b>为什么单独抽出来</b>：渲染本身依赖 Minecraft 运行时（{@code GuiGraphics}），
 * 自检没法直接跑。把「开关怎么组合」这部分纯逻辑抽出来，
 * 就能用自检锁住 —— 否则很容易出现
 * 「H 按了没反应」「Shift+H 把总开关也关了」这类退化。</p>
 *
 * <p><b>两个开关的关系</b>：</p>
 * <ul>
 *   <li>视觉总开关关掉时，hex 标注的设置<b>保留</b>（不重置）——
 *       玩家重新打开视觉时，之前的选择还在；</li>
 *   <li>视觉总开关关掉时，hex 标注<b>无从显示</b>（整块都不画），
 *       所以这时候按 Shift+H 要额外提示玩家。</li>
 * </ul>
 */
public final class TraceVisualToggle {
   /** 棋盘视觉效果是否开启。 */
   private static boolean boardVisuals = true;
   /** 是否在格子上标 hex 坐标。 */
   private static boolean hexLabels = false;
   /**
    * 1.0.11b：控制条面板是否可见。
    *
    * <p><b>1.0.11b 修</b>：玩家反馈「按 H 之后不应该存在这个面板」——
    * 之前我把它改成了「紧凑小条」，玩家明确说不要，
    * 意思是<b>按 H 之后画面上一个像素都不该留</b>。</p>
    *
    * <p>所以这里单独开一个开关：按 H 会同时关掉
    * <b>棋盘视觉</b>和<b>控制条面板</b>。</p>
    */
   private static boolean panelVisible = true;

   private TraceVisualToggle() {
   }

   /**
    * 切换棋盘视觉效果（按 <b>H</b>）。
    *
    * <p><b>1.0.11b</b>：按 H 同时把<b>控制条面板</b>也关掉 ——
    * 玩家要的是「按 H 之后画面上什么都不剩」。</p>
    *
    * @return 切换后的视觉状态
    */
   public static boolean toggleBoardVisuals() {
      boardVisuals = !boardVisuals;

      // 1.0.11b：棋盘视觉关掉时，面板一起消失。
      // （重新打开时面板也会回来 —— 否则玩家就没法用步进按钮了。）
      panelVisible = boardVisuals;

      return boardVisuals;
   }

   /**
    * 切换 hex 坐标标注（按 <b>Shift+H</b>）。
    *
    * <p><b>不会</b>连带关闭棋盘视觉效果 —— 两个开关互相独立。</p>
    *
    * @return 切换后的状态
    */
   public static boolean toggleHexLabels() {
      hexLabels = !hexLabels;
      return hexLabels;
   }

   /** 棋盘视觉效果是否开启。 */
   public static boolean boardVisualsEnabled() {
      return boardVisuals;
   }

   /**
    * 控制条面板是否可见。
    *
    * <p><b>1.0.11b</b>：按 H 之后必须是 {@code false} ——
    * 玩家原话：「按下 H 键之后，不应该存在这个面板的」。</p>
    */
   public static boolean panelVisible() {
      return panelVisible;
   }

   /**
    * 设置控制条面板是否可见。
    *
    * <p>用来实现「按 T 步进时面板重新出现」——
    * 玩家关掉面板后还想步进，这个动作应该把面板唤回来。</p>
    *
    * @param visible 是否可见
    */
   public static void setPanelVisible(boolean visible) {
      panelVisible = visible;
   }

   /**
    * 面板是否可见（内部别名，语义更直白）。
    */
   public static boolean isPanelVisible() {
      return panelVisible;
   }

   /** 是否显示 hex 坐标标注（仅在视觉总开关开启时才有意义）。 */
   public static boolean hexLabelsEnabled() {
      return hexLabels;
   }

   /**
    * 当前<b>实际</b>会不会画出 hex 坐标。
    *
    * <p>视觉总开关关掉时，即使 hex 标注开着也画不出来 ——
    * 这个判断用来决定要不要给玩家额外提示。</p>
    */
   public static boolean hexLabelsVisible() {
      return boardVisuals && hexLabels;
   }

   /** 恢复默认状态（自检用）。 */
   public static void reset() {
      boardVisuals = true;
      hexLabels = false;
      panelVisible = true;
   }
}
