package com.github.tc4auto.network;

import com.github.tc4auto.AutoResearchService;
import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

/**
 * 客户端 → 服务端：请求自动解算。
 *
 * <p>1.0.8 重大修复：<b>档位随包传递</b>。</p>
 *
 * <p>1.0.7 的包只带 {@code protocolVersion}，服务端 {@code AutoResearchService.start()}
 * 读的是<b>服务端自己的全局状态</b> {@code TC4AutoResearch.mode()}。
 * 客户端在 {@code ModeSelectScreen} 里切档位只改客户端内存，从不发包 ——
 * 单机（客户端/服务端同一 JVM）碰巧生效，<b>联机时服务端永远用默认档（PRO）</b>，
 * 玩家精心选的「极奢」形同虚设。</p>
 *
 * <p>1.0.11：<b>目标（goal）也随包传递</b> —— 理由同上：
 * 联机时客户端选的目标必须能到服务端，否则目标旋钮形同虚设。
 * 协议版本从 2 升到 3；仍接受版本 1（无 modeId 语义）和版本 2（有 modeId、无 goalId）
 * 的包 —— 旧客户端回退到服务端默认目标。</p>
 */
public record RequestAutoSolvePacket(int protocolVersion, String modeId, String goalId) {
   /** 当前协议版本。 */
   public static final int CURRENT_VERSION = 3;
   /** 最低支持版本（含）。 */
   public static final int MIN_SUPPORTED_VERSION = 1;
   /** 最高支持版本（含）。 */
   public static final int MAX_SUPPORTED_VERSION = 3;
   /** modeId 字段的最大长度（UTF 编码，带长度前缀）。 */
   private static final int MAX_MODE_ID_LEN = 32;

   /** 构造：使用当前协议版本 + 指定档位 + 指定目标。 */
   public RequestAutoSolvePacket(String modeId, String goalId) {
      this(CURRENT_VERSION, modeId, goalId);
   }

   /** 构造：使用当前协议版本 + 指定档位 + 默认目标。 */
   public RequestAutoSolvePacket(String modeId) {
      this(CURRENT_VERSION, modeId, SolveGoal.DEFAULT.id());
   }

   /** 构造：使用当前协议版本 + 默认档位 + 默认目标。 */
   public RequestAutoSolvePacket() {
      this(CURRENT_VERSION, SolveMode.DEFAULT.id(), SolveGoal.DEFAULT.id());
   }

   /**
    * 从包内解析档位。
    *
    * <p>协议版本 1 的包没有 modeId 语义（字段为空串）→ 返回默认档。
    * 未知档位 id 也返回默认档（{@link SolveMode#byId} 的既有行为），
    * 保证恶意/异常输入不会导致 NPE。</p>
    */
   public SolveMode mode() {
      if (this.protocolVersion < 2 || this.modeId == null || this.modeId.isEmpty()) {
         return SolveMode.DEFAULT;
      }

      return SolveMode.byId(this.modeId);
   }

   /**
    * 1.0.11：从包内解析目标。
    *
    * <p>协议版本 &lt; 3 的包没有 goalId 语义 → 返回默认目标。</p>
    */
   public SolveGoal goal() {
      if (this.protocolVersion < 3 || this.goalId == null || this.goalId.isEmpty()) {
         return SolveGoal.DEFAULT;
      }

      return SolveGoal.byId(this.goalId);
   }

   public static void encode(RequestAutoSolvePacket packet, FriendlyByteBuf buf) {
      buf.writeVarInt(packet.protocolVersion());
      buf.writeUtf(packet.modeId() == null ? "" : packet.modeId(), MAX_MODE_ID_LEN);
      buf.writeUtf(packet.goalId() == null ? "" : packet.goalId(), MAX_MODE_ID_LEN);
   }

   /**
    * 解码。
    *
    * <p><b>必须按协议版本条件读取</b> —— 三个版本的包体布局不同：</p>
    * <table border="1">
    *   <caption>各版本的包体布局</caption>
    *   <tr><th>版本</th><th>布局</th></tr>
    *   <tr><td>1（1.0.7）</td><td>varint version</td></tr>
    *   <tr><td>2（1.0.8）</td><td>varint version + utf modeId</td></tr>
    *   <tr><td>3（1.0.11）</td><td>varint version + utf modeId + utf goalId</td></tr>
    * </table>
    *
    * <p>如果无条件读两个 utf，遇到版本 1 的包就会读越界
    * （{@link IndexOutOfBoundsException}）—— Forge 会把它变成一次
    * 连接断开，表现为「老客户端一按 V 就掉线」，很难排查。</p>
    */
   public static RequestAutoSolvePacket decode(FriendlyByteBuf buf) {
      int version = buf.readVarInt();
      String modeId = version >= 2 ? buf.readUtf(MAX_MODE_ID_LEN) : "";
      String goalId = version >= 3 ? buf.readUtf(MAX_MODE_ID_LEN) : "";
      return new RequestAutoSolvePacket(version, modeId, goalId);
   }

   public static void handle(RequestAutoSolvePacket packet, Supplier<Context> supplier) {
      Context ctx = supplier.get();
      ctx.enqueueWork(() -> {
         if (packet.protocolVersion() >= MIN_SUPPORTED_VERSION && packet.protocolVersion() <= MAX_SUPPORTED_VERSION) {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
               // 关键：按【包内】档位和目标执行，而不是服务端全局状态。
               AutoResearchService.start(player, packet.mode(), packet.goal());
            }
         } else {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
               player.sendSystemMessage(Component.literal(
                  "[TC4Auto] 自动解锁请求协议版本不匹配（客户端=" + packet.protocolVersion()
                     + "，服务端支持 " + MIN_SUPPORTED_VERSION + ".." + MAX_SUPPORTED_VERSION + "），已拒绝。请升级或降级 mod。"
               ));
            }
         }
      });
      ctx.setPacketHandled(true);
   }
}
