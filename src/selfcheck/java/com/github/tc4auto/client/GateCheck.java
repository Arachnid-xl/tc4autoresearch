package com.github.tc4auto.client;

import com.github.tc4auto.service.GateDecision;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 1.0.11：研究门禁判据的<b>纯逻辑自检</b>。
 *
 * <p>门禁判据写错的代价很高：</p>
 * <ul>
 *   <li>放行太宽 → 门禁形同虚设，整个 1.0.11 的设计白做；</li>
 *   <li>放行太严 → 玩家研究完了还是被拦，看起来像 bug（比不设门禁更糟）。</li>
 * </ul>
 *
 * <p>判据抽成不依赖 Minecraft 的纯函数（{@link GateDecision}），
 * 这里用真值表覆盖。不需要游戏运行时，可以在 CI 里直接跑。</p>
 */
public final class GateCheck {
   private GateCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[GateCheck] PASS - all checks green");
      } else {
         System.out.println("[GateCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkEmptyListAllows(failures);
      checkEmptyListBlocks(failures);
      checkExactMatchUnlocks(failures);
      checkPartialMatchBlocks(failures);
      checkAnyOfSeveralUnlocks(failures);
      checkMissingListsTheRest(failures);
      checkBlankKeysIgnored(failures);
      checkNullStateBlocks(failures);

      return failures;
   }

   // ===== 1. 空清单 + allowWhenEmpty=true → 放行 =====

   private static void checkEmptyListAllows(List<String> failures) {
      if (!GateDecision.unlocked(new GateDecision.State(Set.of()), List.of(), true)) {
         failures.add("空门禁清单 + allowWhenEmpty=true 时应该放行（关闭门禁）");
      }
   }

   // ===== 2. 空清单 + allowWhenEmpty=false → 拦截 =====

   private static void checkEmptyListBlocks(List<String> failures) {
      if (GateDecision.unlocked(new GateDecision.State(Set.of()), List.of(), false)) {
         failures.add("空门禁清单 + allowWhenEmpty=false 时应该拦截");
      }
   }

   // ===== 3. 精确命中 → 放行 =====

   private static void checkExactMatchUnlocks(List<String> failures) {
      GateDecision.State s = new GateDecision.State(Set.of("REVIVAL_RESEARCH_ASSISTANCE"));
      if (!GateDecision.unlocked(s, List.of("REVIVAL_RESEARCH_ASSISTANCE"), true)) {
         failures.add("已完成门禁条目时应该放行");
      }
   }

   // ===== 4. 只完成了一部分 → 拦截 =====

   private static void checkPartialMatchBlocks(List<String> failures) {
      GateDecision.State s = new GateDecision.State(Set.of("SOMETHING_ELSE"));
      if (GateDecision.unlocked(s, List.of("REVIVAL_RESEARCH_ASSISTANCE"), true)) {
         failures.add("只完成了别的条目时应该拦截（门禁要求精确匹配）");
      }
   }

   // ===== 5. 多条清单里任一满足即放行 =====

   private static void checkAnyOfSeveralUnlocks(List<String> failures) {
      GateDecision.State s = new GateDecision.State(Set.of("B"));
      if (!GateDecision.unlocked(s, List.of("A", "B", "C"), true)) {
         failures.add("清单里任一条完成就应该放行（\"任一满足\"语义）");
      }
   }

   // ===== 6. missing 只列出还没完成的 =====

   private static void checkMissingListsTheRest(List<String> failures) {
      GateDecision.State s = new GateDecision.State(Set.of("A"));
      List<String> missing = GateDecision.missing(s, List.of("A", "B", "C"));

      if (!missing.equals(List.of("B", "C"))) {
         failures.add("missing 应该只列出未完成的条目，实际=" + missing);
      }
   }

   // ===== 7. 空白 key 被忽略 =====

   private static void checkBlankKeysIgnored(List<String> failures) {
      GateDecision.State s = new GateDecision.State(Set.of(""));
      if (GateDecision.unlocked(s, List.of("  ", ""), true)) {
         failures.add("空白 key 不应该被当成已完成（否则门禁会被空条目绕过）");
      }
   }

   // ===== 8. null 状态 → 拦截 =====

   private static void checkNullStateBlocks(List<String> failures) {
      if (GateDecision.unlocked(null, List.of("A"), true)) {
         failures.add("状态为 null 时应该拦截（宁可保守，也不要误放行）");
      }
   }
}
