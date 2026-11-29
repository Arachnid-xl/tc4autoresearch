package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.9：持续研究状态机的<b>纯逻辑自检</b>。
 *
 * <p>持续研究的核心是「什么时候该起解、什么时候不该」——
 * 这个判据如果写错了，后果都很糟：</p>
 * <ul>
 *   <li>起解太频繁 → 同一张笔记被反复解算，死循环，烧 CPU；</li>
 *   <li>起解太保守 → 玩家换了笔记却没人管，功能形同虚设。</li>
 * </ul>
 *
 * <p>所以把判据抽成<b>不依赖 Minecraft</b>的纯函数
 * （{@link ContinuousDecision#shouldStart}），在这里用真值表覆盖。</p>
 *
 * <p>不需要 Minecraft 运行时，可以在 CI 里直接跑。</p>
 */
public final class ContinuousCheck {
   private ContinuousCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[ContinuousCheck] PASS - all checks green");
      } else {
         System.out.println("[ContinuousCheck] FAIL - " + failures.size() + " problem(s):");
         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkFirstNote(failures);
      checkSameNoteSkipped(failures);
      checkNewNoteStarts(failures);
      checkCompleteNote(failures);
      checkNoNote(failures);
      checkSolving(failures);
      checkFailureDoesNotBlockNewNote(failures);
      checkNoInfiniteRetry(failures);

      return failures;
   }

   // ===== 1. 第一张笔记应该起解 =====

   private static void checkFirstNote(List<String> failures) {
      ContinuousDecision.State d = new ContinuousDecision.State(0L);
      if (!ContinuousDecision.shouldStart(d, 12345L, false, false, false)) {
         failures.add("第一张笔记应该起解（lastDigest=0 表示还没处理过任何笔记）");
      }
   }

   // ===== 2. 同一张笔记不该重复起解 =====

   private static void checkSameNoteSkipped(List<String> failures) {
      ContinuousDecision.State d = new ContinuousDecision.State(12345L);
      if (ContinuousDecision.shouldStart(d, 12345L, false, false, false)) {
         failures.add("同一张笔记不该重复起解（lastDigest 相同）");
      }
   }

   // ===== 3. 换了新笔记应该起解 =====

   private static void checkNewNoteStarts(List<String> failures) {
      ContinuousDecision.State d = new ContinuousDecision.State(12345L);
      if (!ContinuousDecision.shouldStart(d, 99999L, false, false, false)) {
         failures.add("换了新笔记应该起解（指纹不同）");
      }
   }

   // ===== 4. 已完成的笔记不该起解 =====

   private static void checkCompleteNote(List<String> failures) {
      ContinuousDecision.State d = new ContinuousDecision.State(0L);
      if (ContinuousDecision.shouldStart(d, 12345L, true, false, false)) {
         failures.add("已完成的笔记不该起解");
      }
   }

   // ===== 5. 没有笔记不该起解 =====

   private static void checkNoNote(List<String> failures) {
      ContinuousDecision.State d = new ContinuousDecision.State(0L);
      if (ContinuousDecision.shouldStart(d, 12345L, false, true, false)) {
         failures.add("没有笔记时不该起解");
      }
   }

   // ===== 6. 正在解算不该起解 =====

   private static void checkSolving(List<String> failures) {
      ContinuousDecision.State d = new ContinuousDecision.State(0L);
      if (ContinuousDecision.shouldStart(d, 12345L, false, false, true)) {
         failures.add("正在解算时不该起解");
      }
   }

   // ===== 7. 上一张失败，不该挡住新笔记 =====

   private static void checkFailureDoesNotBlockNewNote(List<String> failures) {
      ContinuousDecision.State d = new ContinuousDecision.State(12345L);
      if (!ContinuousDecision.shouldStart(d, 99999L, false, false, false)) {
         failures.add("上一张失败不该挡住新笔记（不同指纹应照常起解）");
      }
   }

   // ===== 8. 回归测试：失败后不得无限重试 =====
   //
   // 1.0.9 初版曾允许「失败后宽限期过了就自动重试」，
   // 结果一张解不出来的笔记会每 1.5 秒触发一次完整解算 ——
   // 既烧 CPU，又把聊天框和 toast 刷爆。
   //
   // 这个断言模拟连续多轮轮询，验证同一张笔记**只会起解一次**。

   private static void checkNoInfiniteRetry(List<String> failures) {
      long digest = 12345L;
      ContinuousDecision.State state = new ContinuousDecision.State(0L);

      int starts = 0;

      // 模拟 60 轮轮询（相当于 60 × 4 tick ≈ 12 秒游戏时间）
      for (int round = 0; round < 60; round++) {
         if (ContinuousDecision.shouldStart(state, digest, false, false, false)) {
            starts++;
            // 起解后指纹被记下（与 ContinuousMode.pollOnce 的行为一致）
            state = new ContinuousDecision.State(digest);
         }
      }

      if (starts != 1) {
         failures.add("同一张笔记在 60 轮轮询里只该起解 1 次，实际起了 " + starts
            + " 次 —— 失败后无限重试会烧 CPU 并刷爆聊天框");
      }
   }
}
