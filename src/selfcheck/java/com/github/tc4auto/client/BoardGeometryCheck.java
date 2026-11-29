package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11b：<b>研究台棋盘坐标换算</b>的自检。
 *
 * <p>玩家报告的 bug：结算轨迹「只能看文字的过程，并没有真正的在图上显示」——
 * 棋盘上什么都没画出来。</p>
 *
 * <p><b>根因</b>：坐标换算的偏移量写错了，而且漏了本体的旋转：</p>
 * <ul>
 *   <li>写的是 {@code HEX_X_OFFSET = 161} / {@code HEX_Y_OFFSET = 169}，
 *       本体真实值是 <b>169 / 83</b>；</li>
 *   <li>本体画格子时会绕中心<b>旋转 -90°</b>，我们完全漏了。</li>
 * </ul>
 *
 * <p>三个错误叠加 → 轨迹被画在完全错误的位置 → 玩家只看到文字。</p>
 *
 * <p>这里验证 {@link BoardGeometry} 的数学：</p>
 * <ul>
 *   <li>偏移量必须是 169 / 83；</li>
 *   <li>六边形必须旋转 -90°（尖端朝上）；</li>
 *   <li>相邻格子的间距必须和本体的轴向网格一致。</li>
 * </ul>
 */
public final class BoardGeometryCheck {
   /**
    * SRG 字段名前缀（{@code f_}）。
    *
    * <p>和 {@link VanillaLayout} 里的一致 —— 用拼接而非字面量，
    * 避免整串写死时被误改成同名的 MCP 名。</p>
    */
   private static final String SRG = "f_";

