package com.github.tc4auto.network;

import com.github.tc4auto.service.ContinuousMode;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

/**
 * 客户端 → 服务端：切换「持续研究」模式。
 *
 * <p>1.0.9 新增。客户端按 <b>Shift+V</b> 时发这个包，
 * 服务端切换该玩家的持续模式状态并回一条提示。</p>
 *
 * <p><b>为什么状态放服务端</b>：解算是否正在进行、研究台上有没有笔记、
 * 笔记是不是已完成 —— 这些都只有服务端知道。客户端只知道「我按了键」，
 * 真正的「能不能起解」必须由服务端判断。</p>
 *
 * <p><b>协议版本</b>：本包是<b>新增</b>的独立包，不复用
 * {@link RequestAutoSolvePacket} —— 那样会让老客户端在解码时直接崩。
 * Forge 的 SimpleChannel 按注册顺序分配 id，新增包追加在末尾即可，
 * 老客户端不认识的 id 会被安全忽略。</p>
 */
public record ToggleContinuousPacket(int protocolVersion) {
   /** 当前协议版本。 */
   public static final int CURRENT_VERSION = 1;
   /** 最低支持版本（含）。 */
   public static final int MIN_SUPPORTED_VERSION = 1;
   /** 最高支持版本（含）。 */
   public static final int MAX_SUPPORTED_VERSION = 1;

   public ToggleContinuousPacket() {
      this(CURRENT_VERSION);
   }

   public static void encode(ToggleContinuousPacket packet, FriendlyByteBuf buf) {
      buf.writeVarInt(packet.protocolVersion());
   }

   public static ToggleContinuousPacket decode(FriendlyByteBuf buf) {
      return new ToggleContinuousPacket(buf.readVarInt());
   }

   public static void handle(ToggleContinuousPacket packet, Supplier<Context> supplier) {
      Context ctx = supplier.get();
      ctx.enqueueWork(() -> {
         if (packet.protocolVersion() < MIN_SUPPORTED_VERSION || packet.protocolVersion() > MAX_SUPPORTED_VERSION) {
            return;
         }

         ServerPlayer player = ctx.getSender();
         if (player != null) {
            ContinuousMode.toggle(player);
         }
      });
      ctx.setPacketHandled(true);
   }
}
