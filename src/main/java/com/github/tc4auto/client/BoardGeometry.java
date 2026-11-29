package com.github.tc4auto.client;

import tc4revival.research.ResearchHex;

/**
 * 1.0.11b：<b>研究台棋盘坐标换算</b>。
 *
 * <p><b>为什么单独抽出来</b>：1.0.11b 第一版的轨迹回放把坐标换算
 * 硬编码成两个魔法数字（{@code HEX_X_OFFSET = 161}、{@code HEX_Y_OFFSET = 169}），
 * 而且<b>漏掉了本体的旋转</b> —— 三个错误叠加，轨迹被画到了完全错误的位置，
 * 玩家只看到文字、看不到图。</p>
 *
 * <p><b>本体的真实做法</b>（反编译 {@code ResearchTableScreen.renderFitted} 得到）：</p>
 * <pre>
 *   pose.translate(leftPos + 169 + pt.x(), topPos + 83 + pt.y(), 0);
 *   pose.mulPose(Axis.ZP.rotation(-90°));
 * </pre>
 *
 * <p>也就是：</p>
 * <ul>
 *   <li><b>格子中心</b> = {@code (leftPos + 169 + pt.x(), topPos + 83 + pt.y())}；
 *       偏移量是 <b>169 / 83</b>，不是 161 / 169；</li>
 *   <li><b>六边形轮廓</b> 绕中心<b>旋转 -90°</b>，
 *       即 {@code (x, y) -> (y, -x)}。</li>
 * </ul>
 *
 * <p>{@code pt} 来自本体的 {@code ResearchTableView.pixel(hex)}，
 * 是轴向坐标（<b>1.0.11b 实测修正</b>）：</p>
 * <pre>
 *   x = 13.5 * q
 *   y = 9√3 * (r + q/2)
 * </pre>
 *
 * <p><b>注意</b>：之前这里写成 {@code x = 13.5q + 9√3(r + q/2), y = 9√3r} ——
 * x/y 写反了，导致自检"通过"却和本体对不上。
 * 现在自检改成<b>直接调本体的 {@code pixel()} 逐格比对</b>。</p>
 */
public final class BoardGeometry {
   /** 本体渲染格子的 X 偏移（相对容器界面 leftPos）。 */
   public static final int HEX_X_OFFSET = 169;
   /** 本体渲染格子的 Y 偏移（相对容器界面 topPos）。 */
   public static final int HEX_Y_OFFSET = 83;
   /** 本体画格子时 16×16 贴图的<b>轮廓原点</b> X 偏移（{@code leftPos + 161 + pt.x()}）。 */
   public static final int HEX_ORIGIN_X_OFFSET = 161;
   /** 本体画格子时 16×16 贴图的<b>轮廓原点</b> Y 偏移（{@code topPos + 75 + pt.y()}）。 */
   public static final int HEX_ORIGIN_Y_OFFSET = 75;

   /** 六边形"半径"（外接圆半径，单位：像素，未缩放）。 */
   public static final double HEX_RADIUS = 8.0;

   private BoardGeometry() {
   }

   /**
    * 格子中心的屏幕坐标。
    *
    * <p><b>1.0.11b 重大修正</b> —— 玩家报「轨迹图偏右下」，根因是<b>没做缩放适配</b>。</p>
    *
    * <p>本体 {@code ResearchTableScreen.render()} 的真实逻辑：</p>
    * <pre>
    *   pose.pushPose();
    *   pose.scale(layoutScale, layoutScale, 1.0F);   // ← 整个界面被缩放
    *   renderFitted(g, mouseX / layoutScale, mouseY / layoutScale, partial);
    *   pose.popPose();
    * </pre>
    *
    * <p>而棋盘（羊皮纸、格子、要素）是在 {@code renderFitted → renderBackground → sheet()}
    * 里画的，<b>全都在这个 scale 之内</b>。
    * 我们挂在 {@code ScreenEvent.Render.Post} 上画，
    * <b>此时 pose 已经没有那个 scale 了</b> —— 必须自己乘回去。</p>
    *
    * <p>本体的坐标换算（{@code sheet()} 里）：</p>
    * <pre>
    *   pose.translate(leftPos + 169 + pt.x(), topPos + 83 + pt.y(), 0);
    * </pre>
    *
    * <p>所以最终屏幕坐标 = {@code (leftPos + 169 + pt.x()) * layoutScale}。</p>
    *
    * <p>另外 {@code leftPos} 也要用<b>本体修正后</b>的尺寸算 ——
    * 本体 {@code init()} 里先把 {@code imageWidth} 改成
    * {@code ceil(imageWidth / layoutScale)}，<b>然后</b>才调 {@code super.init()}，
    * 所以 {@code leftPos} 反映的是缩放后的界面。</p>
    *
    * @param leftPos 容器界面左边缘（本体 {@code leftPos}，已含缩放修正）
    * @param topPos  容器界面上边缘
    * @param ptX     {@code ResearchTableView.pixel(hex).x()}
    * @param ptY     {@code ResearchTableView.pixel(hex).y()}
    * @param scale   本体的 {@code layoutScale}
    * @return {@code {x, y}}
    */
   public static double[] center(int leftPos, int topPos, double ptX, double ptY, float scale) {
      double x = (leftPos + HEX_X_OFFSET + ptX) * scale;
      double y = (topPos + HEX_Y_OFFSET + ptY) * scale;
      return new double[]{x, y};
   }

