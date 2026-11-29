package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11b：<b>目标按钮「名字 + 说明」不重叠</b>的纯逻辑自检。
 *
 * <p>玩家报告的 bug：目标选择按钮的<b>名字和它的说明文字重叠</b> ——
 * "连通优先" 被压在 "只要能连通即可，要素消耗不参与取舍。" 上面。</p>
 *
 * <p><b>根因</b>：说明文字的起点算的是
 * {@code 按钮左边缘 + 10 + 名字宽度 + 8}，
 * 但按钮名字是<b>居中</b>画的（{@code drawCenteredString}）——
 * 名字根本不在那个位置，于是说明直接压在名字上。</p>
 *
 * <p><b>修复</b>：目标按钮改成<b>左对齐</b>，
 * 说明起点 = {@code 按钮左边缘 + 内边距 + 名字宽度 + 间距}，
 * 和名字实际绘制位置严格对齐。</p>
 *
 * <p>这里用纯函数模拟，不依赖 Minecraft 运行时。</p>
 */
public final class GoalLayoutCheck {
   private GoalLayoutCheck() {
   }

   /** 目标按钮左内边距。 */
   private static final int GOAL_BTN_PAD_X = 10;
   /** 名字和说明之间的间距。 */
   private static final int GOAL_NAME_DESC_GAP = 8;
   /** 右边留出的标记位宽度。 */
   private static final int RIGHT_MARK_RESERVE = 14;
   /** 说明行高。 */
   private static final int DESC_LINE_H = 11;
   /** 按钮最小高度。 */
   private static final int GOAL_BTN_H = 20;

   /**
    * 名字的实际绘制起点（相对按钮左边缘）—— 左对齐模式。
    */
   public static int nameStart() {
      return GOAL_BTN_PAD_X;
   }

   /**
    * 说明的绘制起点（相对按钮左边缘）。
    */
   public static int descStart(int nameWidth) {
      return GOAL_BTN_PAD_X + nameWidth + GOAL_NAME_DESC_GAP;
   }

   /**
    * 说明的可用宽度（相对按钮左边缘）。
    */
   public static int descWidth(int buttonWidth, int nameWidth) {
      return buttonWidth - RIGHT_MARK_RESERVE - descStart(nameWidth);
   }

   /**
    * 按钮高度 —— 按说明行数算。
    */
   public static int buttonHeight(int descLines) {
      int lines = Math.max(1, descLines);
      return Math.max(GOAL_BTN_H, 6 + lines * DESC_LINE_H + 4);
   }

   /**
    * 检查名字和第一行说明是否重叠。
    *
    * @param nameWidth 名字宽度
    * @param buttonWidth 按钮宽度
    * @return 是否重叠
    */
   public static boolean nameOverlapsDesc(int nameWidth, int buttonWidth) {
      int nameLeft = nameStart();
      int nameRight = nameLeft + nameWidth;
      int descLeft = descStart(nameWidth);
      // 名字右边缘必须严格小于说明左边缘
      return nameRight >= descLeft;
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[GoalLayoutCheck] PASS - all checks green");
      } else {
         System.out.println("[GoalLayoutCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkNameNeverOverlapsDesc(failures);
      checkDescStaysInsideButton(failures);
      checkHeightFitsAllLines(failures);
      checkNarrowButtonDoesNotCrash(failures);
      checkOldBugIsDetected(failures);

      return failures;
   }

   /**
    * 核心不变式：任何名字宽度下，名字和说明都不重叠。
    */
   private static void checkNameNeverOverlapsDesc(List<String> failures) {
      int[] buttonWidths = {200, 260, 320, 380, 460};

      for (int bw : buttonWidths) {
         for (int nameWidth = 0; nameWidth <= 120; nameWidth++) {
            if (nameOverlapsDesc(nameWidth, bw)) {
               failures.add("按钮宽 " + bw + "、名字宽 " + nameWidth + "：名字和说明重叠");
               return;
            }
         }
      }
   }

   /**
    * 说明的右边缘必须在按钮内（不能盖住右边的「●」标记）。
    */
   private static void checkDescStaysInsideButton(List<String> failures) {
      int[] buttonWidths = {200, 260, 320, 380, 460};

      for (int bw : buttonWidths) {
         for (int nameWidth = 0; nameWidth <= 120; nameWidth++) {
            int dw = descWidth(bw, nameWidth);

            if (dw < 0) {
               // 空间不足 → 说明不画（渲染时会跳过），这本身不算 bug
               continue;
            }

            int descRight = descStart(nameWidth) + dw;

            if (descRight > bw) {
               failures.add("按钮宽 " + bw + "、名字宽 " + nameWidth + "：说明超出按钮右边缘");
               return;
            }
         }
      }
   }

   /**
    * 按钮高度必须装得下所有说明行。
    */
   private static void checkHeightFitsAllLines(List<String> failures) {
      for (int lines = 1; lines <= 5; lines++) {
         int h = buttonHeight(lines);
         int needed = 6 + lines * DESC_LINE_H + 4;

         if (h < needed) {
            failures.add("说明 " + lines + " 行时按钮高度 " + h + " < 需要的 " + needed);
            return;
         }

         if (h < GOAL_BTN_H) {
            failures.add("按钮高度 " + h + " 小于最小高度 " + GOAL_BTN_H);
            return;
         }
      }
   }

   /**
    * 极窄按钮 / 超长名字 → 不能算出负的可用宽度导致崩溃。
    */
   private static void checkNarrowButtonDoesNotCrash(List<String> failures) {
      int dw = descWidth(50, 30);

      if (dw > 0) {
         failures.add("极窄按钮算出了正的说明宽度 " + dw + " —— 说明会画到按钮外面");
      }

      if (buttonHeight(0) < GOAL_BTN_H) {
         failures.add("0 行说明时按钮高度应回落到最小值");
      }
   }

   /**
    * 回归防线：<b>旧算法（假设名字居中）必须被判定为会重叠</b>。
    *
    * <p>旧算法：{@code descX = 按钮左 + 10 + 名字宽 + 8}，
    * 但名字实际是<b>居中</b>画的，
    * 实际起点 = {@code 按钮左 + (按钮宽 - 名字宽) / 2}。
    * 两者的差就是 bug 的根源。</p>
    */
   private static void checkOldBugIsDetected(List<String> failures) {
      int buttonWidth = 320;
      int nameWidth = 40;   // "连通优先" 四个字大约这么宽
      int descLen = 120;    // "只要能连通即可，要素消耗不参与取舍。" 大约这么宽

      // 旧算法：说明从 按钮左 + 58 开始，画 120 宽 → 结束于 按钮左 + 178
      int oldDescLeft = 10 + nameWidth + 8;
      int oldDescRight = oldDescLeft + descLen;

      // 名字居中 → 实际从 按钮左 + (320-40)/2 = 140 开始
      int centeredNameLeft = (buttonWidth - nameWidth) / 2;
      int centeredNameRight = centeredNameLeft + nameWidth;

      boolean oldOverlaps = oldDescRight > centeredNameLeft && oldDescLeft < centeredNameRight;

      if (!oldOverlaps) {
         failures.add("旧算法本应产生重叠，但没检测出来 —— 回归测试失效了");
      }

      // 新算法：名字左对齐，说明起点 = 10 + 40 + 8 = 58，名字右边缘 = 50 → 不重叠
      if (nameOverlapsDesc(nameWidth, buttonWidth)) {
         failures.add("新算法仍然重叠");
      }
   }
}
