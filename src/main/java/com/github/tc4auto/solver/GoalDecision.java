package com.github.tc4auto.solver;

import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.solver.domain.HexCoord;
import java.util.Map;

/**
 * 1.0.11 新增：<b>解算目标的取舍判定</b>（功能 D 的纯逻辑部分）。
 *
 * <p>这个类<b>不含任何 Minecraft 依赖</b>，可以单独跑自检。
 * 它回答一个问题：</p>
 *
 * <blockquote>手上有一个 incumbent（当前最好的解），
 * 新来了一个候选解 —— 要不要把 incumbent 换掉？</blockquote>
 *
 * <p><b>为什么要单独抽出来</b>：取舍规则散落在 {@link ModeRunner} 的
 * 四五个阶段里（阶段 A / B / C / D 各写了一遍「更省才换」）。
 * 每写一遍就有一个可能写错的可能，而且四个档位的行为会不一致。
 * 抽到这里之后：</p>
 * <ul>
 *   <li>规则只有<b>一份</b>；</li>
 *   <li>可以离线自检（不需要开游戏）；</li>
 *   <li>加新目标只改这个类，不动 {@link ModeRunner} 的阶段结构。</li>
 * </ul>
 *
 * <p><b>核心规则</b>：</p>
 * <ul>
 *   <li>候选解<b>不成功</b> → 永远不换（失败解没有任何价值）。</li>
 *   <li>候选解<b>不连通</b> → 不换（交到玩家手里只会「解不开」）。</li>
 *   <li>没有 incumbent → 直接收下。</li>
 *   <li>有 incumbent → 按目标决定。</li>
 * </ul>
 *
 * <table border="1">
 *   <caption>各目标下的取舍行为</caption>
 *   <tr><th>目标</th><th>成本权重</th><th>行为</th></tr>
 *   <tr><td>CONNECTIVITY 连通优先</td><td>无</td>
 *       <td>只要连通就换（哪怕耗料更多）</td></tr>
 *   <tr><td>BALANCED 平衡</td><td>有</td>
 *       <td>更省才换</td></tr>
 *   <tr><td>ECONOMY 省料优先</td><td>有</td>
 *       <td>更省才换（严格）</td></tr>
 * </table>
 *
 * <p><b>三条贯穿所有目标的硬规则</b>（先于目标判定生效）：</p>
 * <ul>
 *   <li>候选解<b>失败</b> → 永远不换；</li>
 *   <li>候选解<b>不连通</b> → 永远不换；</li>
 *   <li>incumbent <b>自己就不连通</b>（或失败）→ 只要候选解连通就换 ——
 *       一个「解不开的摆法」在任何目标下都不该被留着。</li>
 * </ul>
 */
public final class GoalDecision {
   private GoalDecision() {
   }

   /**
    * 候选解的静态特征。
    *
    * <p>刻意只放<b>判定需要的三件事</b>：成功与否、连通与否、成本高低。
    * 放多了会让这个类跟求解器实现耦合，失去「可离线自检」的价值。</p>
    */
   public record Candidate(boolean success, boolean connected, long cost) {
      public static Candidate failed() {
         return new Candidate(false, false, Long.MAX_VALUE);
      }

      public static Candidate of(boolean success, boolean connected, long cost) {
         return new Candidate(success, connected, cost);
      }
   }

   /**
    * 候选解 vs incumbent，应该换 incumbent 吗？
    *
    * @param goal      当前目标
    * @param incumbent 现有解的特征；null 表示还没有解
    * @param candidate 候选解的特征
    * @return true = 应当用候选解替换 incumbent
    */
   public static boolean shouldReplace(SolveGoal goal, Candidate incumbent, Candidate candidate) {
      if (candidate == null || !candidate.success()) {
         // 失败的解永远没有价值 —— 哪怕 incumbent 也失败。
         return false;
      }

      if (incumbent == null) {
         return true;
      }

      if (!candidate.connected()) {
         // 不连通的摆法交到玩家手里只会「解不开」。
         return false;
      }

      if (!goal.weightsCost()) {
         // 连通优先：成本不参与取舍 —— 只要候选解连通就换。
         //
         // 注意这里必须是无条件 true：incumbent 可能自身不连通
         // （或来自一个失败的中间结果），此时一个连通的新解当然要替换它。
         // 之前写成 `incumbent.connected() || !incumbent.success()`
         // 会在「incumbent 成功但不连通」时拒绝替换 —— 那时候交给玩家的
         // 是一个解不开的摆法，比旧解还糟。
         return true;
      }

      // BALANCED / ECONOMY：更省才换。
      // 用 <= 允许「同成本时换」—— 同成本时后到的新解通常经过了更多优化阶段。
      //
      // 但 incumbent 自身不连通时必须无条件替换：
      // 「不连通但省料」不是好解 —— 玩家拿到手解不开，比多花几个要素更糟。
      if (!incumbent.connected() || !incumbent.success()) {
         return true;
      }

      return candidate.cost() <= incumbent.cost();
   }

   /**
    * 1.0.11：把「成本」从 placements 里算出来。
    *
    * <p>成本 = <b>放置的要素总数</b>。这是墨水消耗的主要来源
    * （合成步数另算，因为它由要素数决定）。</p>
    *
    * @param placements 求解结果：坐标 → 要素 tag
    * @return 要素总数；placements 为空时返回 0
    */
   public static long costOf(Map<HexCoord, String> placements) {
      return placements == null ? 0L : (long) placements.size();
   }
}
