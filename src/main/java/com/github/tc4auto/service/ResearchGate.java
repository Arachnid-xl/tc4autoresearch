package com.github.tc4auto.service;

import com.github.tc4auto.TC4AutoResearch;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import tc4revival.research.KnowledgeSavedData;
import tc4revival.research.PlayerKnowledge;

/**
 * 1.0.11：<b>魔导手册研究解锁门禁</b>。
 *
 * <p><b>它解决什么问题</b>：本模组目前是一个「开了就能用」的工具 ——
 * 玩家打开研究台，按 V，模组就把笔记解了。但它<b>绕过了整个泰阿玛拉斯特的
 * 研究流程</b>：不需要研究研究台、不需要研究笔记、不需要研究任何东西。
 * 这对追求完整流程的玩家来说，等于跳过了游戏的核心玩法。</p>
 *
 * <p><b>1.0.11 的做法</b>：把「使用模组」本身变成一个<b>需要先研究出来</b>的能力。
 * 玩家必须先在魔导手册里完成指定的研究（默认是本体自带的
 * {@code REVIVAL_RESEARCH_ASSISTANCE} 「研究辅助」），才能使用本模组的
 * <b>所有</b>功能。</p>
 *
 * <p><b>为什么选 REVIVAL_RESEARCH_ASSISTANCE</b>：</p>
 * <ul>
 *   <li>它是本体（TC4Continuation）自己提供的<b>研究辅助</b>条目 —— 语义上
 *       就是「获得研究辅助能力」，正是本模组在做的事；</li>
 *   <li>它的前置是 {@code RESEARCHER2}（complexity 2），复杂度不高 ——
 *       玩家顺着主线走自然会经过，不会变成「卡死」；</li>
 *   <li>它是 <b>round</b>（完整研究），有明确的完成反馈。</li>
 * </ul>
 *
 * <p><b>为什么做成「可配置的门禁清单」而不是硬编码一个</b>：
 * 不同整合包可能删掉了这条研究，或者想用别的条目当门槛。
 * 所以这里支持配多个「任一满足即解锁」的门禁条目，配置在
 * {@code tc4auto.json} 的 {@code researchGate.requireAny} 字段里。</p>
 *
 * <p><b>为什么放在服务端</b>：解算状态、玩家身份、研究进度全部只在服务端权威。
 * 客户端只知道「我按了 V」，不能让它自己判定「我够不够格」。
 * 客户端只负责把「未解锁」的提示画出来（由服务端发包告知）。</p>
 */
public final class ResearchGate {
   /**
    * 默认门禁条目。
    *
    * <p><b>1.0.11</b>：默认值从 {@code REVIVAL_RESEARCH_ASSISTANCE}
    * （本体自带的「研究辅助」，complexity 1）改成
    * <b>{@code TC4AUTO_AUTOMATIC_RESEARCH}</b> —— 本模组<b>自己</b>提供的
    * 「自动研究装置」研究。</p>
    *
    * <p><b>为什么不用本体那条</b>：本体自带的「研究辅助」complexity 只有 1，
    * 只要读过研究笔记的玩家顺手就能点掉 —— 用它当门槛等于<b>没有门槛</b>，
    * 白嫖本模组的全部功能。整合包作者不会接受这种设计。</p>
    *
    * <p><b>我们的门槛为什么「特别难」</b>（见
    * {@code data/tc4auto/research_catalog/tc4auto.json}）：</p>
    * <ul>
    *   <li><b>complexity = 3</b> —— 与本体最高的「研究复制」{@code RESEARCHDUPE}
    *       同级，但我们的<b>前置链更长</b>（见下），实际路径更难走；</li>
    *   <li><b>要素消耗极重</b> —— cognitio 18 + praecantatio 14 + auram 14
    *       + permutatio 14 + ordo 12 + fabrico 12 + instrumentum 12，
    *       <b>总要素量 96</b>。对比本体最贵的「研究复制」只有 cognitio:6 +
    *       四个 3（总 18）—— 我们的总量是它的 <b>五倍多</b>。</li>
    *   <li><b>双前置</b> —— 同时要求「研究精通」{@code RESEARCHER2}
    *       与「研究复制」{@code RESEARCHDUPE}。
    *       后者的父节点就是前者，所以实际路径是
    *       研究 → 研究者I → 研究精通 → 研究复制 → 自动研究装置，
    *       <b>四层链</b>，绕不过去。</li>
    *   <li><b>不可自动解锁</b>（{@code isAutoUnlock=false}）——
    *       不会因为读了某条笔记就白送。</li>
    * </ul>
    */
   private static final List<String> DEFAULT_REQUIRE_ANY =
      List.of("TC4AUTO_AUTOMATIC_RESEARCH");

