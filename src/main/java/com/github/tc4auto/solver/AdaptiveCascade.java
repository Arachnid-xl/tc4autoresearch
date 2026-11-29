package com.github.tc4auto.solver;

import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.config.Tc4Config;
import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11：<b>真正的档位自适应</b>（功能 E）。
 *
 * <p><b>1.0.7 之前的「自适应」是什么</b>：只有一个<b>时间预算缩放</b> ——
 * {@link AdaptiveBudget#scale} 按笔记大小（锚点数 × 空格数）算一个系数，
 * 把档位的毫秒预算乘上去。笔记越大，给的时间越多。</p>
 *
 * <p><b>这为什么不算「自适应」</b>：它只在<b>时间</b>这一个维度上缩放，
 * <b>求解策略本身从不改变</b>。结果是：</p>
 * <ul>
 *   <li>一张极难的笔记选了 FLASH → 给再多时间也是 FLASH 的贪心，
 *       依然解不出来；</li>
 *   <li>一张极简单的笔记选了 ULTRA → 一样要跑完四阶段策略链，
 *       只是最后发现早就解出来了。</li>
 * </ul>
 *
 * <p><b>1.0.11 的做法</b>：把自适应做成<b>真正的级联</b> ——
 * 一个「档位阶梯」被拆成若干级<b>尝试</b>，从最便宜的开始，
 * <b>解出来了就停</b>，解不出来才升级到下一级：</p>
 *
 * <blockquote>
 * FLASH → PRO → MAX → ULTRA
 * </blockquote>
 *
 * <p><b>级联的三个关键设计</b>：</p>
 * <ol>
 *   <li><b>预算按级切分，不按整档</b>：每一级只拿到总预算的一个切片
 *       （默认 20% / 25% / 25% / 30%），所以「先试便宜的」不会让
 *       总体时间预算失控 —— 最坏情况还是总预算。</li>
 *   <li><b>成功即停</b>：第一级解出来就返回，<b>不会</b>再跑后面的阶段。
 *       这就是自适应省时间的地方。</li>
 *   <li><b>失败才升级</b>：只有「这级没解出来」才往下一级走。
 *       失败原因（超时 / 无解 / 要素不足）会被带上，
 *       最后一级的失败原因就是最终结论。</li>
 * </ol>
 *
 * <p><b>为什么这比「让玩家自己选档」好</b>：玩家<b>不知道</b>一张笔记
 * 该用什么档 —— 选错了要么等太久，要么直接失败。自适应把「试错」
 * 交给机器：先用便宜的档试，不行再自动升级。</p>
 *
 * <p><b>什么时候用自适应</b>：由配置项 {@code budget.adaptiveBudget} 控制
 * （默认开）。关掉之后行为和 1.0.10 完全一致（固定档位跑到底）。</p>
 */
public final class AdaptiveCascade {
   /**
    * 档位阶梯 —— 从便宜到贵。
    *
    * <p>顺序即升级顺序。MAX 排在 ULTRA 前面是有意的：
    * MAX 是「精确但脆」，ULTRA 是「稳但慢」——
    * 先试精确的（快的话能秒出最优解），不行再上稳的。</p>
    */
   private static final SolveMode[] LADDER = {SolveMode.FLASH, SolveMode.PRO, SolveMode.MAX, SolveMode.ULTRA};

   /**
    * 每一级占用的预算比例（总和 = 100%）。
    *
    * <p>第一级给得少（15%）—— 它只是「试探」，成功最好，
    * 不成功也只浪费一点点时间。</p>
    */
   private static final int[] SLICES = {15, 25, 25, 35};

   private AdaptiveCascade() {
   }

   /**
    * 级联的一级。
    *
    * @param mode     这一级用的档位
    * @param budgetMs 这一级分到的毫秒预算
    * @param seed     这一级用的随机种子
    * @param goal     解算目标
    */
   public record Level(SolveMode mode, long budgetMs, long seed, SolveGoal goal) {
   }

   /**
    * 级联的结果。
    *
    * @param result   最终结果（成功的话是最高那一级的结果）
    * @param levels   实际跑过的级数（1 = 第一级就成功了）
    * @param level    成功的级（-1 = 全部失败）
    */
   public record Outcome(SolveStrategy.Result result, int levels, int level) {
      public boolean success() {
         return this.result != null && this.result.success();
      }

      /** 这次级联一共花了几级 —— 用于统计和「自适应是否值得」的判断。 */
      public int levelsUsed() {
         return this.levels;
      }
   }

   /**
    * 计划一个级联：从玩家选的档位开始，往上（更贵）走。
    *
    * <p><b>关键</b>：玩家选的档位<b>不是</b>起点，而是<b>上限</b>。
    * 玩家选 FLASH → 只跑 FLASH（不升级）；
    * 玩家选 PRO → 跑 FLASH、PRO；
    * 玩家选 MAX → 跑 FLASH、PRO、MAX；
    * 玩家选 ULTRA → 跑全部四级。</p>
    *
    * <p><b>为什么这样设计</b>：档位的语义是「我愿意为这次解算花多少时间」，
    * 也就是<b>上限</b>。在上限之内，能用便宜的档解决就用便宜的 ——
    * 这正是「自适应」的意义。</p>
    *
    * @param selected 玩家选的档位（= 预算上限）
    * @param totalMs  总时间预算
    * @param goal     解算目标
    * @return 要依次执行的级
    */
   public static List<Level> plan(SolveMode selected, long totalMs, SolveGoal goal) {
      List<Level> levels = new ArrayList<>();
      SolveMode cap = selected == null ? SolveMode.DEFAULT : selected;
      int capIndex = indexOf(cap);

      if (capIndex < 0) {
         capIndex = 0;
      }

      long remaining = Math.max(1L, totalMs);
      long seedBase = 104729L;

      for (int i = 0; i <= capIndex; i++) {
         SolveMode m = LADDER[i];
         long slice = (i == capIndex)
            ? remaining
            : Math.max(1L, (totalMs * SLICES[i]) / 100L);

         levels.add(new Level(m, slice, seedBase + i * 104729L, goal));
         remaining -= slice;

         if (remaining <= 0L) {
            remaining = 1L;
         }
      }

      return levels;
   }

   /**
    * 阶梯里某个档位的下标（-1 = 不在阶梯里）。
    */
   public static int indexOf(SolveMode mode) {
      for (int i = 0; i < LADDER.length; i++) {
         if (LADDER[i] == mode) {
            return i;
         }
      }

      return -1;
   }

   /**
    * 这个档位在阶梯里是第几级（0 = 最便宜）。
    *
    * <p>给 UI 用 —— 玩家在选档界面能看到「专业档 = 第 2 级」。</p>
    */
   public static int ladderIndex(SolveMode mode) {
      return Math.max(0, indexOf(mode));
   }

   /** 阶梯长度。 */
   public static int ladderSize() {
      return LADDER.length;
   }

   /**
    * 自适应是否启用。
    */
   public static boolean enabled() {
      try {
         Tc4Config cfg = Tc4Config.get();
         return cfg != null && cfg.budget != null && cfg.budget.adaptiveBudget;
      } catch (Throwable t) {
         return true;
      }
   }
}
