package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11b：<b>轨迹可视化开关</b>的自检。
 *
 * <p>玩家要求：</p>
 * <ul>
 *   <li><b>H</b> —— 开关整个棋盘视觉效果（格子高亮 / 连线 / 步号）；</li>
 *   <li><b>Shift+H</b> —— 开关 hex 坐标标注。</li>
 * </ul>
 *
 * <p><b>这块为什么要有自检</b>：两个开关都是「按一下翻转」，
 * 看起来简单，但很容易写坏 —— 而且<b>写坏了不会报错，只是没反应</b>：</p>
 * <ul>
 *   <li>Shift+H 连带把总开关也关了 → 玩家按 Shift+H 想看坐标，
 *       结果整个轨迹图都没了；</li>
 *   <li>总开关关掉时把 hex 设置重置 → 玩家重新打开总开关，
 *       发现之前开的 hex 又没了；</li>
 *   <li>两个开关用同一个变量 → 按哪个都一样。</li>
 * </ul>
 *
 * <p>渲染本身需要 Minecraft 运行时，但<b>开关状态机</b>是纯逻辑 ——
 * 抽到 {@link TraceVisualToggle} 后就能直接测。</p>
 */
public final class TraceVisualCheck {
   private TraceVisualCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[TraceVisualCheck] PASS - all checks green");
      } else {
         System.out.println("[TraceVisualCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkDefaultState(failures);
      checkHTogglesBoardOnly(failures);
      checkShiftHTogglesHexOnly(failures);
      checkHexSettingSurvivesBoardOff(failures);
      checkHexNotVisibleWhenBoardOff(failures);
      checkIndependentToggles(failures);
      checkPanelHiddenWithBoard(failures);

      return failures;
   }

   /**
    * 默认状态：<b>棋盘图开</b>（这是功能的核心表现，一上来就什么都不画
    * 会让人以为功能坏了）、<b>hex 标注关</b>（它只是调试辅助）。
    */
   private static void checkDefaultState(List<String> failures) {
      TraceVisualToggle.reset();

      if (!TraceVisualToggle.boardVisualsEnabled()) {
         failures.add("默认应开启棋盘视觉效果");
      }

      if (TraceVisualToggle.hexLabelsEnabled()) {
         failures.add("默认应关闭 hex 坐标标注");
      }
   }

   /**
    * H 只切<b>棋盘视觉</b>，不该碰 hex 标注。
    */
   private static void checkHTogglesBoardOnly(List<String> failures) {
      TraceVisualToggle.reset();

      boolean on = TraceVisualToggle.toggleBoardVisuals();

      if (on) {
         failures.add("H 第一次按下应关闭棋盘视觉效果");
      }

      if (TraceVisualToggle.hexLabelsEnabled()) {
         failures.add("H 不应改变 hex 标注的设置");
      }

      if (!TraceVisualToggle.toggleBoardVisuals()) {
         failures.add("H 第二次按下应重新开启棋盘视觉效果");
      }
   }

   /**
    * Shift+H 只切 <b>hex 标注</b>，不该碰棋盘视觉。
    *
    * <p>这一条最关键 —— 两个开关共用一个变量的话，
    * 按 Shift+H 会把整个轨迹图关掉。</p>
    */
   private static void checkShiftHTogglesHexOnly(List<String> failures) {
      TraceVisualToggle.reset();

      boolean on = TraceVisualToggle.toggleHexLabels();

      if (!on) {
         failures.add("Shift+H 第一次按下应开启 hex 坐标标注");
      }

      if (!TraceVisualToggle.boardVisualsEnabled()) {
         failures.add("Shift+H 不应关闭棋盘视觉效果");
      }

      if (TraceVisualToggle.toggleHexLabels()) {
         failures.add("Shift+H 第二次按下应关闭 hex 坐标标注");
      }

      if (!TraceVisualToggle.boardVisualsEnabled()) {
         failures.add("Shift+H 反复按都不应影响棋盘视觉效果");
      }
   }

   /**
    * 棋盘图关掉时，hex 标注的设置<b>要保留</b>。
    *
    * <p>玩家关掉视觉、摆好要素、再打开 —— 之前开的 hex 标注应该还在，
    * 而不是被重置。</p>
    */
   private static void checkHexSettingSurvivesBoardOff(List<String> failures) {
      TraceVisualToggle.reset();

      TraceVisualToggle.toggleHexLabels();
      TraceVisualToggle.toggleBoardVisuals();

      if (!TraceVisualToggle.hexLabelsEnabled()) {
         failures.add("关闭棋盘视觉时不应重置 hex 标注的设置");
      }

      // 重新打开视觉 → hex 标注应该立刻生效
      TraceVisualToggle.toggleBoardVisuals();

      if (!TraceVisualToggle.hexLabelsVisible()) {
         failures.add("重新打开棋盘视觉后，之前开启的 hex 标注应恢复显示");
      }
   }

   /**
    * 棋盘图关着时，hex 标注<b>画不出来</b>（整块都不画）。
    *
    * <p>所以「实际会不会显示」必须和「设置是不是开着」分开判断 ——
    * 否则玩家会收到「已显示 hex 坐标」却什么都没看到。</p>
    */
   private static void checkHexNotVisibleWhenBoardOff(List<String> failures) {
      TraceVisualToggle.reset();

      TraceVisualToggle.toggleHexLabels();

      if (!TraceVisualToggle.hexLabelsVisible()) {
         failures.add("棋盘视觉开着时 hex 标注应该可见");
      }

      TraceVisualToggle.toggleBoardVisuals();

      if (TraceVisualToggle.hexLabelsVisible()) {
         failures.add("棋盘视觉关着时 hex 标注不该可见");
      }
   }

   /**
    * 1.0.11b：<b>按 H 之后，控制面板必须完全消失</b>。
    *
    * <p>玩家原话：「按下 H 键之后，不应该存在这个面板的」。</p>
    *
    * <p>之前的实现是「关掉棋盘图、但留一个紧凑小条」——
    * 玩家明确否决了。这里锁死正确行为：</p>
    * <ul>
    *   <li>默认：面板可见</li>
    *   <li>按 H：棋盘图关 + <b>面板关</b></li>
    *   <li>再按 H：棋盘图开 + 面板开</li>
    * </ul>
    *
    * <p>另外验证「按 T 步进能把面板唤回来」——
    * 面板全没了的话，玩家就失去了步进入口，
    * 这个入口必须保留（{@code setPanelVisible(true)}）。</p>
    */
   private static void checkPanelHiddenWithBoard(List<String> failures) {
      TraceVisualToggle.reset();

      if (!TraceVisualToggle.panelVisible()) {
         failures.add("默认控制面板应该是可见的");
      }

      // 按 H → 棋盘图关，面板也应该关
      TraceVisualToggle.toggleBoardVisuals();

      if (TraceVisualToggle.boardVisualsEnabled()) {
         failures.add("按 H 应关闭棋盘视觉");
      }

      if (TraceVisualToggle.panelVisible()) {
         failures.add("按 H 应同时隐藏控制面板（玩家原话：不应该存在这个面板）");
      }

      // 再按 H → 都回来
      TraceVisualToggle.toggleBoardVisuals();

      if (!TraceVisualToggle.boardVisualsEnabled()) {
         failures.add("再按 H 应重新开启棋盘视觉");
      }

      if (!TraceVisualToggle.panelVisible()) {
         failures.add("再按 H 应重新显示控制面板");
      }

      // 按 T 步进 → 面板被唤回来（玩家还能继续操作）
      TraceVisualToggle.toggleBoardVisuals();
      TraceVisualToggle.setPanelVisible(true);

      if (!TraceVisualToggle.panelVisible()) {
         failures.add("步进后面板应该能被唤回来");
      }
   }

   /**
    * 两个开关互不干扰：随便怎么按，最终状态都只由各自的按键决定。
    */
   private static void checkIndependentToggles(List<String> failures) {
      TraceVisualToggle.reset();

      // H, Shift+H, H, Shift+H, H
      TraceVisualToggle.toggleBoardVisuals();
      TraceVisualToggle.toggleHexLabels();
      TraceVisualToggle.toggleBoardVisuals();
      TraceVisualToggle.toggleHexLabels();
      TraceVisualToggle.toggleBoardVisuals();

      // H 按了 3 次 → 关；Shift+H 按了 2 次 → 关
      if (TraceVisualToggle.boardVisualsEnabled()) {
         failures.add("H 按 3 次后棋盘视觉应为关闭");
      }

      if (TraceVisualToggle.hexLabelsEnabled()) {
         failures.add("Shift+H 按 2 次后 hex 标注应为关闭");
      }
   }
}
