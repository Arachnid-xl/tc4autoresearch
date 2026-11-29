package com.github.tc4auto.network;

import com.github.tc4auto.client.SolveAdviceOverlay;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.PacketDistributor;

/**
 * 1.0.8：解题建议卡（服务端 → 客户端）。
 *
 * <p>1.0.7 的失败提示只有一行 toast：「解算失败：找不到连通路径」。
 * 玩家看完不知道该干什么。本包把<b>结构化的建议</b>发给客户端，
 * 让研究台上弹出一张卡片，明确告诉玩家：</p>
 * <ul>
 *   <li><b>问题是什么</b>（锚点不足 / 间距不够 / 缺原色 / 缺复合要素）；</li>
 *   <li><b>具体缺什么</b>（哪些要素、各缺几个）；</li>
 *   <li><b>怎么补</b>（合成路线 {@code A + B → C}，或「去扫描获取原色」）。</li>
 * </ul>
 *
 * <p><b>设计约束</b>：只传「lang key + 参数」，不传任何预渲染的字符串 ——
 * 这样客户端能用自己的语言包显示内容，联机时也不会出现语言错配。</p>
 */
public record SolveAdvicePacket(List<Line> lines, String headlineKey, String headlineArgs, String actionKey) {
   /** 最多携带的建议行数。 */
   public static final int MAX_LINES = 10;
   /** 单行文本的最大长度。 */
   private static final int MAX_TEXT_LEN = 256;

   public SolveAdvicePacket {
      lines = lines == null ? List.of() : List.copyOf(lines);
      headlineKey = headlineKey == null ? "" : headlineKey;
      headlineArgs = headlineArgs == null ? "" : headlineArgs;
      actionKey = actionKey == null ? "" : actionKey;
   }

   /**
    * 一条建议行。
    *
    * @param kind 行类型（决定图标与颜色）
    * @param textKey 本地化 key
    * @param args 参数（逗号分隔的字符串，或单个值）
    */
   public record Line(Kind kind, String textKey, String args) {
      public Line {
         textKey = textKey == null ? "" : textKey;
         args = args == null ? "" : args;
      }
   }

   /** 建议行类型。 */
   public enum Kind {
      /** 标题行（问题概述）。 */
      TITLE,
      /** 普通说明。 */
      INFO,
      /** 要素缺口。 */
      MISSING,
      /** 合成路线。 */
      ROUTE,
      /** 行动建议。 */
      ACTION
   }

   /**
    * 构建建议包。
    *
    * @param headlineKey 标题 lang key
    * @param headlineArg 标题参数
    * @param actionKey 行动建议 lang key（可为空）
    * @param lines 建议行
    */
   public static SolveAdvicePacket of(String headlineKey, String headlineArg, String actionKey, List<Line> lines) {
      return new SolveAdvicePacket(lines, headlineKey, headlineArg, actionKey);
   }

   public boolean isEmpty() {
      return this.lines.isEmpty() && this.headlineKey.isEmpty();
   }

   // ===== 网络编解码 =====

   public static void encode(SolveAdvicePacket packet, FriendlyByteBuf buf) {
      buf.writeUtf(packet.headlineKey(), 96);
      buf.writeUtf(packet.headlineArgs(), MAX_TEXT_LEN);
      buf.writeUtf(packet.actionKey(), 96);
      int n = Math.min(packet.lines().size(), MAX_LINES);
      buf.writeByte(n);

      for (int i = 0; i < n; i++) {
         Line l = packet.lines().get(i);
         buf.writeEnum(l.kind());
         buf.writeUtf(l.textKey(), 96);
         buf.writeUtf(l.args(), MAX_TEXT_LEN);
      }
   }

   public static SolveAdvicePacket decode(FriendlyByteBuf buf) {
      String headlineKey = buf.readUtf(96);
      String headlineArgs = buf.readUtf(MAX_TEXT_LEN);
      String actionKey = buf.readUtf(96);
      int n = buf.readByte();
      if (n < 0 || n > MAX_LINES) {
         throw new IllegalArgumentException("非法建议行数: " + n);
      }

      List<Line> lines = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         Kind kind = buf.readEnum(Kind.class);
         String key = buf.readUtf(96);
         String args = buf.readUtf(MAX_TEXT_LEN);
         lines.add(new Line(kind, key, args));
      }

      return new SolveAdvicePacket(lines, headlineKey, headlineArgs, actionKey);
   }

   public static void handle(SolveAdvicePacket packet, Supplier<Context> supplier) {
      Context ctx = supplier.get();
      ctx.enqueueWork(() -> Minecraft.getInstance().execute(() -> SolveAdviceOverlay.accept(packet)));
      ctx.setPacketHandled(true);
   }

   /** 服务端 → 客户端发送。 */
   public static void sendTo(ServerPlayer player, SolveAdvicePacket packet) {
      if (player != null && packet != null && !packet.isEmpty()) {
         Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
      }
   }

   /**
    * 1.0.8：通知客户端清掉建议卡。
    *
    * <p>新一轮解算开始时调用 —— 否则上一轮失败的建议卡会一直挂着，
    * 和这一轮的结果预览叠在一起。</p>
    */
   public static void sendClearTo(ServerPlayer player) {
      if (player == null) {
         return;
      }

      // 空包 = 清除信号（客户端 accept() 收到空包会 clear）。
      Network.CHANNEL.send(
         PacketDistributor.PLAYER.with(() -> player),
         new SolveAdvicePacket(List.of(), "", "", "")
      );
   }
}
