package com.github.tc4auto.client;

import java.util.List;

/**
 * 1.0.11：<b>客户端侧的研究门禁状态</b>。
 *
 * <p><b>权威在服务端</b>：真正按下 V 时，服务端会用
 * {@code ResearchGate.isUnlocked} 重新判定一次。这里的状态只用来
 * <b>决定 UI 怎么画</b>：</p>
 * <ul>
 *   <li>未解锁 → 研究台上<b>不显示</b>「求解模式」浮层按钮；</li>
 *   <li>已解锁 → 正常显示。</li>
 * </ul>
 *
 * <p><b>初始值的选择</b>：默认按<b>未解锁</b>处理。
 * 理由 —— 门禁的意义就是「没研究出来之前不该让你看到这个功能」。
 * 若默认放行，玩家在服务端还没把状态同步过来的那一小会儿
 * （刚进游戏、刚换维度）就能看到按钮，属于门禁漏防；
 * 反过来默认拦截只是「按钮晚几十毫秒出现」，无实质影响。</p>
 *
 * <p>注意：服务端在<b>每次加入世界</b>与<b>研究进度变化</b>时都会重发这个包，
 * 所以状态不会长期停留在初始值。</p>
 */
public final class GateState {
   private static volatile boolean unlocked = false;
   private static volatile boolean gateConfigured = true;
   private static volatile String[] missingKeys = new String[0];

   private GateState() {
   }

   /**
    * 服务端同步过来的状态。
    *
    * @param unlocked 玩家是否已解锁
    * @param gateConfigured 是否真的设了门禁（{@code false} = 配置里清单为空，放行）
    * @param missing 还差哪些条目
    */
   public static void set(boolean unlocked, boolean gateConfigured, String[] missing) {
      GateState.unlocked = unlocked;
      GateState.gateConfigured = gateConfigured;
      GateState.missingKeys = missing == null ? new String[0] : missing.clone();
   }

   /** 玩家是否已解锁（UI 用）。 */
   public static boolean unlocked() {
      return GateState.unlocked;
   }

   /** 是否真的设了门禁。 */
   public static boolean gateConfigured() {
      return GateState.gateConfigured;
   }

   /** 还差哪些条目（用于提示）。 */
   public static List<String> missing() {
      return List.of(GateState.missingKeys);
   }

   /**
    * 客户端能不能显示「求解模式」按钮。
    *
    * <p>没设门禁（清单为空）时当然显示 —— 那等于没有门禁。</p>
    */
   public static boolean canShowModeButton() {
      return !GateState.gateConfigured || GateState.unlocked;
   }

   /** 断开连接 / 重置时清空（回到"未解锁"的保守初始态）。 */
   public static void reset() {
      GateState.unlocked = false;
      GateState.gateConfigured = true;
      GateState.missingKeys = new String[0];
   }
}
