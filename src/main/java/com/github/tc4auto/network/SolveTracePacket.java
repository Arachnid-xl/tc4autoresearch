package com.github.tc4auto.network;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.PacketDistributor;

/**
 * 1.0.11 新增：<b>解算轨迹回放</b>数据（服务端 → 客户端，功能 A）。
 *
 * <p><b>它解决什么问题</b>：解算完成后，玩家只看到「一堆要素被摆上去了」，
 * <b>看不到解算器是怎么想的</b> —— 走的是哪条路、每一步连的是哪个锚点、
 * 为什么这里要放三个而不是一个。</p>
 *
 * <p><b>1.0.11 的做法</b>：服务端把解算过程录成一条<b>轨迹</b>（有序步骤序列），
 * 客户端拿到后可以<b>逐步回放</b> —— 一次只显示当前步，
 * 玩家按空格 / 点按钮就往下走一步，看清整个解是怎么长出来的。</p>
 *
 * <p><b>为什么要服务端录而不是客户端录</b>：解算是服务端算的，
 * 客户端根本没有那条路径。服务端不录的话，客户端无从得知过程。</p>
 *
 * <p><b>数据量控制</b>：轨迹最多 {@link #MAX_STEPS} 步，
 * 超过就截断（并在最后一步标记「已截断」）——
 * 一张超大连通图的轨迹可能有几百步，全传会让包变得很大。</p>
 */
public record SolveTracePacket(List<Step> steps, Summary summary) {
   /** 单个包最多携带的步数（防止异常包打爆客户端）。 */
   public static final int MAX_STEPS = 512;
   /** 要素 tag 的最大长度。 */
   private static final int MAX_TAG_LEN = 64;

   public SolveTracePacket {
      steps = steps == null ? List.of() : List.copyOf(steps);
      summary = summary == null ? Summary.EMPTY : summary;
   }

   /**
    * 轨迹的一步。
    *
    * @param index  第几步（从 0 开始）
    * @param q      棋盘列坐标
    * @param r      棋盘行坐标
    * @param tag    要素 tag
    * @param anchor 该步连向的锚点序号（-1 = 不是锚点连接步）
    */
   public record Step(int index, int q, int r, String tag, int anchor) {
      public Step {
         if (tag != null && tag.length() > MAX_TAG_LEN) {
            tag = tag.substring(0, MAX_TAG_LEN);
         }
      }
   }

   /**
    * 轨迹摘要。
    *
    * @param totalSteps   轨迹总步数（可能超过包内步数）
    * @param truncated    是否被截断
    * @param elapsedMs    解算耗时
    * @param distinctAspects 去重要素数
    */
   public record Summary(int totalSteps, boolean truncated, long elapsedMs, int distinctAspects) {
      public static final Summary EMPTY = new Summary(0, false, 0L, 0);
   }

   /** 空轨迹（= 清除信号）。 */
   public static SolveTracePacket empty() {
      return new SolveTracePacket(List.of(), Summary.EMPTY);
   }

   public boolean isEmpty() {
      return this.steps.isEmpty();
   }

   // ===== 网络编解码 =====

   public static void encode(SolveTracePacket packet, FriendlyByteBuf buf) {
      List<Step> ss = packet.steps();
      int n = Math.min(ss.size(), MAX_STEPS);
      buf.writeVarInt(n);

      for (int i = 0; i < n; i++) {
         Step s = ss.get(i);
         buf.writeVarInt(s.index());
         buf.writeVarInt(s.q());
         buf.writeVarInt(s.r());
         buf.writeUtf(s.tag() == null ? "" : s.tag(), MAX_TAG_LEN);
         buf.writeVarInt(s.anchor());
      }

      Summary s = packet.summary();
      buf.writeVarInt(s.totalSteps());
      buf.writeBoolean(s.truncated());
      buf.writeVarLong(s.elapsedMs());
      buf.writeVarInt(s.distinctAspects());
   }

   public static SolveTracePacket decode(FriendlyByteBuf buf) {
      int n = buf.readVarInt();

      if (n < 0 || n > MAX_STEPS) {
         throw new IllegalArgumentException("非法轨迹步数: " + n);
      }

      List<Step> ss = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         int index = buf.readVarInt();
         int q = buf.readVarInt();
         int r = buf.readVarInt();
         String tag = buf.readUtf(MAX_TAG_LEN);
         int anchor = buf.readVarInt();
         ss.add(new Step(index, q, r, tag, anchor));
      }

      Summary s = new Summary(
         buf.readVarInt(), buf.readBoolean(), buf.readVarLong(), buf.readVarInt()
      );
      return new SolveTracePacket(ss, s);
   }

   public static void handle(SolveTracePacket packet, Supplier<Context> supplier) {
      Context ctx = supplier.get();
      ctx.enqueueWork(() -> {
         Minecraft.getInstance().execute(() -> com.github.tc4auto.client.SolveTraceReplay.accept(packet));
      });
      ctx.setPacketHandled(true);
   }

   /** 服务端 → 客户端发送。 */
   public static void sendTo(ServerPlayer player, SolveTracePacket packet) {
      if (player != null && packet != null) {
         Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
      }
   }

   /** 通知客户端清掉轨迹。 */
   public static void sendClearTo(ServerPlayer player) {
      if (player != null) {
         Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), empty());
      }
   }
}
