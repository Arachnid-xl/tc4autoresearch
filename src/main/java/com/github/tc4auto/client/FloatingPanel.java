package com.github.tc4auto.client;

/**
 * 1.0.8：可拖动的浮层面板。
 *
 * <p>解决两个实际痛点：</p>
 * <ul>
 *   <li><b>被 JEI 挡住</b> —— JEI 的物品列表默认渲染在屏幕右侧，会盖住
 *       原本贴右上角的建议卡 / 解算预览。1.0.8 把默认位置挪到<b>左上角</b>
 *       （JEI 默认不占的位置），同时让玩家可以拖到任何地方。</li>
 *   <li><b>位置不能固定</b> —— 不同分辨率、不同 JEI 配置下，「右上角」
 *       未必是好位置。拖动后位置持久化到客户端配置，下次还在那儿。</li>
 * </ul>
 *
 * <p><b>交互</b>：在面板上按住鼠标左键即可拖动（拖动阈值 3px，
 * 避免误点击被当成拖动）。松手即保存位置。</p>
 *
 * <p><b>边界</b>：位置始终被夹在屏幕内 —— 面板不会被拖到屏幕外找不回来。</p>
 */
public final class FloatingPanel {
   /** 面板槽位（决定位置存到配置的哪个字段）。 */
   public enum Slot {
      /** 解题建议卡。 */
      ADVICE,
      /** 解算结果预览面板。 */
      PREVIEW
   }

   private final Slot slot;
   /**
    * 位置是否已经初始化过。
    *
    * <p><b>为什么不能直接用 static final 读配置</b>：面板对象是静态字段，
    * 类加载时就会构造 —— 但那时 {@code ClientConfig.load()} 可能还没跑
    * （它在 {@code KeyHandler.register()} 里调），读到的就永远是默认值，
    * 玩家拖过的位置会「丢一次」，要下次启动才生效。</p>
    *
    * <p>所以这里改成<b>首次使用时才读配置</b>（懒加载），保证拿到的是
    * load() 之后的真实值。</p>
    */
   private boolean initialized;
   private int x;
   private int y;
   private int w;
   private int h;
   private boolean pressing;
   private boolean dragging;
   private double pressX;
   private double pressY;
   private double grabX;
   private double grabY;
   /** 本次拖动是否已经移动过（用于松手时决定要不要落盘）。 */
   private boolean moved;

   public FloatingPanel(Slot slot) {
      this.slot = slot;
   }

   // ===== 位置读写 =====

   public int x() {
      this.ensureInitialized();
      return this.x;
   }

   public int y() {
      this.ensureInitialized();
      return this.y;
   }

   public int width() {
      return this.w;
   }

   public int height() {
      return this.h;
   }

   public boolean isDragging() {
      return this.dragging;
   }

   /** 首次使用时从配置里读一次位置。 */
   private void ensureInitialized() {
      if (!this.initialized) {
         this.initialized = true;
         ClientConfig.OverlayPosition p = positionOf(this.slot);
         this.x = p.x();
         this.y = p.y();
      }
   }

   /**
    * 设定面板尺寸，并把位置夹回屏幕内。
    *
    * <p>每帧都调用 —— 这样分辨率变化或面板内容变长时都不会跑出屏幕。</p>
    */
   public void setSize(int w, int h, int screenW, int screenH) {
      this.ensureInitialized();
      this.w = w;
      this.h = h;
      this.x = PanelGeometry.clampToScreen(this.x, w, screenW);
      this.y = PanelGeometry.clampToScreen(this.y, h, screenH);
   }

   // ===== 鼠标交互 =====

   public boolean hitTest(double mx, double my) {
      this.ensureInitialized();
      return PanelGeometry.hitTest(this.x, this.y, this.w, this.h, mx, my);
   }

   /**
    * 鼠标按下。
    *
    * @return 是否消费了这次事件（消费掉才能开始拖动）
    */
   public boolean onMousePress(double mx, double my) {
      this.ensureInitialized();

      if (!this.hitTest(mx, my)) {
         return false;
      }

      this.pressing = true;
      this.dragging = false;
      this.moved = false;
      this.pressX = mx;
      this.pressY = my;
      this.grabX = mx - this.x;
      this.grabY = my - this.y;
      return true;
   }

   /**
    * 鼠标拖动。
    *
    * @return 是否消费了这次事件
    */
   public boolean onMouseDrag(double mx, double my, int screenW, int screenH) {
      if (!this.pressing) {
         return false;
      }

      double dx = mx - this.pressX;
      double dy = my - this.pressY;

      if (!this.dragging && PanelGeometry.exceededDragThreshold(dx, dy)) {
         this.dragging = true;
         this.moved = true;
      }

      if (this.dragging) {
         int[] pos = PanelGeometry.draggedPosition(
            mx, my, this.grabX, this.grabY, this.w, this.h, screenW, screenH
         );
         this.x = pos[0];
         this.y = pos[1];
      }

      return this.dragging;
   }

   /**
    * 鼠标松开。
    *
    * @return 位置是否变了（变了就应该落盘）
    */
   public boolean onMouseRelease() {
      if (!this.pressing) {
         return false;
      }

      this.pressing = false;
      this.dragging = false;

      if (this.moved) {
         this.moved = false;
         savePosition();
         return true;
      }

      return false;
   }

   /** 位置持久化。 */
   public void savePosition() {
      switch (this.slot) {
         case ADVICE -> ClientConfig.setAdvicePanelPosition(this.x, this.y);
         case PREVIEW -> ClientConfig.setPreviewPanelPosition(this.x, this.y);
      }
   }

   // ===== 内部 =====

   private static ClientConfig.OverlayPosition positionOf(Slot slot) {
      return switch (slot) {
         case ADVICE -> ClientConfig.advicePanelPosition();
         case PREVIEW -> ClientConfig.previewPanelPosition();
      };
   }
}
