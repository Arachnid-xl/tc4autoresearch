package com.github.tc4auto.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Network {
   /**
    * 1.0.11：channel 协议版本从 1.1.0 升到 1.2.0。
    *
    * <p><b>为什么必须升</b>：1.0.11 新增了 {@link SolveTracePacket}
    * （服务端 → 客户端的新包 id）。Forge 的 {@code SimpleChannel} 按注册顺序
    * 分配包 id，新包追加在末尾不影响既有 id；但<b>老客户端根本不认识这个新 id</b>，
    * 一旦服务端往老客户端发轨迹包就会出问题。
    *
    * <p>Forge 的连接握手会比对两端的 channel 版本字符串，<b>不一致就拒绝连接</b> ——
    * 这正是我们要的行为：1.0.11 与 1.0.10 的客户端/服务端不能混装。
    * 顺带也保护了 {@link RequestAutoSolvePacket} 的 goalId 新字段
    * （包内的 protocolVersion 只能兼容「同版本客户端」，跨版本本来就该拦）。</p>
    */
   private static final String PROTOCOL = "1.2.0";
   // 1.0.11：ResourceLocation(String) 已标记为待删除（forRemoval）——
   // 改用 ResourceLocation.fromNamespaceAndPath，它在 1.20.1 里是稳定 API。
   public static final ResourceLocation CHANNEL_ID = ResourceLocation.fromNamespaceAndPath("tc4auto", "main");
   public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(CHANNEL_ID, () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
   private static int nextId = 0;

   private Network() {
   }

   public static void register() {
      CHANNEL.registerMessage(
         nextId++, RequestAutoSolvePacket.class, RequestAutoSolvePacket::encode, RequestAutoSolvePacket::decode, RequestAutoSolvePacket::handle
      );
      CHANNEL.registerMessage(nextId++, SolverToastPacket.class, SolverToastPacket::encode, SolverToastPacket::decode, SolverToastPacket::handle);
      // 1.0.8：解算结果预览（服务端 → 客户端）。
      CHANNEL.registerMessage(nextId++, SolvePlanPacket.class, SolvePlanPacket::encode, SolvePlanPacket::decode, SolvePlanPacket::handle);
      // 1.0.8：解题建议卡（服务端 → 客户端）。
      CHANNEL.registerMessage(nextId++, SolveAdvicePacket.class, SolveAdvicePacket::encode, SolveAdvicePacket::decode, SolveAdvicePacket::handle);
      // 1.0.9：切换持续研究模式（客户端 → 服务端）。
      // 追加在末尾 —— SimpleChannel 按注册顺序分配 id，追加不会打乱既有 id。
      CHANNEL.registerMessage(nextId++, ToggleContinuousPacket.class, ToggleContinuousPacket::encode, ToggleContinuousPacket::decode, ToggleContinuousPacket::handle);
      // 1.0.11：解算轨迹回放数据（服务端 → 客户端）。
      CHANNEL.registerMessage(nextId++, SolveTracePacket.class, SolveTracePacket::encode, SolveTracePacket::decode, SolveTracePacket::handle);
      // 1.0.11：研究门禁状态同步（服务端 → 客户端）。
      // 客户端靠它决定「求解模式」按钮要不要显示 —— 未解锁时不显示。
      CHANNEL.registerMessage(nextId++, GateStatePacket.class, GateStatePacket::encode, GateStatePacket::decode, GateStatePacket::handle);
   }
}