   /** 门禁为空时是否放行（配置里的 requireAny 被清空 → 不设门禁）。 */
   private static final boolean DEFAULT_ALLOW_WHEN_EMPTY = true;

   private ResearchGate() {
   }

   /**
    * 当前生效的门禁条目清单。
    *
    * <p>读配置 → 配置缺失/非法 → 回落到默认清单。</p>
    */
   public static List<String> requiredAny() {
      try {
         List<String> cfg = com.github.tc4auto.config.Tc4Config.get().gateRequiredAny();
         if (cfg == null || cfg.isEmpty()) {
            return DEFAULT_REQUIRE_ANY;
         }

         List<String> cleaned = new ArrayList<>();

         for (String s : cfg) {
            if (s != null && !s.trim().isEmpty()) {
               cleaned.add(s.trim());
            }
         }

         return cleaned.isEmpty() ? DEFAULT_REQUIRE_ANY : List.copyOf(cleaned);
      } catch (Throwable t) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 读取研究门禁配置失败，使用默认清单", t);
         return DEFAULT_REQUIRE_ANY;
      }
   }

   /**
    * 玩家是否已经解锁。
    *
    * @param player 玩家
    * @return true = 已解锁（可以正常使用模组）
    */
   public static boolean isUnlocked(ServerPlayer player) {
      if (player == null) {
         return false;
      }

      List<String> required = requiredAny();

      if (required.isEmpty()) {
         return allowWhenEmpty();
      }

      try {
         PlayerKnowledge snap = KnowledgeSavedData.get(player.getServer())
            .snapshot(player.getUUID())
            .orElse(null);

         if (snap == null) {
            // 知识还没同步过来 —— 保守起见当作「未解锁」，
            // 玩家下一次再按 V 就能过（不会永久卡死）。
            return false;
         }

         return GateDecision.unlocked(
            new GateDecision.State(snap.researchMarkers()), required, allowWhenEmpty()
         );
      } catch (Throwable t) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 研究门禁检查异常，按未解锁处理", t);
         return false;
      }
   }

   private static boolean allowWhenEmpty() {
      try {
         return com.github.tc4auto.config.Tc4Config.get().gateAllowWhenEmpty();
      } catch (Throwable t) {
         return DEFAULT_ALLOW_WHEN_EMPTY;
      }
   }

   /**
    * 玩家<b>缺少</b>的门禁条目（用于提示玩家「要去研究什么」）。
    *
    * <p>返回空列表 = 已解锁（或不设门禁）。</p>
    */
   public static List<String> missing(ServerPlayer player) {
      List<String> required = requiredAny();

      if (required.isEmpty() || isUnlocked(player)) {
         return List.of();
      }

      try {
         PlayerKnowledge snap = KnowledgeSavedData.get(player.getServer())
            .snapshot(player.getUUID())
            .orElse(null);
         Set<String> done = snap == null ? Set.of() : snap.researchMarkers();

         return GateDecision.missing(new GateDecision.State(done), required);
      } catch (Throwable t) {
         return List.copyOf(required);
      }
   }

   /**
    * 门禁条目的<b>可读名字</b>。
    *
    * <p><b>注意</b>：服务端拿不到客户端的 I18n（{@code net.minecraft.client.resources.language.I18n}
    * 是客户端侧资源，在服务端调用会拿到空串）。所以服务端只用 key ——
    * 玩家在魔导手册里搜 key 也能搜到。</p>
    */
   public static String displayName(String key) {
      return key == null || key.isEmpty() ? "?" : key;
   }
}
