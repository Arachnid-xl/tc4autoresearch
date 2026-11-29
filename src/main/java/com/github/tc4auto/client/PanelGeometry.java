package com.github.tc4auto.client;

/**
 * 1.0.8：浮层面板的<b>纯几何运算</b>。
 *
 * <p>从 {@link FloatingPanel} 里拆出来，原因是可测性：面板本体依赖
 * {@code ClientConfig}（进而依赖 {@code FMLPaths}），在游戏外没法实例化。
 * 而这里的逻辑 —— 拖拽阈值判定、位置夹取 —— 恰恰是最容易写错的部分
 * （边界越界、误判点击），值得单独测。</p>
 */
public final class PanelGeometry {
   /** 拖拽判定阈值（像素）—— 小于此位移算点击，不算拖动。 */
   public static final double DRAG_THRESHOLD = 3.0;

   private PanelGeometry() {
   }

   /**
    * 判断是否已经越过拖拽阈值。
    *
    * @param dx 相对按下点的 X 位移
    * @param dy 相对按下点的 Y 位移
    */
   public static boolean exceededDragThreshold(double dx, double dy) {
      return dx * dx + dy * dy > DRAG_THRESHOLD * DRAG_THRESHOLD;
   }

   /**
    * 把面板位置夹进屏幕内。
    *
    * <p>关键：面板<b>永远</b>留至少一个像素可见 —— 不能被拖到屏幕外找不回来。
    * 这里的下界是 {@code max(0, screen - size)}，保证面板右边缘/下边缘
    * 不会超出屏幕，但允许它贴边（这样拖到最右下角是可达的）。</p>
    *
    * @param value 期望位置
    * @param size 面板尺寸
    * @param screen 屏幕尺寸
    */
   public static int clampToScreen(int value, int size, int screen) {
      int max = Math.max(0, screen - size);
      return Math.max(0, Math.min(max, value));
   }

   /**
    * 判断点是否落在面板内。
    */
   public static boolean hitTest(int x, int y, int w, int h, double mx, double my) {
      if (w <= 0 || h <= 0) {
         return false;
      }

      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   /**
    * 计算拖动后的新位置。
    *
    * @param mx 当前鼠标 X
    * @param my 当前鼠标 Y
    * @param grabX 按下时鼠标相对面板左上角的 X 偏移
    * @param grabY 按下时鼠标相对面板左上角的 Y 偏移
    * @param w 面板宽
    * @param h 面板高
    * @param screenW 屏幕宽
    * @param screenH 屏幕高
    */
   public static int[] draggedPosition(
      double mx, double my, double grabX, double grabY,
      int w, int h, int screenW, int screenH
   ) {
      int nx = clampToScreen((int)(mx - grabX), w, screenW);
      int ny = clampToScreen((int)(my - grabY), h, screenH);
      return new int[]{nx, ny};
   }
}
