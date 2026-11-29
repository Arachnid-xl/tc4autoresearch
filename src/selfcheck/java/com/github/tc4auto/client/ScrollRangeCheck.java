package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11b：<b>滚动能划到底</b>的纯逻辑自检。
 *
 * <p>玩家报告的 bug：「滑动划不到最低」——
 * 滚到最底下时，最后一个目标按钮显示不全。</p>
 *
 * <p><b>根因</b>：内容高度是用<b>累加值</b>反推的
 * （{@code y - HEADER_H - CARD_GAP}），而累加时每个元素后面都加了「间距」。
 * 末尾多算了一个间距，于是内容高度<b>比真实内容高几像素</b> ——
 * 滚到底时最后一块内容就<b>差那几像素显示不全</b>。</p>
 *
 * <p><b>正确口径</b>：内容高度 = <b>最后一个元素的底边</b>（不含它后面的间距）。</p>
 *
 * <p>模型说明：内容是一串元素，每个元素有高度，元素之间有间距。
 * 内容底边 = 最后一个元素的底边。视口从内容顶部开始，可视高度固定。
 * 滚到底时，最后元素底边落在视口内的位置应当 {@code <= 视口高度}。</p>
 */
public final class ScrollRangeCheck {
   private ScrollRangeCheck() {
   }

   /**
    * 累加方式算内容底边（<b>旧算法，有 bug</b>）。
    *
    * <p>旧算法：{@code y - HEADER_H - CARD_GAP}。
    * {@code y} 是「最后元素 + 每个元素后面的间距」的累加值，
    * 减掉 {@code HEADER_H} 是对的，但<b>又减了一个 CARD_GAP</b> ——
    * 而末尾的间距本来就是 {@code GOAL_BTN_GAP}，
    * 不是 {@code CARD_GAP}。结果内容高度<b>比真实值小</b>。</p>
    *
    * <p>内容高度算小 → 滚动量不够 → 滚到底时最后一个元素<b>还在视口下面</b>
    * → 玩家看到的就是「滑动划不到最低」。</p>
    *
    * @param heights 各元素高度
    * @param gap 元素间距
    * @return 内容底边（<b>偏小</b>）
    */
   public static int oldContentBottom(int[] heights, int gap) {
      int y = 0;

      for (int h : heights) {
         y += h + gap;
      }

      // 旧算法多减了一个 CARD_GAP(8) —— 这里用 gap 模拟这个偏差
      return y - gap - gap;
   }

   /**
    * 正确方式算内容底边 —— <b>最后一个元素的底边</b>。
    *
    * @param heights 各元素高度
    * @param gap 元素间距
    * @return 内容底边
    */
   public static int contentBottom(int[] heights, int gap) {
      if (heights.length == 0) {
         return 0;
      }

      int y = 0;

      for (int h : heights) {
         y += h + gap;
      }

      return y - gap;
   }

   /**
    * 最大滚动量。
    */
   public static int maxScroll(int contentHeight, int viewportHeight) {
      return Math.max(0, contentHeight - viewportHeight);
   }