   /**
    * 格子中心的<b>未缩放</b>坐标（供自检比对用，不乘 scale）。
    */
   public static double[] centerUnscaled(int leftPos, int topPos, double ptX, double ptY) {
      return new double[]{leftPos + HEX_X_OFFSET + ptX, topPos + HEX_Y_OFFSET + ptY};
   }

   /**
    * 格子<b>轮廓原点</b>的屏幕坐标 —— <b>本体画格子的方式</b>。
    *
    * <p><b>1.0.11b：这是对齐本体的关键</b>。</p>
    *
    * <p>本体画格子用的是 <b>16×16 的像素贴图</b>
    * （{@code gui/hex1} / {@code gui/hex2}），
    * 贴图的<b>左上角</b>放在「轮廓原点」：</p>
    * <pre>
    *   uvQuad(g, texture("gui/hex1"), leftPos + 161 + pt.x(), topPos + 75 + pt.y(),
    *           16, 16, 0, 0, 1, 1, 0xFFFFFF, 0.25f, false);
    * </pre>
    *
    * <p>贴图 16×16 覆盖 {@code [ox, ox+16]}，
    * 所以框的<b>中心</b>在 {@code ox + 8} = {@code leftPos + 169 + pt.x()}
    * —— 和 {@link #HEX_X_OFFSET} 那个 169 对得上。</p>
    *
    * <p><b>为什么之前会「偏几个像素」</b>：我们用矢量多边形，
    * 以<b>中心</b>为基准 + {@link #cellShape} 的相对顶点
    * （{-7.5,0} {-4,6.5} …）。几何上应该等价于贴图，
    * 但只要本体贴图里的六边形<b>边框线不在理论中心</b>
    * （像素画常常不是数学对称的），两者就会差几个像素。
    * <b>直接用本体的贴图和原点，就不存在这个问题了。</b></p>
    *
    * @param leftPos 容器界面左边缘
    * @param topPos  容器界面上边缘
    * @param ptX     {@code ResearchTableView.pixel(hex).x()}
    * @param ptY     {@code ResearchTableView.pixel(hex).y()}
    * @param scale   本体的 {@code layoutScale}
    * @return {@code {x, y}} = 轮廓原点（贴图左上角）
    */
   public static double[] outlineOrigin(int leftPos, int topPos, double ptX, double ptY, float scale) {
      double x = (leftPos + HEX_ORIGIN_X_OFFSET + ptX) * scale;
      double y = (topPos + HEX_ORIGIN_Y_OFFSET + ptY) * scale;
      return new double[]{x, y};
   }

   /**
    * 格子轮廓原点的屏幕坐标（直接接受 hex）。
    *
    * @param leftPos 容器界面左边缘
    * @param topPos  容器界面上边缘
    * @param hex     棋盘坐标
    * @param scale   缩放系数
    * @return {@code {x, y}}，取不到时返回 {@code null}
    */
   public static double[] outlineOriginOf(int leftPos, int topPos, ResearchHex hex, float scale) {
      if (hex == null) {
         return null;
      }

      try {
         tc4revival.client.ResearchTableView.Point pt = tc4revival.client.ResearchTableView.pixel(hex);

         if (pt == null) {
            return null;
         }

         return outlineOrigin(leftPos, topPos, pt.x(), pt.y(), scale);
      } catch (RuntimeException e) {
         return null;
      }
   }
   /**
    * 六边形轮廓顶点 —— <b>绕格子中心旋转 -90°</b>后的结果。
    *
    * <p><b>1.0.11b：已废弃，请用 {@link #cellShape}。</b></p>
    *
    * <p>本体画格子的六边形（{@code starHex}）用的是
    * {@code cellOutline()} 的<b>原始顶点</b>（<b>不旋转</b>）；
    * 只有画符文（rune）时才旋转 -90°。
    * 要"盖在本体格子上"必须用不旋转的 {@link #cellShape}。</p>
    *
    * <p>本体的轴向六边形顶点（{@code ResearchTableView.cellOutline()}）：</p>
    * <pre>
    *   (0.5, 8.0) (4.0, 14.5) (12.0, 14.5) (15.5, 8.0) (12.0, 1.5) (4.0, 1.5)
    * </pre>
    *
    * @param cx    格子中心屏幕 x
    * @param cy    格子中心屏幕 y
    * @param scale 缩放系数
    * @return 6 个顶点的 {@code {x, y}} 数组
    *
    * @deprecated 用 {@link #cellShape} —— 本体格子是<b>不旋转</b>的。
    */
   @Deprecated
   public static double[][] hexagon(double cx, double cy, float scale) {
      // 轴向六边形顶点（未旋转），与本体 cellOutline() 一致
      final double[][] axial = {
         {0.5, 8.0}, {4.0, 14.5}, {12.0, 14.5},
         {15.5, 8.0}, {12.0, 1.5}, {4.0, 1.5}
      };
      double[][] out = new double[6][2];

      for (int i = 0; i < 6; i++) {
         // 旋转 -90°：(x, y) -> (y, -x)
         double rx = axial[i][1];
         double ry = -axial[i][0];
         out[i][0] = cx + rx * scale;
         out[i][1] = cy + ry * scale;
      }

      return out;
   }

