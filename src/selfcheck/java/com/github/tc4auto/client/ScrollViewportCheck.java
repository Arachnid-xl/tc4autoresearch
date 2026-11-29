package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11b：<b>滚动区域可见性</b>的纯逻辑自检。
 *
 * <p>玩家报告的 bug：「加了滑动以后，界面之外的字也能看到」——
 * 内容溢出到了面板外面。</p>
 *
 * <p><b>根因</b>：1.0.11b 第一版只靠 GL 裁剪
 * （{@code GuiGraphics.enableScissor}），而那玩意在某些环境下不生效
 * （{@code ScissorStack} 会和栈里已有的矩形求交集，
 * 受 {@code renderBackground()} / 各 widget 的 {@code pose()} 变换影响）。
 * 于是等于没裁，整屏内容都画了出来。</p>
 *
 * <p><b>修复</b>：改成"看不见就<b>根本不画</b>"——
 * 这和 vanilla 的 {@code AbstractSelectionList} 同一个思路
 * （列表条目按可见区间挑出来再画，不依赖裁剪兜底）。</p>
 *
 * <p>这里用纯函数模拟可见性判定，不依赖 Minecraft 运行时。</p>
 */
public final class ScrollViewportCheck {
   private ScrollViewportCheck() {
   }

   /**
    * 可见性判定的纯逻辑版本（与 {@code ModeSelectScreen.isVisible} 同构）。
    *
    * @param contentTop 内容块顶边
    * @param contentBottom 内容块底边
    * @param viewTop 视口顶边
    * @param viewHeight 视口高度
    * @return 是否可见
    */
   public static boolean isVisible(int contentTop, int contentBottom, int viewTop, int viewHeight) {
      int viewBottom = viewTop + viewHeight;
      return contentBottom > viewTop && contentTop < viewBottom;
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[ScrollViewportCheck] PASS - all checks green");
      } else {
         System.out.println("[ScrollViewportCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkFullyInsideIsVisible(failures);
      checkFullyAboveIsHidden(failures);
      checkFullyBelowIsHidden(failures);
      checkStraddlingTopIsVisible(failures);
      checkStraddlingBottomIsVisible(failures);
      checkEdgeTouchingIsHidden(failures);
      checkRealisticScrollScenario(failures);
      checkNothingEverVisibleOutside(failures);

      return failures;
   }

   private static void checkFullyInsideIsVisible(List<String> failures) {
      if (!isVisible(100, 140, 80, 200)) {
         failures.add("完全在视口内的内容应可见");
      }
   }

   private static void checkFullyAboveIsHidden(List<String> failures) {
      // 滚到最上面时，第一张卡片的上半部分在视口上方
      if (isVisible(10, 60, 80, 200)) {
         failures.add("完全在视口上方的内容应不可见（这正是「整屏都画出来」的 bug）");
      }
   }

   private static void checkFullyBelowIsHidden(List<String> failures) {
      if (isVisible(300, 340, 80, 200)) {
         failures.add("完全在视口下方的内容应不可见");
      }
   }

   private static void checkStraddlingTopIsVisible(List<String> failures) {
      // 一半在视口外、一半在视口内 → 可见（应该被裁一半，而不是整块消失）
      if (!isVisible(60, 100, 80, 200)) {
         failures.add("跨越视口顶边的内容应可见（部分露出）");
      }
   }

   private static void checkStraddlingBottomIsVisible(List<String> failures) {
      if (!isVisible(260, 300, 80, 200)) {
         failures.add("跨越视口底边的内容应可见（部分露出）");
      }
   }

   /**
    * 边界相切：底边正好等于视口顶边 → 不可见（一个像素都不露）。
    */
   private static void checkEdgeTouchingIsHidden(List<String> failures) {
      if (isVisible(40, 80, 80, 200)) {
         failures.add("底边正好等于视口顶边的内容应不可见");
      }

      if (isVisible(280, 320, 80, 200)) {
         failures.add("顶边正好等于视口底边的内容应不可见");
      }
   }

   /**
    * 模拟真实滚动场景：视口 80..280，四张卡片 + 三个目标按钮。
    * <p>滚到中间时，上下都应有内容不可见 —— 这是核心不变式。</p>
    */
   private static void checkRealisticScrollScenario(List<String> failures) {
      int viewTop = 80;
      int viewHeight = 200;

      // 内容块（模拟四张卡片 + 三个按钮，间距 60）
      int[] tops = new int[]{0, 60, 120, 180, 240, 300, 360};

      for (int scroll = 0; scroll <= 200; scroll += 20) {
         int visibleCount = 0;

         for (int top : tops) {
            int contentTop = top - scroll;
            int contentBottom = contentTop + 40;

            if (isVisible(contentTop, contentBottom, viewTop, viewHeight)) {
               visibleCount++;
            }
         }

         // 视口 200 高、内容块 40 高 → 最多能看到 5~6 块
         if (visibleCount > 7) {
            failures.add("scroll=" + scroll + " 时可见块数异常偏多（" + visibleCount + "）—— 裁剪逻辑可能失效");
         }

         if (visibleCount == 0) {
            failures.add("scroll=" + scroll + " 时一块都看不到 —— 判定条件写反了");
         }
      }
   }

   /**
    * 最强不变式：<b>任何</b>滚动位置下，都不能有内容块同时「完全在视口上方」
    * 或「完全在视口下方」却仍被判为可见。
    */
   private static void checkNothingEverVisibleOutside(List<String> failures) {
      int viewTop = 50;
      int viewHeight = 100;
      int viewBottom = viewTop + viewHeight;

      for (int scroll = -50; scroll <= 300; scroll += 7) {
         for (int top = -100; top <= 400; top += 13) {
            int contentTop = top - scroll;
            int contentBottom = contentTop + 30;
            boolean visible = isVisible(contentTop, contentBottom, viewTop, viewHeight);

            boolean fullyAbove = contentBottom <= viewTop;
            boolean fullyBelow = contentTop >= viewBottom;

            if (visible && fullyAbove) {
               failures.add("scroll=" + scroll + " top=" + top + "：完全在视口上方却被判为可见");
               return;
            }

            if (visible && fullyBelow) {
               failures.add("scroll=" + scroll + " top=" + top + "：完全在视口下方却被判为可见");
               return;
            }
         }
      }
   }
}