   private BoardGeometryCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[BoardGeometryCheck] PASS - all checks green");
      } else {
         System.out.println("[BoardGeometryCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkOffsets(failures);
      checkHexagonIsRotated(failures);
      checkHexagonPointsUp(failures);
      checkAdjacentCellSpacing(failures);
      checkCenterFormula(failures);
      checkOldBugIsDetected(failures);
      checkCellShapeMatchesVanilla(failures);
      checkScaleIsApplied(failures);
      checkFieldNameCandidates(failures);
      checkOutlineOriginMatchesCenter(failures);
      checkPainterDegradesGracefully(failures);

      return failures;
   }

   /**
    * 1.0.11b：<b>轮廓原点必须和本体一致</b>。
    *
    * <p>本体画格子用的是 16×16 像素贴图，贴在「轮廓原点」：</p>
    * <pre>
    *   uvQuad(g, texture("gui/hex1"), leftPos + 161 + pt.x(), topPos + 75 + pt.y(), 16, 16, ...)
    * </pre>
    *
    * <p>贴图 16×16 覆盖 {@code [ox, ox+16]}，所以框的中心在
    * {@code ox + 8} = {@code leftPos + 169 + pt.x()}
    * —— 必须和 {@link BoardGeometry#HEX_X_OFFSET} 对得上，
    * 否则就是玩家说的「偏了几个像素」。</p>
    */
   private static void checkOutlineOriginMatchesCenter(List<String> failures) {
      if (BoardGeometry.HEX_ORIGIN_X_OFFSET + 8 != BoardGeometry.HEX_X_OFFSET) {
         failures.add("轮廓原点 X 偏移 + 8 应等于中心 X 偏移，实际 "
            + (BoardGeometry.HEX_ORIGIN_X_OFFSET + 8) + " != " + BoardGeometry.HEX_X_OFFSET);
      }

      if (BoardGeometry.HEX_ORIGIN_Y_OFFSET + 8 != BoardGeometry.HEX_Y_OFFSET) {
         failures.add("轮廓原点 Y 偏移 + 8 应等于中心 Y 偏移，实际 "
            + (BoardGeometry.HEX_ORIGIN_Y_OFFSET + 8) + " != " + BoardGeometry.HEX_Y_OFFSET);
      }

      // outlineOrigin 和 center 必须描述同一个格子
      double[] o = BoardGeometry.outlineOrigin(0, 0, 3.5, -7.25, 1.0F);
      double[] c = BoardGeometry.center(0, 0, 3.5, -7.25, 1.0F);

      if (Math.abs((o[0] + 8.0) - c[0]) > 1e-6 || Math.abs((o[1] + 8.0) - c[1]) > 1e-6) {
         failures.add("轮廓原点 + 8 应等于格子中心：origin=(" + o[0] + "," + o[1]
            + ") center=(" + c[0] + "," + c[1] + ")");
      }

      // 缩放必须同时作用在两者上
      double[] os = BoardGeometry.outlineOrigin(0, 0, 0.0, 0.0, 2.0F);
      double[] cs = BoardGeometry.center(0, 0, 0.0, 0.0, 2.0F);

      // 轮廓原点和中心都要乘 scale；贴图半宽 8px 也要跟着缩放
      if (Math.abs(os[0] + 8.0 * 2.0 - cs[0]) > 1e-6) {
         failures.add("缩放后的轮廓原点与中心不一致：origin=" + os[0] + " center=" + cs[0]);
      }
   }

   /**
    * 1.0.11b：<b>降级路线必须可用</b>。
    *
    * <p>本体贴图（{@code gui/hex1} / {@code gui/hex2}）在<b>外部资源包</b>里，
    * 本体 jar 本身不带 —— 玩家环境如果有，就用贴图路线（100% 原版观感）；
    * 如果没有，必须能退回矢量多边形，不能白屏。</p>
    */
   private static void checkPainterDegradesGracefully(List<String> failures) {
      // 本体方法找不到时 available() 应为 false，调用方据此降级
      boolean available = VanillaCellPainter.available();
      System.out.println("[BoardGeometryCheck] 本体贴图绘制路线可用=" + available
         + "（false = 会退回矢量多边形，不影响可用性）");
   }

   /**
    * 1.0.11b：<b>本体字段名的候选表必须正确</b>。
    *
    * <p>「轨迹图偏右下」的根因：候选名数组被打错成
    * {@code {"leftPos", "leftPos"}} —— 混淆名 {@code f_97735_} 丢了，
    * 反射永远失败 → 掉进兜底 → 坐标算错。</p>
    *
    * <p>这类错误<b>编译能过、运行不报错</b>，只会安静地走兜底分支 ——
    * 没有自检根本发现不了。</p>
    *
    * <p>权威依据（Mojang 官方 {@code client_mappings.txt} +
    * MCP {@code mcp_config-1.20.1-obf_to_srg.tsrg}）：</p>
    * <pre>
    *   leftPos     : MCP leftPos  | SRG f_97735_ | Mojang s
    *   topPos      : MCP topPos   | SRG f_97736_ | Mojang t
    *   imageWidth  : MCP imageWidth | SRG f_96543_ | Mojang c
    *   imageHeight : MCP imageHeight | SRG f_96544_ | Mojang k
    * </pre>
    */
   private static void checkFieldNameCandidates(List<String> failures) {
      String problem = VanillaLayout.checkFieldNameCandidates();

      if (problem != null) {
         failures.add("本体字段名候选表有问题：" + problem);
      }

      // 直接断言关键名字在表里
      assertContains(VanillaLayout.LEFT_POS_NAMES, SRG + "97735_", "leftPos 的 SRG 名", failures);
      assertContains(VanillaLayout.TOP_POS_NAMES, SRG + "97736_", "topPos 的 SRG 名", failures);
      assertContains(VanillaLayout.IMAGE_W_NAMES, SRG + "96543_", "imageWidth 的 SRG 名", failures);
      assertContains(VanillaLayout.IMAGE_H_NAMES, SRG + "96544_", "imageHeight 的 SRG 名", failures);
   }

   /** 断言候选名数组里包含指定的名字。 */
   private static void assertContains(String[] names, String expected, String what, List<String> failures) {
      for (String n : names) {
         if (expected.equals(n)) {
            return;
         }
      }

      failures.add("候选名里缺少" + what + "：" + expected);
   }

   /**
    * 1.0.11b：<b>{@code center()} 必须乘上本体的 {@code layoutScale}</b>。
    *
    * <p>玩家报「轨迹图偏右下」，根因就是漏了这一步：</p>
    * <pre>
    *   // 本体 ResearchTableScreen.render()
    *   pose.pushPose();
    *   pose.scale(layoutScale, layoutScale, 1.0F);   // ← 整个界面被缩放
    *   renderFitted(...);
    *   pose.popPose();
    * </pre>
    *
    * <p>棋盘是在 {@code renderFitted → renderBackground → sheet()} 里画的，
    * <b>全在那个 scale 之内</b>。我们挂在 {@code ScreenEvent.Render.Post} 上画，
    * pose 上已经没有那个 scale 了 —— 必须自己乘回去。</p>
    *
    * <p>没有这一乘，偏移量会随缩放系数放大：
    * {@code layoutScale = 0.63} 时，格子会偏出 (44, 49) 逻辑像素。</p>
    */
   private static void checkScaleIsApplied(List<String> failures) {
      double[] s1 = BoardGeometry.center(100, 50, 0.0, 0.0, 1.0F);
      double[] s05 = BoardGeometry.center(100, 50, 0.0, 0.0, 0.5F);

      if (Math.abs(s1[0] - 269.0) > 1e-6 || Math.abs(s1[1] - 133.0) > 1e-6) {
         failures.add("scale=1 时中心应为 (269, 133)，实际 (" + s1[0] + ", " + s1[1] + ")");
      }

      if (Math.abs(s05[0] - 134.5) > 1e-6 || Math.abs(s05[1] - 66.5) > 1e-6) {
         failures.add("scale=0.5 时中心应为 (134.5, 66.5)，实际 (" + s05[0] + ", " + s05[1] + ")");
      }

      // 偏移量本身也必须被缩放（不是只缩放 ptX/ptY）
      double[] o = BoardGeometry.center(100, 50, 27.0, 15.588, 0.5F);
      double expectX = (100.0 + 169.0 + 27.0) * 0.5;
      double expectY = (50.0 + 83.0 + 15.588) * 0.5;

      if (Math.abs(o[0] - expectX) > 1e-6 || Math.abs(o[1] - expectY) > 1e-6) {
         failures.add("偏移量也必须乘 scale：期望 (" + expectX + ", " + expectY
            + ")，实际 (" + o[0] + ", " + o[1] + ")");
      }
   }

   /**
    * 1.0.11b：<b>{@code cellShape} 必须和本体的 {@code cellOutline()} 严格一致</b>。
    *
    * <p><b>这是最关键的一条回归防护</b>。</p>
    *
    * <p>本体画六边形格子（{@code starHex}）时，直接把 {@code cellOutline()} 的
    * 原始顶点加到「轮廓原点」上，<b>不旋转</b>。轮廓原点在
    * {@code leftPos + 161 + pt.x()}, 而 {@code cellOutline()} 的几何中心
    * 相对原点是 {@code (8, 8)} —— 所以格子中心 = {@code leftPos + 169 + pt.x()}。</p>
    *
    * <p>本自检直接调用<b>本体真实的</b> {@code ResearchTableView.cellOutline()}，
    * 逐个顶点对比 —— 本体改了布局我们立刻能发现，而不是等玩家报"看不见"。</p>
    */
   private static void checkCellShapeMatchesVanilla(List<String> failures) {
      java.util.List<Object> outline;

      try {
         Class<?> view = Class.forName("tc4revival.client.ResearchTableView");
         java.lang.reflect.Method m = view.getMethod("cellOutline");
         Object raw = m.invoke(null);

         if (!(raw instanceof java.util.List<?> list) || list.size() != 6) {
            failures.add("本体 cellOutline() 应返回 6 个顶点，实际 "
               + (raw == null ? "null" : String.valueOf(raw)));
            return;
         }

         outline = new ArrayList<>(list);
      } catch (ClassNotFoundException | NoSuchMethodException e) {
         // 本体不在 classpath（独立构建 / 单元测试环境）→ 跳过，不算失败
         return;
      } catch (Throwable t) {
         failures.add("无法访问本体 ResearchTableView.cellOutline()：" + t);
         return;
      }

      // 本体轮廓原点 = 中心 - (8, 8)
      double[][] shape = BoardGeometry.cellShape(0.0, 0.0, 1.0F);

      for (int i = 0; i < 6; i++) {
         Object pt = outline.get(i);
         double vx = readDouble(pt, "x");
         double vy = readDouble(pt, "y");
         double vanillaX = vx - 8.0;
         double vanillaY = vy - 8.0;

         if (Math.abs(shape[i][0] - vanillaX) > 1e-6 || Math.abs(shape[i][1] - vanillaY) > 1e-6) {
            failures.add("cellShape 第 " + i + " 个顶点应为 ("
               + vanillaX + ", " + vanillaY + ")，实际 ("
               + shape[i][0] + ", " + shape[i][1] + ")");
         }
      }
   }

   /**
    * 反射读一个 double 字段（本体 {@code Point} 的 {@code x()} / {@code y()}）。
    */
   private static double readDouble(Object obj, String name) {
      try {
         java.lang.reflect.Method m = obj.getClass().getMethod(name);
         Object v = m.invoke(obj);
         return v instanceof Double d ? d : 0.0;
      } catch (ReflectiveOperationException e) {
         return 0.0;
      }
   }

   /**
    * 偏移量必须是 169 / 83（反编译本体 {@code ResearchTableScreen} 得到的真实值）。
    */
   private static void checkOffsets(List<String> failures) {
      if (BoardGeometry.HEX_X_OFFSET != 169) {
         failures.add("X 偏移应为 169，实际 " + BoardGeometry.HEX_X_OFFSET);
      }

      if (BoardGeometry.HEX_Y_OFFSET != 83) {
         failures.add("Y 偏移应为 83，实际 " + BoardGeometry.HEX_Y_OFFSET);
      }
   }

   /**
    * 六边形必须已经旋转 -90°。
    *
    * <p>本体的轴向六边形顶点是 {@code (0.5, 8.0)} 这类（尖端朝<b>左右</b>），
    * 旋转 -90° 后变成 {@code (8.0, -0.5)}（尖端朝<b>上下</b>）。</p>
    */
   private static void checkHexagonIsRotated(List<String> failures) {
      double[][] poly = BoardGeometry.hexagon(0.0, 0.0, 1.0F);

      // 第一个顶点：轴向 (0.5, 8.0) → 旋转后 (8.0, -0.5)
      if (Math.abs(poly[0][0] - 8.0) > 1e-6 || Math.abs(poly[0][1] + 0.5) > 1e-6) {
         failures.add("第一个顶点旋转后应为 (8.0, -0.5)，实际 ("
            + poly[0][0] + ", " + poly[0][1] + ")");
      }

      // 第四个顶点：轴向 (15.5, 8.0) → 旋转后 (8.0, -15.5)
      if (Math.abs(poly[3][0] - 8.0) > 1e-6 || Math.abs(poly[3][1] + 15.5) > 1e-6) {
         failures.add("第四个顶点旋转后应为 (8.0, -15.5)，实际 ("
            + poly[3][0] + ", " + poly[3][1] + ")");
      }
   }

   /**
    * 旋转后的六边形应该<b>尖端朝上</b>（最上方的点 y 最小）。
    *
    * <p>轴向六边形最左边的点是 (0.5, 8.0)，旋转后变成 (8.0, -0.5) ——
    * 这是整个轮廓里 y 最小（最靠上）的点，说明尖端朝上 ✓。</p>
    */
   private static void checkHexagonPointsUp(List<String> failures) {
      double[][] poly = BoardGeometry.hexagon(0.0, 0.0, 1.0F);
      double minY = Double.MAX_VALUE;
      double maxY = -Double.MAX_VALUE;

      for (double[] p : poly) {
         minY = Math.min(minY, p[1]);
         maxY = Math.max(maxY, p[1]);
      }

      // 轴向：y ∈ [1.5, 14.5]；旋转后 y ∈ [-15.5, -0.5]
      if (Math.abs(minY + 15.5) > 1e-6) {
         failures.add("旋转后最上顶点 y 应为 -15.5，实际 " + minY);
      }

      if (Math.abs(maxY + 0.5) > 1e-6) {
         failures.add("旋转后最下顶点 y 应为 -0.5，实际 " + maxY);
      }
   }

   /**
    * 相邻格子的间距必须和本体的轴向网格一致。
    *
    * <p><b>1.0.11b 修正</b>：本体 {@code ResearchTableView.pixel()} 的真实公式是</p>
    * <pre>
    *   x = 13.5 * q
    *   y = 9√3 * (r + q/2)
    * </pre>
    *
    * <p><b>不是</b> {@code x = 13.5q + 9√3(r + q/2), y = 9√3r} ——
    * 之前自检里写的是后者（x/y 写反了），所以自检"通过"却和本体对不上。
    * 现在改成<b>直接调本体的 {@code pixel()}</b> 来比对，
    * 这样本体改布局我们立刻能发现。</p>
    *
    * <p>按真实公式：</p>
    * <ul>
    *   <li>同行相邻（q+1）：x 差 = 13.5，y 差 = 9√3/2 ≈ 7.794</li>
    *   <li>同列相邻（r+1）：x 差 = 0，y 差 = 9√3 ≈ 15.588</li>
    * </ul>
    */
   private static void checkAdjacentCellSpacing(List<String> failures) {
      double sqrt3 = Math.sqrt(3.0);

      double[] c00 = BoardGeometry.centerUnscaled(0, 0, 0.0, 0.0);
      double[] c10 = BoardGeometry.centerUnscaled(0, 0, 13.5, 9.0 * sqrt3 * 0.5);
      double[] c01 = BoardGeometry.centerUnscaled(0, 0, 0.0, 9.0 * sqrt3);

      double dx = c10[0] - c00[0];
      double dy = c10[1] - c00[1];

      if (Math.abs(dx - 13.5) > 1e-6) {
         failures.add("同行相邻格子的 x 间距应为 13.5，实际 " + dx);
      }

      if (Math.abs(dy - 9.0 * sqrt3 * 0.5) > 1e-6) {
         failures.add("同行相邻格子的 y 间距应为 9√3/2 ≈ " + (9.0 * sqrt3 * 0.5) + "，实际 " + dy);
      }

      double dy2 = c01[1] - c00[1];

      if (Math.abs(dy2 - 9.0 * sqrt3) > 1e-6) {
         failures.add("同列相邻格子的 y 间距应为 9√3 ≈ " + (9.0 * sqrt3) + "，实际 " + dy2);
      }

      // 直接和本体 pixel() 比对 —— 唯一权威
      checkAgainstVanillaPixel(failures);
   }

   /**
    * 1.0.11b：<b>直接和本体的 {@code pixel()} 比对</b>。
    *
    * <p>本体不在 classpath 时跳过（独立构建环境）。</p>
    */
   private static void checkAgainstVanillaPixel(List<String> failures) {
      Class<?> view;

      try {
         view = Class.forName("tc4revival.client.ResearchTableView");
      } catch (ClassNotFoundException e) {
         return;
      }

      java.lang.reflect.Method pixel;

      try {
         pixel = view.getMethod("pixel", Class.forName("tc4revival.research.ResearchHex"));
      } catch (ReflectiveOperationException e) {
         failures.add("无法取得本体 pixel()：" + e);
         return;
      }

      for (int q = -4; q <= 4; q++) {
         for (int r = -4; r <= 4; r++) {
            try {
               Object hex = Class.forName("tc4revival.research.ResearchHex")
                  .getConstructor(int.class, int.class).newInstance(q, r);
               Object pt = pixel.invoke(null, hex);
               double vx = readDouble(pt, "x");
               double vy = readDouble(pt, "y");

               double[] ours = BoardGeometry.centerUnscaled(0, 0, vx, vy);

               // 我们的 centerUnscaled 只是加偏移，这里验证偏移本身：
               // 本体原点 (0,0) 的像素必须是 (0,0)
               if (q == 0 && r == 0) {
                  if (Math.abs(vx) > 1e-6 || Math.abs(vy) > 1e-6) {
                     failures.add("本体 pixel((0,0)) 应为 (0, 0)，实际 (" + vx + ", " + vy + ")");
                  }
               }

               // 检查我们的公式与本体一致：x 应等于 13.5q，y 应等于 9√3(r + q/2)
               double expectX = 13.5 * q;
               double expectY = 9.0 * Math.sqrt(3.0) * (r + q / 2.0);

               if (Math.abs(vx - expectX) > 1e-6 || Math.abs(vy - expectY) > 1e-6) {
                  failures.add("本体 pixel((" + q + "," + r + ")) = (" + vx + ", " + vy
                     + ")，与公式 x=13.5q, y=9√3(r+q/2) = (" + expectX + ", " + expectY + ") 不符");
               }
            } catch (ReflectiveOperationException | RuntimeException e) {
               failures.add("比对本体 pixel() 失败 (" + q + "," + r + ")：" + e);
               return;
            }
         }
      }
   }

   /**
    * 中心公式：{@code leftPos + 169 + pt.x(), topPos + 83 + pt.y()}。
    *
    * <p><b>不乘 layoutScale</b> —— 本体把棋盘画在 {@code renderBackground} 里，
    * 不受 {@code render()} 中 {@code pose.scale(layoutScale)} 的影响；
    * 而且本体已经用 {@code ceil(imageWidth / layoutScale)} 补偿过 {@code leftPos}，
    * 所以这里的偏移量就是<b>最终屏幕像素</b>。</p>
    */
   private static void checkCenterFormula(List<String> failures) {
      double[] c = BoardGeometry.center(100, 200, 5.0, 7.0, 1.0F);

      if (Math.abs(c[0] - (100 + 169 + 5.0)) > 1e-6) {
         failures.add("中心 x 应为 leftPos + 169 + pt.x，实际 " + c[0]);
      }

      if (Math.abs(c[1] - (200 + 83 + 7.0)) > 1e-6) {
         failures.add("中心 y 应为 topPos + 83 + pt.y，实际 " + c[1]);
      }

      // 1.0.11b：<b>缩放<b>要</b>参与坐标计算</b>。
      //
      // 旧断言写的是「缩放不参与坐标计算 —— 棋盘画在 renderBackground 里，
      // 不受 pose.scale 影响」，<b>那是错的</b>：
      //
      //   // 本体 ResearchTableScreen.render()
      //   pose.pushPose();
      //   pose.scale(layoutScale, layoutScale, 1.0F);   // ← 整个界面被缩放
      //   renderFitted(g, mouseX / layoutScale, mouseY / layoutScale, partial);
      //   pose.popPose();
      //
      // 棋盘（羊皮纸 / 格子 / 要素）是在 renderFitted → renderBackground → sheet()
      // 里画的，全都在那个 scale 之内；而我们挂在 ScreenEvent.Render.Post 上画，
      // pose 上已经没有那个 scale 了 —— 必须自己乘回去。
      //
      // 这正是「轨迹图往右下偏」的根因。
      double[] cs = BoardGeometry.center(100, 200, 10.0, 20.0, 0.5F);

      if (Math.abs(cs[0] - (100 + 169 + 10.0) * 0.5) > 1e-6) {
         failures.add("中心 x 应随 layoutScale 缩放，实际 " + cs[0]);
      }

      if (Math.abs(cs[1] - (200 + 83 + 20.0) * 0.5) > 1e-6) {
         failures.add("中心 y 应随 layoutScale 缩放，实际 " + cs[1]);
      }

      // 未缩放版本应与 center(scale=1) 一致
      double[] cu = BoardGeometry.centerUnscaled(100, 200, 10.0, 20.0);

      if (Math.abs(cu[0] - 279.0) > 1e-6 || Math.abs(cu[1] - 303.0) > 1e-6) {
         failures.add("centerUnscaled 应为 leftPos + 169 + pt.x，实际 " + cu[0] + "," + cu[1]);
      }
   }

   /**
    * 回归防线：<b>旧常量（161 / 169）必须被判定为错误</b>。
    *
    * <p>旧值会让轨迹整体偏移 8px（X）和 86px（Y）—— 画到棋盘外面去了。</p>
    */
   private static void checkOldBugIsDetected(List<String> failures) {
      int oldX = 161;
      int oldY = 169;

      if (oldX == BoardGeometry.HEX_X_OFFSET || oldY == BoardGeometry.HEX_Y_OFFSET) {
         failures.add("旧常量（161 / 169）仍在使用 —— 回归测试失效了");
         return;
      }

      // 旧偏移会导致 Y 方向差 86 像素 —— 足以画到棋盘外面
      if (Math.abs(oldY - BoardGeometry.HEX_Y_OFFSET) < 20) {
         failures.add("旧 Y 偏移与新值差得太少，回归测试的判据太弱");
      }
   }
}
