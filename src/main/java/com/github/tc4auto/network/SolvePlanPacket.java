package com.github.tc4auto.network;

import com.github.tc4auto.client.SolvePreviewOverlay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.PacketDistributor;

/**
 * 1.0.8 新增：解算结果预览数据（服务端 → 客户端）。
 *
 * <p>把「即将怎么摆」的数据传给客户端，让客户端能在研究台上渲染叠加层
 * （高亮将被放置的格子 + 连线 + 汇总徽章）。</p>
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li>只传<b>必要</b>数据：坐标 + 要素 tag + 统计数字。绝不传整个解对象。</li>
 *   <li>要素数量上限（{@link #MAX_PLACEMENTS}）防止恶意/异常包打爆客户端。</li>
 *   <li>坐标用 varint 编码，tag 用 UTF-8 且限长。</li>
 * </ul>
 */
public record SolvePlanPacket(List<Placement> placements, Summary summary) {
   /** 单个包最多携带的放置数量（防止异常包打爆客户端）。 */
   public static final int MAX_PLACEMENTS = 256;
   /** 要素 tag 的最大长度。 */
   private static final int MAX_TAG_LEN = 64;

   public SolvePlanPacket {
      placements = placements == null ? List.of() : List.copyOf(placements);
      summary = summary == null ? Summary.EMPTY : summary;
   }

   /**
    * 一个待放置的要素。
    *
    * @param q 棋盘列坐标（axial）
    * @param r 棋盘行坐标（axial）
    * @param tag 要素 tag
    * @param synthesized 该要素是否需要现场合成（true=要消耗墨水）
    */
   public record Placement(int q, int r, String tag, boolean synthesized) {
      public Placement {
         if (tag != null && tag.length() > MAX_TAG_LEN) {
            tag = tag.substring(0, MAX_TAG_LEN);
         }
      }
   }

   /**
    * 汇总统计（用于角标面板）。
    *
    * @param placeCount 放置步数
    * @param combineCount 合成步数
    * @param distinctAspects 去重后的要素种类数
    * @param totalAspects 要素总消耗数
    * @param inkCost 墨水消耗（= 合成步数）
    * @param elapsedMs 解算耗时
    */
   public record Summary(
      int placeCount, int combineCount, int distinctAspects, int totalAspects, int inkCost, long elapsedMs
   ) {
      public static final Summary EMPTY = new Summary(0, 0, 0, 0, 0, 0L);

      public int totalSteps() {
         return this.placeCount + this.combineCount;
      }
   }

   /** 空计划。 */
   public static SolvePlanPacket empty() {
      return new SolvePlanPacket(List.of(), Summary.EMPTY);
   }

   public boolean isEmpty() {
      return this.placements.isEmpty();
   }

   /** 供调试/日志使用的紧凑摘要。 */
   public String describe() {
      return this.summary.placeCount() + " 放置 + " + this.summary.combineCount() + " 合成, " + this.placements.size() + " 个格子";
   }

   /** 防御性拷贝，供网络编码使用。 */
   public List<Placement> placementsView() {
      return Collections.unmodifiableList(new ArrayList<>(this.placements));
   }

   // ===== 网络编解码 =====

   public static void encode(SolvePlanPacket packet, FriendlyByteBuf buf) {
      List<Placement> ps = packet.placements();
      int n = Math.min(ps.size(), MAX_PLACEMENTS);
      buf.writeVarInt(n);

      for (int i = 0; i < n; i++) {
         Placement p = ps.get(i);
         buf.writeVarInt(p.q());
         buf.writeVarInt(p.r());
         buf.writeUtf(p.tag() == null ? "" : p.tag(), MAX_TAG_LEN);
         buf.writeBoolean(p.synthesized());
      }

      Summary s = packet.summary();
      buf.writeVarInt(s.placeCount());
      buf.writeVarInt(s.combineCount());
      buf.writeVarInt(s.distinctAspects());
      buf.writeVarInt(s.totalAspects());
      buf.writeVarInt(s.inkCost());
      buf.writeVarLong(s.elapsedMs());
   }

   public static SolvePlanPacket decode(FriendlyByteBuf buf) {
      int n = buf.readVarInt();
      if (n < 0 || n > MAX_PLACEMENTS) {
         throw new IllegalArgumentException("非法放置数量: " + n);
      }

      List<Placement> ps = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         int q = buf.readVarInt();
         int r = buf.readVarInt();
         String tag = buf.readUtf(MAX_TAG_LEN);
         boolean synthesized = buf.readBoolean();
         ps.add(new Placement(q, r, tag, synthesized));
      }

      Summary s = new Summary(
         buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong()
      );
      return new SolvePlanPacket(ps, s);
   }

   public static void handle(SolvePlanPacket packet, Supplier<Context> supplier) {
      Context ctx = supplier.get();
      ctx.enqueueWork(() -> {
         Minecraft.getInstance().execute(() -> SolvePreviewOverlay.accept(packet));
      });
      ctx.setPacketHandled(true);
   }

   /** 服务端 → 客户端发送。 */
   public static void sendTo(ServerPlayer player, SolvePlanPacket packet) {
      if (player != null && packet != null) {
         Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
      }
   }

   /**
    * 1.0.8：通知客户端清掉预览。
    *
    * <p>新一轮解算开始时调用 —— 否则上一次成功的预览会一直挂着，
    * 和这一轮的建议卡叠在一起。</p>
    *
    * <p>用「空包」当清除信号： placements 为空 = 没有可预览的内容，
    * 客户端的 {@code accept} 本来就会把空计划视为「清除」。</p>
    */
   public static void sendClearTo(ServerPlayer player) {
      if (player == null) {
         return;
      }

      // 摘要全 0 —— 客户端看到没有 placement 就不会画任何东西。
      SolvePlanPacket empty = new SolvePlanPacket(
         List.of(),
         new SolvePlanPacket.Summary(0, 0, 0, 0, 0, 0L)
      );
      Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), empty);
   }
}
