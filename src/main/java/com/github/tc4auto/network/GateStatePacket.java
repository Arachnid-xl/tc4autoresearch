package com.github.tc4auto.network;

import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.NetworkEvent.Context;

/**
 * 1.0.11：<b>研究门禁状态同步</b>（服务端 → 客户端）。
 *
 * <p><b>为什么需要这个包</b>：门禁判定必须留在服务端
 * （见 {@code ResearchGate.isUnlocked} —— 解算状态、玩家身份、研究进度
 * 全部只在服务端权威）。但客户端需要知道「我现在能不能用这个模组」，
 * 才能决定：</p>
 * <ul>
 *   <li>研究台上的「求解模式」浮层按钮<b>要不要显示</b>；</li>
 *   <li>即便玩家用别的方式打开了模式选择界面，也得给出「未解锁」的提示，
 *       而不是让他在一个用不了的功能里空转。</li>
 * </ul>
 *
 * <p><b>为什么不干脆让客户端自己读研究数据</b>：本体的
 * {@code PlayerKnowledge} 是<b>服务端</b>的存档数据，客户端拿不到。
 * 所以只能由服务端把结论告诉客户端。</p>
 *
 * <p><b>这个包只是"给 UI 用的提示"</b>：客户端拿到的 {@code unlocked}
 * <b>不能</b>用来决定能不能解算 —— 真正按下 V 时，
 * 服务端仍然会用 {@code ResearchGate.isUnlocked} 重新判一次。
 * 客户端这份状态只是为了让 UI 表现正确，不是授权凭证。</p>
 *
 * <p><b>协议</b>：本包是 1.0.11 新增的包 id，追加在注册序列末尾。
 * 由于 channel 协议版本已经是 {@code 1.2.0}，1.0.10 客户端本来就连不上，
 * 不存在新旧客户端混装的问题。</p>
 */
public record GateStatePacket(boolean unlocked, boolean gateConfigured, String[] missingKeys) {
   private static final int MAX_MISSING = 16;
   private static final int MAX_KEY_LEN = 128;

   public GateStatePacket {
      missingKeys = missingKeys == null ? new String[0] : missingKeys;
   }

   public static void encode(GateStatePacket p, FriendlyByteBuf buf) {
      buf.writeBoolean(p.unlocked);
      buf.writeBoolean(p.gateConfigured);
      int n = Math.min(p.missingKeys.length, MAX_MISSING);
      buf.writeByte(n);

      for (int i = 0; i < n; i++) {
         String k = p.missingKeys[i] == null ? "" : p.missingKeys[i];
         buf.writeUtf(k.length() > MAX_KEY_LEN ? k.substring(0, MAX_KEY_LEN) : k, MAX_KEY_LEN);
      }
   }

   public static GateStatePacket decode(FriendlyByteBuf buf) {
      boolean unlocked = buf.readBoolean();
      boolean configured = buf.readBoolean();
      int n = buf.readByte();

      if (n < 0 || n > MAX_MISSING) {
         throw new IllegalArgumentException("非法门禁缺失条目数: " + n);
      }

      String[] missing = new String[n];

      for (int i = 0; i < n; i++) {
         missing[i] = buf.readUtf(MAX_KEY_LEN);
      }

      return new GateStatePacket(unlocked, configured, missing);
   }

   public static void handle(GateStatePacket packet, Supplier<Context> supplier) {
      Context ctx = supplier.get();
      ctx.enqueueWork(
         () -> {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player != null) {
               com.github.tc4auto.client.GateState.set(
                  packet.unlocked(), packet.gateConfigured(), packet.missingKeys()
               );
            }
         }
      );
      ctx.setPacketHandled(true);
   }

   public void sendTo(ServerPlayer player) {
      Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
   }
}