   /**
    * 六边形轮廓顶点 —— <b>本体画格子的形状</b>（<b>不旋转</b>）。
    *
    * <p><b>重要</b>：本体画六边形格子（{@code starHex}）时，
    * 直接用 {@code cellOutline()} 的原始顶点，
    * 相对于轮廓原点（{@code leftPos + 161 + pt.x()}）——<b>没有旋转</b>。
    * 只有画符文时才用 {@code pose.mulPose(rotation(-90°))} 旋转。</p>
    *
    * <p>所以要"盖在本体格子上"，必须用<b>不旋转</b>的形状 ——
    * 否则六边形的朝向不对，描边和填充都会偏出去。</p>
    *
    * <p>顶点相对几何中心（{@code cellOutline()} 的中心是 {@code (8, 8)}）：</p>
    * <pre>
    *   (-7.5, 0) (-4, 6.5) (4, 6.5) (7.5, 0) (4, -6.5) (-4, -6.5)
    * </pre>
    *
    * @param cx    格子中心屏幕 x
    * @param cy    格子中心屏幕 y
    * @param scale 缩放系数
    * @return 6 个顶点的 {@code {x, y}} 数组
    */
   public static double[][] cellShape(double cx, double cy, float scale) {
      // 与 cellOutline() 一致，但直接以几何中心 (8, 8) 为基准
      final double[][] rel = {
         {-7.5, 0.0}, {-4.0, 6.5}, {4.0, 6.5},
         {7.5, 0.0}, {4.0, -6.5}, {-4.0, -6.5}
      };
      double[][] out = new double[6][2];

      for (int i = 0; i < 6; i++) {
         out[i][0] = cx + rel[i][0] * scale;
         out[i][1] = cy + rel[i][1] * scale;
      }

      return out;
   }

   /**
    * 格子中心的屏幕坐标（直接接受 hex）。
    *
    * @param leftPos 容器界面左边缘
    * @param topPos  容器界面上边缘
    * @param hex     棋盘坐标
    * @param scale   缩放系数
    * @return {@code {x, y}}，取不到时返回 {@code null}
    */
   public static double[] centerOf(int leftPos, int topPos, ResearchHex hex, float scale) {
      if (hex == null) {
         return null;
      }

      try {
         tc4revival.client.ResearchTableView.Point pt = tc4revival.client.ResearchTableView.pixel(hex);

         if (pt == null) {
            return null;
         }

         return center(leftPos, topPos, pt.x(), pt.y(), scale);
      } catch (RuntimeException e) {
         return null;
      }
   }

   /**
    * 六边形<b>内接多边形</b>（用于填充）。
    *
    * <p>用轮廓顶点向中心收缩 {@code inset} 像素得到 ——
    * 这样填充区和描边不会重叠，看起来更干净。</p>
    *
    * @param cx    中心 x
    * @param cy    中心 y
    * @param scale 缩放
    * @param inset 收缩像素
    * @return 顶点数组
    */
   public static double[][] hexagonInset(double cx, double cy, float scale, double inset) {
      return insetOf(hexagon(cx, cy, scale), cx, cy, inset);
   }

   /**
    * <b>本体格子形状</b>的内接多边形（用于填充）。
    *
    * @param cx    中心 x
    * @param cy    中心 y
    * @param scale 缩放
    * @param inset 收缩像素
    * @return 顶点数组
    */
   public static double[][] cellShapeInset(double cx, double cy, float scale, double inset) {
      return insetOf(cellShape(cx, cy, scale), cx, cy, inset);
   }

   /**
    * 把轮廓顶点向中心收缩 {@code inset} 像素。
    */
   private static double[][] insetOf(double[][] outer, double cx, double cy, double inset) {
      double[][] out = new double[outer.length][2];

      for (int i = 0; i < outer.length; i++) {
         double dx = outer[i][0] - cx;
         double dy = outer[i][1] - cy;
         double len = Math.hypot(dx, dy);

         if (len < 1e-6) {
            out[i][0] = cx;
            out[i][1] = cy;
            continue;
         }

         double k = Math.max(0.0, len - inset) / len;
         out[i][0] = cx + dx * k;
         out[i][1] = cy + dy * k;
      }

      return out;
   }
}