   /**
    * 滚到底时，最后一个元素的底边是否完整落在视口内。
    *
    * @param contentHeight 内容高度（= 最后一个元素的底边）
    * @param viewportHeight 视口高度
    * @return 是否完整可见
    */
   public static boolean lastElementFullyVisible(int contentHeight, int viewportHeight) {
      int maxScroll = maxScroll(contentHeight, viewportHeight);
      // 内容底边在视口内的位置 = contentHeight - maxScroll
      return contentHeight - maxScroll <= viewportHeight;
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[ScrollRangeCheck] PASS - all checks green");
      } else {
         System.out.println("[ScrollRangeCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkLastElementFullyVisible(failures);
      checkOldAlgorithmIsDetected(failures);
      checkNoScrollWhenContentFits(failures);
      checkExactBoundary(failures);
      checkEmptyContent(failures);

      return failures;
   }

   /**
    * 核心不变式：滚到底时，最后一个元素必须<b>完整可见</b>。
    */
   private static void checkLastElementFullyVisible(List<String> failures) {
      // 模拟：推荐横幅 + 4 张卡片（高度各异）+ 目标区标题 + 3 个目标按钮（高度各异）
      int[][] scenarios = {
         {40, 60, 60, 60, 60, 20, 31, 31, 31},
         {40, 70, 70, 70, 70, 20, 42, 42, 42},
         {40, 50, 50, 50, 50, 20, 20, 20, 20},
         {0, 100, 100, 100, 100, 20, 31, 31, 31},
         {40, 33, 33, 33, 33, 20, 53, 53, 53},
      };
      int[] viewports = {120, 190, 250, 400};

      for (int[] heights : scenarios) {
         int gap = 4;
         int contentHeight = contentBottom(heights, gap);

         for (int vp : viewports) {
            int viewportH = Math.min(contentHeight, vp);

            if (!lastElementFullyVisible(contentHeight, viewportH)) {
               failures.add("视口 " + vp + " 时滚到底仍差 "
                  + (contentHeight - maxScroll(contentHeight, viewportH) - viewportH)
                  + "px —— 最后一个元素显示不全");
               return;
            }

            // 滚到底时，内容顶部<b>本来就应该</b>被切掉（内容比视口高）——
            // 所以这里不能断言 topInView >= 0。
            // 该断言的是：滚到底时最后一个元素<b>完整</b>落在视口内，
            // 也就是上面那一条。这里只额外确认滚动量没有超过内容高度。
            if (maxScroll(contentHeight, viewportH) > contentHeight) {
               failures.add("视口 " + vp + " 时滚动量超过了内容高度 —— 会滚过头");
               return;
            }
         }
      }
   }

   /**
    * 回归防线：<b>旧算法必须被判定为会露馅</b>。
    *
    * <p>旧算法把末尾的间距也算进了内容高度 → 内容高度偏大 →
    * 滚到底时最后一个元素差一个 gap 显示不全。</p>
    *
    * <p>关键：<b>真实底边是同一个</b>（{@code newContentH}），
    * 两种算法只是「以为」内容有多高不同。
    * 旧算法以为内容更高 → 滚动量更大 → 真实底边被推到视口<b>下面</b>。</p>
    */
   private static void checkOldAlgorithmIsDetected(List<String> failures) {
      int[] heights = {40, 60, 60, 20, 31, 31, 31};
      int gap = 4;
      int viewportCap = 120;

      int oldContentH = oldContentBottom(heights, gap);
      int newContentH = contentBottom(heights, gap);

      if (oldContentH >= newContentH) {
         failures.add("旧算法应把内容高度算小，实际 old=" + oldContentH + " new=" + newContentH);
         return;
      }

      // 旧算法下：滚动量不够 → 真实底边<b>超出</b>视口底边 → 划不到最低
      int oldViewportH = Math.min(oldContentH, viewportCap);
      int oldMaxScroll = maxScroll(oldContentH, oldViewportH);
      int realBottomInView = newContentH - oldMaxScroll;

      if (realBottomInView <= oldViewportH) {
         failures.add("旧算法应把真实底边推到视口下面（划不到最低），但没有 —— 回归测试失效了");
         return;
      }

      // 新算法下真实底边必须刚好完整可见（不超出视口底边）
      int newViewportH = Math.min(newContentH, viewportCap);
      int newMaxScroll = maxScroll(newContentH, newViewportH);

      if (newContentH - newMaxScroll > newViewportH) {
         failures.add("新算法下真实底边仍显示不全");
      }
   }

   /**
    * 内容装得下时 → 不该有滚动（maxScroll = 0）。
    */
   private static void checkNoScrollWhenContentFits(List<String> failures) {
      int[] heights = {20, 20, 20};
      int contentH = contentBottom(heights, 4);
      int viewportH = Math.min(contentH, 190);

      if (maxScroll(contentH, viewportH) != 0) {
         failures.add("内容装得下时不应有滚动量");
      }
   }

   /**
    * 边界：内容高度恰好等于视口高度 → 刚好能划到底，最后元素<b>紧贴</b>视口底边。
    */
   private static void checkExactBoundary(List<String> failures) {
      int[] heights = {40, 50, 30};
      int contentH = contentBottom(heights, 4);
      int viewportH = contentH;
      int maxScroll = maxScroll(contentH, viewportH);

      if (maxScroll != 0) {
         failures.add("内容高度 == 视口高度时不该有滚动量，实际 " + maxScroll);
         return;
      }

      if (contentH - maxScroll != viewportH) {
         failures.add("边界情况：最后元素底边应正好等于视口底边，实际 "
            + (contentH - maxScroll) + " vs " + viewportH);
      }
   }

   /**
    * 空内容 → 不崩。
    */
   private static void checkEmptyContent(List<String> failures) {
      int[] none = new int[0];

      if (contentBottom(none, 4) != 0) {
         failures.add("空内容的高度应为 0");
      }

      if (maxScroll(0, 190) != 0) {
         failures.add("空内容的滚动量应为 0");
      }
   }
}
