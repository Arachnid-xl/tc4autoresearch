package com.github.tc4auto.client;

import com.github.tc4auto.solver.SelfCheck;
import java.util.List;

/**
 * 1.0.8：客户端浮层面板几何运算的自检。
 *
 * <p>单独一个入口，是因为 {@link PanelGeometry} 刻意不依赖 Minecraft
 * （不进客户端类路径的加载链），所以可以在纯 JVM 下测。</p>
 */
public final class FloatingPanelCheck {
   private FloatingPanelCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = new java.util.ArrayList<>();

      failures.addAll(SelfCheck.run());
      checkGeometry(failures);

      if (failures.isEmpty()) {
         System.out.println("[FloatingPanelCheck] PASS — all checks green");
      } else {
         System.out.println("[FloatingPanelCheck] FAIL — " + failures.size() + " problem(s):");
         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   private static void checkGeometry(List<String> failures) {
      // ---- 拖拽阈值 ----
      // 2px 位移 = 4px² < 9px² → 还没过阈值（算点击，不算拖动）
      expect(failures, "PanelGeometry.threshold.below", false, PanelGeometry.exceededDragThreshold(2, 0));
      // 3px 位移 = 9px²，不 > 9px² → 仍未过阈值（用严格大于）
      expect(failures, "PanelGeometry.threshold.exact", false, PanelGeometry.exceededDragThreshold(3, 0));
      // 4px 位移 = 16px² > 9px² → 过阈值
      expect(failures, "PanelGeometry.threshold.above", true, PanelGeometry.exceededDragThreshold(4, 0));
      // 对角方向同理
      expect(failures, "PanelGeometry.threshold.diagonal", true, PanelGeometry.exceededDragThreshold(3, 3));

      // ---- 位置夹取 ----
      // 屏幕 400 宽，面板 100 宽 → x 最大 300
      expect(failures, "PanelGeometry.clamp.inside", 50, PanelGeometry.clampToScreen(50, 100, 400));
      expect(failures, "PanelGeometry.clamp.right", 300, PanelGeometry.clampToScreen(999, 100, 400));
      expect(failures, "PanelGeometry.clamp.left", 0, PanelGeometry.clampToScreen(-50, 100, 400));
      // 面板比屏幕还宽 → max 变 0，位置只能是 0（至少露出一条）
      expect(failures, "PanelGeometry.clamp.tooWide", 0, PanelGeometry.clampToScreen(50, 500, 400));

      // ---- 命中测试 ----
      expect(failures, "PanelGeometry.hit.inside", true, PanelGeometry.hitTest(10, 10, 100, 50, 50, 30));
      // 右边界：x + w 是开区间
      expect(failures, "PanelGeometry.hit.rightEdge", false, PanelGeometry.hitTest(10, 10, 100, 50, 110, 30));
      expect(failures, "PanelGeometry.hit.outside", false, PanelGeometry.hitTest(10, 10, 100, 50, 5, 30));
      // 尺寸为 0 → 永远不命中（还没渲染出来时不该吃掉点击）
      expect(failures, "PanelGeometry.hit.zeroSize", false, PanelGeometry.hitTest(10, 10, 0, 0, 10, 10));

      // ---- 拖动位置计算 ----
      // 面板在 (100, 100)，鼠标按在 (110, 110)（偏移 10,10），现在鼠标在 (150, 130)
      // → 面板应移动到 (140, 120)
      int[] pos = PanelGeometry.draggedPosition(150, 130, 10, 10, 100, 50, 400, 300);
      expect(failures, "PanelGeometry.drag.x", 140, pos[0]);
      expect(failures, "PanelGeometry.drag.y", 120, pos[1]);

      // 拖到屏幕外 → 被夹回边界
      int[] out = PanelGeometry.draggedPosition(9999, 9999, 10, 10, 100, 50, 400, 300);
      expect(failures, "PanelGeometry.drag.clampX", 300, out[0]);
      expect(failures, "PanelGeometry.drag.clampY", 250, out[1]);

      // 拖到屏幕外左上 → 夹到 0
      int[] neg = PanelGeometry.draggedPosition(-9999, -9999, 10, 10, 100, 50, 400, 300);
      expect(failures, "PanelGeometry.drag.clampNegX", 0, neg[0]);
      expect(failures, "PanelGeometry.drag.clampNegY", 0, neg[1]);
   }

   private static <T> void expect(List<String> failures, String name, T expected, T actual) {
      if (!java.util.Objects.equals(expected, actual)) {
         failures.add(name + ": 期望 " + expected + "，实际 " + actual);
      }
   }
}
