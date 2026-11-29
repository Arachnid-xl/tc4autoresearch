package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 1.0.8：要素缺口与合成路线分析。
 *
 * <p><b>为什么要有这个</b>：1.0.7 之前，解算失败时只会甩一句
 * 「基础要素不足，无法完成解算：ignis x2」。玩家看到这句话根本不知道
 * 「ignis 该从哪来」—— 是要去扫描获得原色？还是用 aqua + terra 现场合成？
 * 墨水够不够？需要合成几次？</p>
 *
 * <p>本类把「缺什么」翻译成「怎么补」：</p>
 * <ul>
 *   <li>{@link Gap} —— 某个顶层要素缺多少、库存多少、能不能现场合成、
 *       合成它的两个原料是什么。</li>
 *   <li>{@link Route} —— 一条可执行的合成路线：{@code A + B → C}，
 *       玩家照着摆就能补齐缺口。</li>
 *   <li>{@link Analysis#leafShortfall()} —— 顺着合成树往下追到<b>原色</b>，
 *       给出真正需要「采集/研究获得」的原色要素及数量。
 *       这才是玩家真正要去想办法弄到手的东西。</li>
 * </ul>
 *
 * <p><b>消耗模拟的正确性</b>：合成树上的消耗总量与展开顺序无关
 * （要 2 个 terra 就要 2 个 aqua + 2 个 ignis，与先展开哪个无关），
 * 所以这里用「库存 + 递归扣减」模拟即可，结果稳定。</p>
 */
public final class AspectRouteAdvisor {
   /** 合成树最大展开深度（防御畸形要素环）。 */
   public static final int MAX_DEPTH = 16;

   private AspectRouteAdvisor() {
   }

   /**
    * 分析结果。
    *
    * @param gaps 顶层缺口列表（每个需求的要素一条）
    * @param routes 可执行的合成路线（顶层缺口中可现场合成的那些）
    * @param leafShortfall 追到原色后的缺口（真正缺的东西）
    * @param totalMissing 缺失总量
    */
   public record Analysis(List<Gap> gaps, List<Route> routes, Map<String, Integer> leafShortfall, int totalMissing) {
      public Analysis {
         gaps = gaps == null ? List.of() : List.copyOf(gaps);
         routes = routes == null ? List.of() : List.copyOf(routes);
         leafShortfall = leafShortfall == null ? Map.of() : Map.copyOf(leafShortfall);
      }

      public boolean hasGaps() {
         return this.totalMissing > 0;
      }

      /** 是否有缺口是可以现场合成解决的（需要墨水，但不需要去找原色）。 */
      public boolean hasSynthesizableGap() {
         for (Gap g : this.gaps) {
            if (g.synthesizable()) {
               return true;
            }
         }

         return false;
      }

      /** 缺口列表转成人类可读的「tag xN」串。 */
      public String describeShortfall() {
         StringBuilder sb = new StringBuilder();

         for (Map.Entry<String, Integer> e : this.leafShortfall.entrySet()) {
            if (sb.length() > 0) {
               sb.append(", ");
            }

            sb.append(e.getKey()).append(" x").append(e.getValue());
         }

         return sb.toString();
      }

      /** 顶层缺口转成人类可读的「tag xN」串。 */
      public String describeTopLevel() {
         StringBuilder sb = new StringBuilder();

         for (Gap g : this.gaps) {
            if (sb.length() > 0) {
               sb.append(", ");
            }

            sb.append(g.tag()).append(" x").append(g.deficit());
         }

         return sb.toString();
      }
   }

   /**
    * 某个顶层要素的缺口。
    *
    * @param tag 要素 tag
    * @param needed 需要多少
    * @param have 库存多少
    * @param synthesizable 是否可以现场合成（复合要素且原料齐）
    * @param components 合成它的两个原料（不可合成为空）
    */
   public record Gap(String tag, int needed, int have, boolean synthesizable, List<String> components) {
      public Gap {
         components = components == null ? List.of() : List.copyOf(components);
      }

      public int deficit() {
         return Math.max(0, this.needed - this.have);
      }
   }

   /**
    * 一条可执行的合成路线。
    *
    * @param target 要补齐的目标要素
    * @param a 原料 A
    * @param b 原料 B
    * @param count 需要合成几份
    */
   public record Route(String target, String a, String b, int count) {
      public String describe() {
         return this.a + " + " + this.b + " → " + this.target + " x" + this.count;
      }
   }

   /**
    * 分析一组需求要素的库存缺口。
    *
    * @param required 需求 map（tag → 数量）
    * @param catalog 要素目录
    * @param knowledge 玩家知识（提供库存）
    */
   public static Analysis analyze(Map<String, Integer> required, CatalogView catalog, KnowledgeView knowledge) {
      List<Gap> gaps = new ArrayList<>();
      List<Route> routes = new ArrayList<>();
      Map<String, Integer> leaves = new LinkedHashMap<>();

      if (required == null || required.isEmpty() || catalog == null) {
         return new Analysis(List.of(), List.of(), Map.of(), 0);
      }

      // ---- 第一遍：顶层缺口 + 可执行的合成路线 ----
      for (Map.Entry<String, Integer> e : required.entrySet()) {
         String tag = e.getKey();
         int count = e.getValue() == null ? 0 : e.getValue();
         if (tag == null || count <= 0) {
            continue;
         }

         int have = safePool(knowledge, catalog, tag);

         if (count > have) {
            Aspect a = catalog.find(tag).orElse(null);
            boolean synth = a != null && a.canSynthesize();
            List<String> comps = synth ? a.components() : List.of();
            gaps.add(new Gap(tag, count, have, synth, comps));

            if (synth && comps.size() == 2) {
               // 缺多少就要合成多少份（1 份 = 1 个 A + 1 个 B）
               routes.add(new Route(tag, comps.get(0), comps.get(1), count - have));
            }
         }
      }

      // ---- 第二遍：消耗模拟，算出真正缺的原色 ----
      Map<String, Integer> stock = new HashMap<>();

      for (Map.Entry<String, Integer> e : required.entrySet()) {
         String tag = e.getKey();
         int count = e.getValue() == null ? 0 : e.getValue();
         if (tag != null && count > 0) {
            expand(tag, count, stock, leaves, new HashSet<>(), 0, catalog, knowledge);
         }
      }

      int total = 0;

      for (int v : leaves.values()) {
         total += v;
      }

      return new Analysis(List.copyOf(gaps), List.copyOf(routes), Map.copyOf(leaves), total);
   }

   /**
    * 递归展开合成树，扣减库存，把无法满足的叶子（原色）记进 {@code leaves}。
    *
    * @return 本次展开中缺失的数量
    */
   private static int expand(
      String tag,
      int count,
      Map<String, Integer> stock,
      Map<String, Integer> leaves,
      Set<String> visiting,
      int depth,
      CatalogView catalog,
      KnowledgeView knowledge
   ) {
      if (count <= 0 || tag == null) {
         return 0;
      }

      if (depth > MAX_DEPTH) {
         leaves.merge(tag, count, Integer::sum);
         return count;
      }

      int avail = stock.computeIfAbsent(tag, t -> safePool(knowledge, catalog, t));
      int use = Math.min(avail, count);
      stock.put(tag, avail - use);
      int deficit = count - use;

      if (deficit == 0) {
         return 0;
      }

      Aspect a = catalog.find(tag).orElse(null);

      if (a == null || a.primal() || !a.canSynthesize()) {
         // 原色 / 未登记 / 不可合成 —— 这是玩家必须自己去弄到的东西。
         leaves.merge(tag, deficit, Integer::sum);
         return deficit;
      }

      if (!visiting.add(tag)) {
         // 合成环（畸形数据）—— 保守地当作不可满足。
         leaves.merge(tag, deficit, Integer::sum);
         return deficit;
      }

      try {
         List<String> comps = a.components();
         int missing = 0;
         // 复合要素 = 两个原料各 1 份 → deficit 份就需要 deficit 份原料
         missing += expand(comps.get(0), deficit, stock, leaves, visiting, depth + 1, catalog, knowledge);
         missing += expand(comps.get(1), deficit, stock, leaves, visiting, depth + 1, catalog, knowledge);
         return missing;
      } finally {
         visiting.remove(tag);
      }
   }

   private static int safePool(KnowledgeView knowledge, CatalogView catalog, String tag) {
      if (knowledge == null || catalog == null) {
         return 0;
      }

      try {
         return knowledge.poolByTag(tag);
      } catch (RuntimeException e) {
         return 0;
      }
   }
}
