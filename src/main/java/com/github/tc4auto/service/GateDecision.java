package com.github.tc4auto.service;

import java.util.List;
import java.util.Set;

/**
 * 1.0.11：研究门禁的<b>判据</b>（纯逻辑，不依赖 Minecraft）。
 *
 * <p>把「玩家能不能用模组」从 {@link ResearchGate} 里抽出来，
 * 是为了能脱离游戏运行时做真值表测试。这个判据写错的代价很高：</p>
 * <ul>
 *   <li>放行太宽 → 门禁形同虚设，整个设计白做；</li>
 *   <li>放行太严 → 玩家研究完了还是被拦（最糟：看起来像 bug）。</li>
 * </ul>
 *
 * <p><b>状态模型</b>：只需要「玩家已完成的研究 key 集合」和「门禁要求的 key 清单」。</p>
 *
 * <p><b>判据</b>：</p>
 * <ol>
 *   <li>门禁清单为空 → 按配置决定（默认放行）；</li>
 *   <li>清单里<b>任意一条</b>已完成 → 放行（"任一满足"语义）；</li>
 *   <li>全部都没完成 → 拦截。</li>
 * </ol>
 */
public final class GateDecision {
   /**
    * 当前状态快照。
    *
    * @param done 玩家已完成的研究 key 集合
    */
   public record State(Set<String> done) {
      public State {
         done = done == null ? Set.of() : Set.copyOf(done);
      }
   }

   private GateDecision() {
   }

   /**
    * 玩家是否已解锁。
    *
    * @param state 玩家已完成的研究集合
    * @param required 门禁要求的 key 清单（"任一满足即解锁"）
    * @param allowWhenEmpty 清单为空时是否放行
    */
   public static boolean unlocked(State state, List<String> required, boolean allowWhenEmpty) {
      if (required == null || required.isEmpty()) {
         return allowWhenEmpty;
      }

      Set<String> done = state == null ? Set.of() : state.done();

      for (String key : required) {
         if (key != null && !key.trim().isEmpty() && done.contains(key.trim())) {
            return true;
         }
      }

      return false;
   }

   /**
    * 玩家<b>还差</b>哪些条目（用于提示）。
    *
    * @return 空列表 = 已解锁（或不设门禁）
    */
   public static List<String> missing(State state, List<String> required) {
      if (required == null || required.isEmpty()) {
         return List.of();
      }

      Set<String> done = state == null ? Set.of() : state.done();
      java.util.List<String> out = new java.util.ArrayList<>();

      for (String key : required) {
         if (key != null && !key.trim().isEmpty() && !done.contains(key.trim())) {
            out.add(key.trim());
         }
      }

      return List.copyOf(out);
   }
}
