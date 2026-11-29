package com.github.tc4auto.solver;

import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.config.Tc4Config;

public final class AdaptiveBudget {
   private static final double SIZE_NORM_MAX = 600.0;
   private static final double CURVE_EXPONENT = 0.5;

   private AdaptiveBudget() {
   }

   public static long budgetMs(SolveMode mode, int anchors, int blanks, Tc4Config cfg) {
      Tc4Config.Budget b = cfg == null ? new Tc4Config.Budget() : cfg.budget;
      long base = baseMs(mode, b);
      if (!b.adaptiveBudget) {
         return base;
      }

      double scale = scale(anchors, blanks, b);
      long scaled = Math.round(base * scale);
      return Math.max(1L, Math.min(120000L, scaled));
   }

   private static long baseMs(SolveMode mode, Tc4Config.Budget b) {
      return switch (mode) {
         case FLASH -> b.flashMs;
         case PRO -> b.proMs;
         case MAX -> b.maxMs;
         case ULTRA -> b.ultraMs;
      };
   }

   public static double scale(int anchors, int blanks, Tc4Config.Budget b) {
      double size = (double)Math.max(0, anchors) * Math.max(0, blanks);
      double norm = Math.min(1.0, size / 600.0);
      double factor = Math.sqrt(norm);
      double lo = b.adaptiveScaleMin;
      double hi = b.adaptiveScaleMax;
      return lo + (hi - lo) * factor;
   }

   /**
    * 根据笔记规模推荐档位。
    *
    * <p>1.0.7：难度阈值重新标定。实测（困难合成盘，9-14 锚点）：
    * MAX 成功率只有 53%，ULTRA 是 96.7%。因此<b>中等以上规模一律推荐 ULTRA</b>，
    * 绝不推荐 MAX —— MAX 只在极小规模下才因为「够快」有优势。</p>
    */
   public static SolveMode suggestMode(int anchors, int blanks) {
      double size = (double)anchors * Math.max(1, blanks);
      if (size <= 6.0) {
         return SolveMode.FLASH;
      } else if (size <= 18.0) {
         return SolveMode.PRO;
      } else {
         // 1.0.7：之前这里返回 MAX —— 但 MAX 在大笔记上成功率极低。
         // ULTRA 现在是「成功率 + 解质量」双优的档位，应作为大笔记的默认。
         return SolveMode.ULTRA;
      }
   }
}
