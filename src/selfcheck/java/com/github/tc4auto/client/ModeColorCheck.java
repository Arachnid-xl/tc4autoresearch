package com.github.tc4auto.client;

import com.github.tc4auto.config.SolveMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.10：档位主题色与悬停高亮的自检。
 *
 * <p><b>为什么要有这个</b>：「解算模式」选择屏里，鼠标悬停到某个档位时，
 * 高亮应该显示<b>该档位自己的主题色</b>（FLASH 蓝 / PRO 橙 / ULTRA 青 / MAX 紫），
 * 而不是所有档位一律用按钮调色板的通用紫色。</p>
 *
 * <p>这个需求<b>曾经实现过又丢了</b> —— 2026-10-17 首次做在
 * {@code PreviewScreen} 上，但 1.0.7 视觉重构把那个 Screen 整个换成
 * {@code ModeSelectScreen}，改动没被带过来。于是「重构时丢掉 UI 细节」
 * 这类问题需要一个<b>可执行的断言</b>来兜住，而不是靠记忆。</p>
 *
 * <p>纯逻辑检查，不需要 Minecraft 运行时。</p>
 */
public final class ModeColorCheck {
   private ModeColorCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[ModeColorCheck] PASS - all checks green");
      } else {
         System.out.println("[ModeColorCheck] FAIL - " + failures.size() + " problem(s):");
         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkEveryModeHasDistinctColor(failures);
      checkNoModeUsesLegacyVioletHover(failures);
      checkThemeColorsAreOpaque(failures);

      return failures;
   }

   // ===== 1. 每个档位都必须有自己的主题色 =====

   private static void checkEveryModeHasDistinctColor(List<String> failures) {
      for (SolveMode mode : SolveMode.values()) {
         int c = ModeColors.of(mode);

         if (c == 0) {
            failures.add("档位 " + mode.id() + " 的主题色是 0（纯黑透明）");
            continue;
         }

         // 全透明 = 没配色
         if (ModernShapes.alphaOf(c) == 0) {
            failures.add("档位 " + mode.id() + " 的主题色 alpha=0（完全不可见）");
         }
      }

      // 四个档位必须两两不同 —— 否则「按主题色高亮」就失去意义了
      SolveMode[] modes = SolveMode.values();

      for (int i = 0; i < modes.length; i++) {
         for (int j = i + 1; j < modes.length; j++) {
            if (ModeColors.of(modes[i]) == ModeColors.of(modes[j])) {
               failures.add(
                  "档位 " + modes[i].id() + " 与 " + modes[j].id() + " 主题色相同（" + ModeColors.of(modes[i])
                     + "）—— 悬停高亮会分不清是哪个档位"
               );
            }
         }
      }
   }

   // ===== 2. 悬停高亮不许再回退到通用紫色 =====
   //
   // 回归测试：曾经的 bug 是所有档位悬停都是 BTN_HOVER（深紫），
   // 与档位主题色对不上。这里直接断言通用紫色没被当成主题色用。

   private static void checkNoModeUsesLegacyVioletHover(List<String> failures) {
      int legacyHover = ModernPalette.BTN_HOVER;
      int legacyEdgeHover = ModernPalette.BTN_EDGE_HOVER;

      for (SolveMode mode : SolveMode.values()) {
         int accent = ModeColors.of(mode);

         if (accent == legacyHover) {
            failures.add(
               "档位 " + mode.id() + " 的主题色等于通用悬停色 BTN_HOVER（" + legacyHover
                  + "）—— 悬停时看不出是主题色"
            );
         }

         if (accent == legacyEdgeHover) {
            failures.add(
               "档位 " + mode.id() + " 的主题色等于通用悬停描边 BTN_EDGE_HOVER（" + legacyEdgeHover
                  + "）—— 悬停时看不出是主题色"
            );
         }
      }
   }

   // ===== 3. 主题色必须不透明 =====
   //
   // 主题色被拿去做「满色描边」，如果它本身半透明，描边就会发灰。

   private static void checkThemeColorsAreOpaque(List<String> failures) {
      for (SolveMode mode : SolveMode.values()) {
         int accent = ModeColors.of(mode);
         int alpha = ModernShapes.alphaOf(accent);

         if (alpha != 255) {
            failures.add(
               "档位 " + mode.id() + " 的主题色 alpha=" + alpha + "（应为 255）"
                  + " —— 满色描边会发灰"
            );
         }
      }
   }
}
