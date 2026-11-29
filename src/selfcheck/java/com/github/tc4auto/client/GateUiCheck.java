package com.github.tc4auto.client;

import com.github.tc4auto.network.GateStatePacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 1.0.11b：<b>研究门禁 UI 状态</b>的自检。
 *
 * <p>用户报的 bug 2：「没有研究出来之前研究台为什么还会有更换等级的按键」。
 * 修复方式是让客户端按服务端下发的门禁状态决定按钮显不显示。
 * 这块判据写错的后果：</p>
 * <ul>
 *   <li>放行太宽 → 门禁形同虚设（就是原来那个 bug）；</li>
 *   <li>放行太严 → 玩家研究完了按钮还不出现，看起来像 bug（比前者更糟，
 *       因为玩家会以为自己的研究没生效）。</li>
 * </ul>
 *
 * <p>另外还要验包体往返 —— 门禁状态是<b>按玩家</b>的，
 * 解出来变成别人的状态就是越权。</p>
 */
public final class GateUiCheck {
   private GateUiCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[GateUiCheck] PASS - all checks green");
      } else {
         System.out.println("[GateUiCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkLockedHidesButton(failures);
      checkUnlockedShowsButton(failures);
      checkNoGateShowsButton(failures);
      checkResetReturnsToLocked(failures);
      checkMissingListSurvives(failures);
      checkPacketRoundTrip(failures);
      checkPacketRejectsBadCount(failures);

      return failures;
   }

   private static void checkLockedHidesButton(List<String> failures) {
      GateState.reset();
      GateState.set(false, true, new String[]{"TC4AUTO_AUTOMATIC_RESEARCH"});

      if (GateState.canShowModeButton()) {
         failures.add("门禁未解锁时不应显示「求解模式」按钮");
      }
   }

   private static void checkUnlockedShowsButton(List<String> failures) {
      GateState.set(true, true, new String[0]);

      if (!GateState.canShowModeButton()) {
         failures.add("门禁已解锁时应显示「求解模式」按钮");
      }
   }

   /**
    * 没设门禁（配置里清单为空）→ 相当于没有门禁 → 必须显示，
    * 否则整合包作者清空门禁后玩家会发现自己用不了模组。
    */
   private static void checkNoGateShowsButton(List<String> failures) {
      GateState.set(true, false, new String[0]);

      if (!GateState.canShowModeButton()) {
         failures.add("未设门禁时应显示「求解模式」按钮");
      }
   }

   /**
    * 断线重连后的初始态必须是"锁定" —— 保守放行等于门禁漏防。
    */
   private static void checkResetReturnsToLocked(List<String> failures) {
      GateState.set(true, true, new String[0]);
      GateState.reset();

      if (GateState.canShowModeButton()) {
         failures.add("reset() 后应回到「未解锁」的保守初始态");
      }
   }

   private static void checkMissingListSurvives(List<String> failures) {
      GateState.set(false, true, new String[]{"A", "B"});
      List<String> missing = GateState.missing();

      if (missing.size() != 2 || !"A".equals(missing.get(0)) || !"B".equals(missing.get(1))) {
         failures.add("缺失条目列表不对: " + missing);
      }

      // 数组拷贝保护：外部改原数组不应影响内部状态。
      String[] src = new String[]{"X"};
      GateState.set(false, true, src);
      src[0] = "Y";

      if (!"X".equals(GateState.missing().get(0))) {
         failures.add("缺失条目列表没有做防御性拷贝");
      }
   }

   private static void checkPacketRoundTrip(List<String> failures) {
      GateStatePacket original = new GateStatePacket(false, true, new String[]{"TC4AUTO_AUTOMATIC_RESEARCH", "OTHER"});

      ByteBuf raw = Unpooled.buffer();
      FriendlyByteBuf buf = new FriendlyByteBuf(raw);
      GateStatePacket.encode(original, buf);

      FriendlyByteBuf readBuf = new FriendlyByteBuf(raw);
      GateStatePacket decoded = GateStatePacket.decode(readBuf);

      if (decoded.unlocked() != original.unlocked()) {
         failures.add("包往返：unlocked 不一致");
      }

      if (decoded.gateConfigured() != original.gateConfigured()) {
         failures.add("包往返：gateConfigured 不一致");
      }

      if (decoded.missingKeys().length != original.missingKeys().length) {
         failures.add("包往返：missingKeys 长度不一致");
      }

      for (int i = 0; i < Math.min(decoded.missingKeys().length, original.missingKeys().length); i++) {
         if (!decoded.missingKeys()[i].equals(original.missingKeys()[i])) {
            failures.add("包往返：missingKeys[" + i + "] 不一致: " + decoded.missingKeys()[i] + " != " + original.missingKeys()[i]);
         }
      }
   }

   /**
    * 恶意/损坏的包不能把客户端搞崩 —— 条目数必须校验。
    */
   private static void checkPacketRejectsBadCount(List<String> failures) {
      ByteBuf raw = Unpooled.buffer();
      FriendlyByteBuf buf = new FriendlyByteBuf(raw);
      buf.writeBoolean(true);
      buf.writeBoolean(true);
      buf.writeByte(99); // 超出上限

      try {
         FriendlyByteBuf readBuf = new FriendlyByteBuf(raw);
         GateStatePacket.decode(readBuf);
         failures.add("非法条目数（99）应被拒绝，但解码成功了");
      } catch (IllegalArgumentException e) {
         // 预期行为
      } catch (Exception e) {
         failures.add("非法条目数应抛 IllegalArgumentException，实际抛: " + e.getClass().getName());
      }
   }
}
