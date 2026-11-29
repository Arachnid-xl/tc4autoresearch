package com.github.tc4auto.service;

import com.github.tc4auto.network.GateStatePacket;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 1.0.11：<b>研究门禁状态 → 客户端同步</b>。
 *
 * <p><b>为什么需要它</b>：门禁判定在服务端（{@link ResearchGate}），
 * 但客户端的「求解模式」浮层按钮必须知道「玩家有没有解锁」，
 * 否则研究还没做出来时按钮就已经挂在研究台上了 —— 这正是用户报的 bug。</p>
 *
 * <p><b>同步策略</b>：每 {@link #SYNC_INTERVAL_TICKS} 个 tick 检查一次所有在线玩家，
 * <b>只在状态发生变化时才发包</b>。这样：</p>
 * <ul>
 *   <li>玩家刚进游戏 → 发一次（门禁状态从"未知"变成"已锁定"）；</li>
 *   <li>玩家研究完 → 发一次（变成"已解锁"）；</li>
 *   <li>其余时候 → 不发（没有网络开销）。</li>
 * </ul>
 *
 * <p><b>为什么用"变化才发"</b>而不是每次都发：每 tick 发包会产生持续的
 * 网络流量（每个在线玩家每秒 20 个包），而且客户端其实不需要那么高的更新率 ——
 * 玩家研究完的那一刻最多延迟 2 秒才看到按钮出现，完全可以接受。</p>
 */
public final class GateSync {
   /** 轮询间隔（tick）。40 tick = 2 秒。 */
   private static final int SYNC_INTERVAL_TICKS = 40;

   /** 每个玩家上次同步出去的状态（用于"变化才发"）。 */
   private static final Map<UUID, Boolean> LAST_SENT = new ConcurrentHashMap<>();

   private static int tickCounter = 0;

   private GateSync() {
   }

   /**
    * 每 tick 调用（由服务端主循环驱动）。
    */
   public static void tick(MinecraftServer server) {
      if (server == null) {
         return;
      }

      if (tickCounter++ % SYNC_INTERVAL_TICKS != 0) {
         return;
      }

      try {
         syncAll(server);
      } catch (Throwable t) {
         com.github.tc4auto.TC4AutoResearch.LOGGER.debug("[TC4Auto] 门禁状态同步失败（不影响功能）", t);
      }
   }

   private static void syncAll(MinecraftServer server) {
      List<String> required = ResearchGate.requiredAny();
      boolean configured = !required.isEmpty();

      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (player == null || player.hasDisconnected()) {
            continue;
         }

         boolean unlocked = configured ? ResearchGate.isUnlocked(player) : true;
         Boolean last = LAST_SENT.get(player.getUUID());

         if (last != null && last == unlocked) {
            // 状态没变 —— 不发包。
            continue;
         }

         LAST_SENT.put(player.getUUID(), unlocked);

         String[] missing = configured ? ResearchGate.missing(player).toArray(new String[0]) : new String[0];
         new GateStatePacket(unlocked, configured, missing).sendTo(player);
      }
   }

   /**
    * 玩家登出时清掉缓存。
    */
   public static void onPlayerLogout(UUID playerId) {
      LAST_SENT.remove(playerId);
   }
}
