package com.github.tc4auto.client;

import com.github.tc4auto.config.SolveGoal;
import java.util.EnumMap;
import java.util.Map;

/**
 * 1.0.11 新增：解算目标的主题色。
 *
 * <p>与 {@link ModeColors}（档位配色）同一套设计语言：每个目标一个固定色，
 * 在选档界面里用色条 / 悬停高亮区分。</p>
 *
 * <p><b>配色思路</b>：</p>
 * <ul>
 *   <li><b>连通优先</b> —— 青绿。语义是「连起来」，偏冷、偏「通路」。</li>
 *   <li><b>平衡</b> —— 靛蓝。中庸、稳定。</li>
 *   <li><b>省料优先</b> —— 琥珀。语义是「省料 / 省钱」，暖色提醒代价。</li>
 * </ul>
 */
public final class GoalColors {
   /** 连通优先。 */
   public static final int CONNECTIVITY = 0xFF3AD6C8;
   /** 平衡（默认）。 */
   public static final int BALANCED = 0xFF6F8FE8;
   /** 省料优先。 */
   public static final int ECONOMY = 0xFFE8A33A;

   private static final Map<SolveGoal, Integer> BY_GOAL = new EnumMap<>(SolveGoal.class);

   private GoalColors() {
   }

   public static int of(SolveGoal goal) {
      Integer c = BY_GOAL.get(goal);
      return c == null ? BALANCED : c;
   }

   static {
      BY_GOAL.put(SolveGoal.CONNECTIVITY, CONNECTIVITY);
      BY_GOAL.put(SolveGoal.BALANCED, BALANCED);
      BY_GOAL.put(SolveGoal.ECONOMY, ECONOMY);
   }
}
