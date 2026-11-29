package com.github.tc4auto.client;

/**
 * 1.0.9：持续研究的<b>起解判据</b>（纯逻辑，不依赖 Minecraft）。
 *
 * <p>把「什么时候该起解」从 {@code ContinuousMode} 里抽出来，
 * 是为了能脱离游戏运行时做真值表测试 —— 这个判据写错的代价很高：</p>
 * <ul>
 *   <li>起解太频繁 → 同一张笔记被反复解算（死循环 + 烧 CPU）；</li>
 *   <li>起解太保守 → 玩家换了笔记却没人管，功能形同虚设。</li>
 * </ul>
 *
 * <p><b>状态模型</b>：只需要「上一次处理过的笔记指纹」一个字段。</p>
 *
 * <p><b>判据（按优先级）</b>：</p>
 * <ol>
 *   <li>正在解算 → 不起解（上一张还没完）</li>
 *   <li>没有笔记 → 不起解（玩家还没放）</li>
 *   <li>笔记已完成 → 不起解（等玩家换新的）</li>
 *   <li>是同一张笔记 → 不起解（<b>不论上次成功还是失败</b>）</li>
 *   <li>换了新笔记 → 起解</li>
 * </ol>
 *
 * <p><b>为什么失败也不自动重试</b>：1.0.9 初版曾设计成
 * 「失败后宽限期过了就自动重试」，结果造成<b>无限重试</b> ——
 * 一张根本解不出来的笔记（缺原色 / 几何无解）会每 1.5 秒触发一次完整解算，
 * 既烧 CPU 又把聊天框和 toast 刷爆。
 * 现在失败后不再自动重试：玩家补了要素想再试，可以<b>手动按 V</b>
 * （手动解算不受本判据限制），或者直接<b>换一张新笔记</b>。</p>
 */
public final class ContinuousDecision {
   /**
    * 当前状态快照。
    *
    * @param lastDigest 上一次处理的笔记指纹（0 = 还没处理过任何笔记）
    */
   public record State(long lastDigest) {
   }

   private ContinuousDecision() {
   }

   /**
    * 是否应该起解。
    *
    * @param state 当前状态
    * @param digest 当前台面上笔记的指纹
    * @param noteComplete 笔记是否已完成
    * @param noNote 台面上是否根本没有笔记
    * @param solving 是否正在解算
    */
   public static boolean shouldStart(
      ContinuousDecision.State state, long digest, boolean noteComplete, boolean noNote, boolean solving
   ) {
      if (solving) {
         return false;
      }

      if (noNote) {
         return false;
      }

      if (noteComplete) {
         return false;
      }

      // 同一张笔记 —— 不重复起解。
      //
      // <p><b>关键</b>：这一条<b>不区分成功还是失败</b>。</p>
      //
      // <p>初版曾写成「失败后宽限期过了就允许重试」，结果造成<b>无限重试</b>：
      // 一张根本解不出来的笔记（缺原色 / 几何无解）会每 1.5 秒触发一次
      // 完整解算，既烧 CPU 又把聊天框和 toast 刷爆。</p>
      //
      // <p>失败后想重试，正确做法是<b>玩家手动按 V</b>
      // （手动解算不受这个指纹限制），或者<b>换一张新笔记</b>。
      // 「自动重试」本身对玩家没有价值：要素不足的话，补要素要花时间，
      // 1.5 秒内大概率还没补好；几何无解的话，重试一万次也不会成功。</p>
      if (digest == state.lastDigest()) {
         return false;
      }

      // 换了新笔记 → 起解。
      return true;
   }
}
