package com.github.tc4auto.client;

import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.network.RequestAutoSolvePacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 1.0.11：<b>解算请求包编解码自检</b>。
 *
 * <p><b>为什么要单独自检这一块</b>：协议版本兼容是这个包最容易出错的地方。
 * 三个版本的包体布局各不相同：</p>
 *
 * <table border="1">
 *   <caption>包体布局</caption>
 *   <tr><th>版本</th><th>布局</th></tr>
 *   <tr><td>1（1.0.7）</td><td>varint version</td></tr>
 *   <tr><td>2（1.0.8）</td><td>varint version + utf modeId</td></tr>
 *   <tr><td>3（1.0.11）</td><td>varint version + utf modeId + utf goalId</td></tr>
 * </table>
 *
 * <p>如果 {@code decode} 无条件读两个 utf，版本 1 的包就会读越界 ——
 * 表现为「老客户端一按 V 就掉线」，在联机环境里极难排查。
 * 这个 bug 已经真实发生过一次，这里用回归测试把它钉死。</p>
 *
 * <p><b>不需要 Minecraft 运行时</b>：{@link FriendlyByteBuf} 只是 netty
 * {@link ByteBuf} 的一层薄封装，构造它不需要引导整个游戏的注册表。
 * 跑这个自检不会加载任何方块/物品注册。</p>
 */
public final class PacketCheck {
   private PacketCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[PacketCheck] PASS - all checks green");
      } else {
         System.out.println("[PacketCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkVersion1(failures);
      checkVersion2(failures);
      checkVersion3(failures);
      checkRoundTrip(failures);
      checkSemanticFallback(failures);

      return failures;
   }

   /**
    * 版本 1（1.0.7）：包里<b>只有</b> varint version。
    *
    * <p>解码时必须<b>不能</b>去读 modeId —— 那两个字节根本不存在。
    * 读越界 → {@link IndexOutOfBoundsException} → 客户端掉线。</p>
    */
   private static void checkVersion1(List<String> failures) {
      ByteBuf raw = Unpooled.buffer();

      try {
         FriendlyByteBuf buf = new FriendlyByteBuf(raw);
         buf.writeVarInt(1);

         RequestAutoSolvePacket p = RequestAutoSolvePacket.decode(buf);

         if (p.protocolVersion() != 1) {
            failures.add("PacketCheck v1: 版本号应为 1，实际 " + p.protocolVersion());
         }

         if (p.mode() != SolveMode.DEFAULT) {
            failures.add("PacketCheck v1: 应回退到默认档位，实际 " + p.mode());
         }

         if (p.goal() != SolveGoal.DEFAULT) {
            failures.add("PacketCheck v1: 应回退到默认目标，实际 " + p.goal());
         }
      } catch (Throwable t) {
         failures.add("PacketCheck v1: 解码版本 1 的包时抛异常（老客户端会掉线）: " + t);
      } finally {
         raw.release();
      }
   }

   /**
    * 版本 2（1.0.8）：varint version + utf modeId，<b>没有</b> goalId。
    */
   private static void checkVersion2(List<String> failures) {
      ByteBuf raw = Unpooled.buffer();

      try {
         FriendlyByteBuf buf = new FriendlyByteBuf(raw);
         buf.writeVarInt(2);
         buf.writeUtf(SolveMode.ULTRA.id(), 32);

         RequestAutoSolvePacket p = RequestAutoSolvePacket.decode(buf);

         if (p.protocolVersion() != 2) {
            failures.add("PacketCheck v2: 版本号应为 2，实际 " + p.protocolVersion());
         }

         if (p.mode() != SolveMode.ULTRA) {
            failures.add("PacketCheck v2: 档位应解析为 ULTRA，实际 " + p.mode());
         }

         if (p.goal() != SolveGoal.DEFAULT) {
            failures.add("PacketCheck v2: 无 goalId 语义时应回退到默认目标，实际 " + p.goal());
         }
      } catch (Throwable t) {
         failures.add("PacketCheck v2: 解码版本 2 的包时抛异常: " + t);
      } finally {
         raw.release();
      }
   }

   /**
    * 版本 3（1.0.11）：三个字段全在。
    */
   private static void checkVersion3(List<String> failures) {
      ByteBuf raw = Unpooled.buffer();

      try {
         FriendlyByteBuf buf = new FriendlyByteBuf(raw);
         buf.writeVarInt(3);
         buf.writeUtf(SolveMode.MAX.id(), 32);
         buf.writeUtf(SolveGoal.ECONOMY.id(), 32);

         RequestAutoSolvePacket p = RequestAutoSolvePacket.decode(buf);

         if (p.protocolVersion() != 3) {
            failures.add("PacketCheck v3: 版本号应为 3，实际 " + p.protocolVersion());
         }

         if (p.mode() != SolveMode.MAX) {
            failures.add("PacketCheck v3: 档位应解析为 MAX，实际 " + p.mode());
         }

         if (p.goal() != SolveGoal.ECONOMY) {
            failures.add("PacketCheck v3: 目标应解析为 ECONOMY，实际 " + p.goal());
         }
      } catch (Throwable t) {
         failures.add("PacketCheck v3: 解码版本 3 的包时抛异常: " + t);
      } finally {
         raw.release();
      }
   }

   /**
    * 当前版本的编解码往返。
    */
   private static void checkRoundTrip(List<String> failures) {
      ByteBuf raw = Unpooled.buffer();

      try {
         RequestAutoSolvePacket src = new RequestAutoSolvePacket(SolveMode.PRO.id(), SolveGoal.CONNECTIVITY.id());
         RequestAutoSolvePacket.encode(src, new FriendlyByteBuf(raw));

         RequestAutoSolvePacket p = RequestAutoSolvePacket.decode(new FriendlyByteBuf(raw));

         if (p.mode() != SolveMode.PRO) {
            failures.add("PacketCheck 往返: 档位丢失，实际 " + p.mode());
         }

         if (p.goal() != SolveGoal.CONNECTIVITY) {
            failures.add("PacketCheck 往返: 目标丢失，实际 " + p.goal());
         }
      } catch (Throwable t) {
         failures.add("PacketCheck 往返: 编解码抛异常: " + t);
      } finally {
         raw.release();
      }
   }

   /**
    * 语义兜底：空 / 未知的 id 必须归一到默认值，不能 NPE。
    */
   private static void checkSemanticFallback(List<String> failures) {
      RequestAutoSolvePacket empty = new RequestAutoSolvePacket(3, "", "");

      if (empty.mode() != SolveMode.DEFAULT) {
         failures.add("PacketCheck 兜底: 空 modeId 应归一到默认档位");
      }

      if (empty.goal() != SolveGoal.DEFAULT) {
         failures.add("PacketCheck 兜底: 空 goalId 应归一到默认目标");
      }

      RequestAutoSolvePacket bogus = new RequestAutoSolvePacket(3, "not_a_mode", "not_a_goal");

      if (bogus.mode() != SolveMode.DEFAULT) {
         failures.add("PacketCheck 兜底: 未知 modeId 应归一到默认档位");
      }

      if (bogus.goal() != SolveGoal.DEFAULT) {
         failures.add("PacketCheck 兜底: 未知 goalId 应归一到默认目标");
      }
   }
}
