package com.github.tc4auto.service;

import com.github.tc4auto.TC4AutoResearch;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import tc4revival.research.KnowledgeSavedData;
import tc4revival.research.PlayerKnowledge;
import tc4revival.research.ResearchCatalogs;
import tc4revival.research.ResearchProgression;

/**
 * 1.0.11：<b>一键研究</b>（功能 C）。
 *
 * <p><b>它解决什么问题</b>：本模组的门槛是「自动研究装置」这条研究
 * （complexity 5，<b>特别难</b>）。对管理员 / 整合包作者来说，
 * 「让某个玩家直接拿到这条研究」是个常见需求 —— 但玩家自己研究
 * 要先研究「研究精通」+「研究复制」+ 一堆要素，太慢。</p>
 *
 * <p><b>所以提供命令</b>：{@code /tc4auto research grant <玩家>}。</p>
 *
 * <p><b>安全设计</b>：</p>
 * <ul>
 *   <li>需要权限等级 <b>2</b>（OP）—— 普通玩家绝对不能给自己发研究。</li>
 *   <li>走本体自己的 {@link ResearchProgression#completeTrusted} ——
 *       这样 warp 计数、前置状态、客户端同步全都由本体处理，
 *       我们只是「代按了一次按钮」，不会写出半吊子的知识状态。</li>
 *   <li>只能解锁<b>门禁清单里</b>的研究 —— 不能用这条命令给玩家
 *       白送本体的高价值研究（比如「召唤奇点」），那会破坏游戏平衡。
 *       想改门禁清单请改 {@code config/tc4auto.json}。</li>
 * </ul>
 */
public final class OneClickResearch {
   private OneClickResearch() {
   }

   /**
    * 给玩家解锁门禁要求的研究。
    *
    * @param player 目标玩家
    * @return 实际解锁的研究 key 列表（已解锁的不会重复计入）
    */
   public static List<String> grant(ServerPlayer player) {
      if (player == null) {
         return List.of();
      }

      List<String> granted = new java.util.ArrayList<>();

      try {
         KnowledgeSavedData data = KnowledgeSavedData.get(player.getServer());
         ResearchProgression progression = ResearchCatalogs.progression();

         data.update(
            player.getUUID(),
            bound -> bound,
            knowledge -> {
               for (String key : ResearchGate.requiredAny()) {
                  // completeTrusted 会做幂等处理：
                  // 已经研究过的返回 empty，不会重复计 warp。
                  Optional<ResearchProgression.Completion> done =
                     progression.completeTrusted(knowledge, key, true);

                  if (done.isPresent()) {
                     granted.add(key);
                  }
               }

               return null;
            }
         );
      } catch (Throwable t) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 一键研究失败（按未解锁处理）", t);
         return List.of();
      }

      if (!granted.isEmpty()) {
         TC4AutoResearch.LOGGER.info("[TC4Auto] 已为玩家 {} 一键解锁研究：{}", player.getGameProfile().getName(), String.join(", ", granted));
      }

      return List.copyOf(granted);
   }

   /**
    * 撤销玩家已解锁的门禁研究。
    *
    * <p>给管理员一个「收回」的手段 —— 万一发现某个研究被误发。</p>
    */
   public static List<String> revoke(ServerPlayer player) {
      if (player == null) {
         return List.of();
      }

      List<String> revoked = new java.util.ArrayList<>();

      try {
         KnowledgeSavedData data = KnowledgeSavedData.get(player.getServer());

         data.update(
            player.getUUID(),
            bound -> bound,
            knowledge -> {
               for (String key : ResearchGate.requiredAny()) {
                  if (knowledge.forgetResearch(key)) {
                     revoked.add(key);
                  }
               }

               return null;
            }
         );
      } catch (Throwable t) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 撤销研究失败", t);
         return List.of();
      }

      return List.copyOf(revoked);
   }

   /**
    * 玩家当前是否<b>已经</b>拿到门禁要求的研究（用于命令回显）。
    */
   public static boolean alreadyUnlocked(ServerPlayer player) {
      return ResearchGate.isUnlocked(player);
   }

   /** 供命令回显用：玩家已完成的研究 key（只取门禁相关的）。 */
   public static List<String> doneKeys(ServerPlayer player) {
      if (player == null) {
         return List.of();
      }

      try {
         PlayerKnowledge snap = KnowledgeSavedData.get(player.getServer())
            .snapshot(player.getUUID())
            .orElse(null);

         if (snap == null) {
            return List.of();
         }

         return ResearchGate.requiredAny().stream().filter(snap.researchMarkers()::contains).toList();
      } catch (Throwable t) {
         return List.of();
      }
   }
}
