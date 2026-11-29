package com.github.tc4auto.network;

import com.github.tc4auto.client.SoundFx;
import com.github.tc4auto.solver.SolverDiagnostics;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.NetworkEvent.Context;

public record SolverToastPacket(
   SolverToastPacket.Kind kind, String titleKey, String bodyKey, String[] titleArgs, String[] bodyArgs, String[] diagKeys, String[] diagArgs
) {
   private static final int MAX_ARGS = 4;
   private static final int MAX_ARG_LEN = 128;
   private static final int MAX_DIAG = 12;

   public SolverToastPacket {
      titleKey = titleKey == null ? "" : titleKey;
      bodyKey = bodyKey == null ? "" : bodyKey;
      titleArgs = titleArgs == null ? new String[0] : titleArgs;
      bodyArgs = bodyArgs == null ? new String[0] : bodyArgs;
      diagKeys = diagKeys == null ? new String[0] : diagKeys;
      diagArgs = diagArgs == null ? new String[0] : diagArgs;
   }

   public SolverToastPacket(SolverToastPacket.Kind kind, String titleKey, String bodyKey, String[] titleArgs, String[] bodyArgs) {
      this(kind, titleKey, bodyKey, titleArgs, bodyArgs, new String[0], new String[0]);
   }

   public static SolverToastPacket success(Msg.Text title) {
      return of(SolverToastPacket.Kind.SUCCESS, title, null);
   }

   public static SolverToastPacket failure(Msg.Text title) {
      return of(SolverToastPacket.Kind.FAILURE, title, null);
   }

   public static SolverToastPacket progress(Msg.Text title) {
      return of(SolverToastPacket.Kind.PROGRESS, title, null);
   }

   public static SolverToastPacket failure(Msg.Text title, SolverDiagnostics.Diagnosis d) {
      if (d == null) {
         return of(SolverToastPacket.Kind.FAILURE, title, null);
      }

      List<SolverDiagnostics.Finding> items = d.displayable();
      String[] keys = new String[items.size()];
      String[] args = new String[items.size()];

      for (int i = 0; i < items.size(); i++) {
         SolverDiagnostics.Finding f = items.get(i);
         keys[i] = f.langKey();
         args[i] = f.detail() == null ? "" : f.detail();
      }

      return new SolverToastPacket(
         SolverToastPacket.Kind.FAILURE,
         title == null ? "" : title.key(),
         "",
         title == null ? new String[0] : stringify(title.args()),
         new String[0],
         keys,
         args
      );
   }

   public static SolverToastPacket of(SolverToastPacket.Kind kind, Msg.Text title, Msg.Text body) {
      return new SolverToastPacket(
         kind,
         title == null ? "" : title.key(),
         body == null ? "" : body.key(),
         title == null ? new String[0] : stringify(title.args()),
         body == null ? new String[0] : stringify(body.args())
      );
   }

   private static String[] stringify(Object[] args) {
      if (args != null && args.length != 0) {
         String[] out = new String[args.length];

         for (int i = 0; i < args.length; i++) {
            out[i] = String.valueOf(args[i]);
         }

         return out;
      } else {
         return new String[0];
      }
   }

   public static void encode(SolverToastPacket p, FriendlyByteBuf buf) {
      buf.writeEnum(p.kind);
      buf.writeUtf(p.titleKey, 96);
      buf.writeUtf(p.bodyKey, 96);
      writeArgs(buf, p.titleArgs);
      writeArgs(buf, p.bodyArgs);
      int n = Math.min(p.diagKeys.length, 12);
      buf.writeByte(n);

      for (int i = 0; i < n; i++) {
         buf.writeUtf(p.diagKeys[i] == null ? "" : p.diagKeys[i], 96);
         String a = p.diagArgs[i] == null ? "" : p.diagArgs[i];
         buf.writeUtf(a.length() > 128 ? a.substring(0, 128) : a, 128);
      }
   }

   private static void writeArgs(FriendlyByteBuf buf, String[] args) {
      buf.writeByte(args.length);

      for (String a : args) {
         buf.writeUtf(a, 128);
      }
   }

   private static String[] readArgs(FriendlyByteBuf buf) {
      int n = buf.readByte();
      if (n >= 0 && n <= 4) {
         String[] out = new String[n];

         for (int i = 0; i < n; i++) {
            out[i] = buf.readUtf(128);
         }

         return out;
      } else {
         return new String[0];
      }
   }

   public static SolverToastPacket decode(FriendlyByteBuf buf) {
      SolverToastPacket.Kind kind = (SolverToastPacket.Kind)buf.readEnum(SolverToastPacket.Kind.class);
      String titleKey = buf.readUtf(96);
      String bodyKey = buf.readUtf(96);
      String[] titleArgs = readArgs(buf);
      String[] bodyArgs = readArgs(buf);
      int dn = buf.readByte();
      if (dn >= 0 && dn <= 12) {
         String[] diagKeys = new String[dn];
         String[] diagArgs = new String[dn];

         for (int i = 0; i < dn; i++) {
            diagKeys[i] = buf.readUtf(96);
            diagArgs[i] = buf.readUtf(128);
         }

         return new SolverToastPacket(kind, titleKey, bodyKey, titleArgs, bodyArgs, diagKeys, diagArgs);
      } else {
         throw new IllegalArgumentException("非法诊断行数: " + dn);
      }
   }

   public static void handle(SolverToastPacket packet, Supplier<Context> supplier) {
      Context ctx = supplier.get();
      ctx.enqueueWork(
         () -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
               Component title = packet.titleKey.isEmpty()
                  ? Component.empty()
                  : (packet.titleArgs.length == 0 ? Component.translatable(packet.titleKey) : Component.translatable(packet.titleKey, (Object[])packet.titleArgs));
               Component body = packet.bodyKey.isEmpty()
                  ? Component.empty()
                  : (packet.bodyArgs.length == 0 ? Component.translatable(packet.bodyKey) : Component.translatable(packet.bodyKey, (Object[])packet.bodyArgs));
               Component full = (Component)(packet.bodyKey.isEmpty() ? title : title.copy().append("\n§7").append(body));
               Component diagBlock = renderDiagnostics(packet);
               Component shown = (Component)(diagBlock == null ? full : full.copy().append("\n").append(diagBlock));
               switch (packet.kind) {
                  case SUCCESS:
                     mc.player.sendSystemMessage(prefixed(shown));
                     mc.gui.setOverlayMessage(title, false);
                     SoundFx.solveDone();
                     break;
                  case FAILURE:
                     mc.player.sendSystemMessage(Component.literal("§c").append(shown));
                     SoundFx.solveFail();
                     break;
                  case PROGRESS:
                     mc.player.sendSystemMessage(prefixed(shown));
               }
            }
         }
      );
      ctx.setPacketHandled(true);
   }

   private static Component renderDiagnostics(SolverToastPacket packet) {
      if (packet.diagKeys != null && packet.diagKeys.length != 0) {
         Component out = Component.empty();

         for (int i = 0; i < packet.diagKeys.length; i++) {
            String key = packet.diagKeys[i];
            if (key != null && !key.isEmpty()) {
               String arg = i < packet.diagArgs.length ? packet.diagArgs[i] : null;
               Component line = arg != null && !arg.isEmpty() ? Component.translatable(key, new Object[]{arg}) : Component.translatable(key);
               out = out.copy().append("§8 • §7").append(line);
               if (i < packet.diagKeys.length - 1) {
                  out = out.copy().append("\n");
               }
            }
         }

         return out.getString().isEmpty() ? null : out;
      } else {
         return null;
      }
   }

   private static Component prefixed(Component c) {
      return Component.literal("§7[§6TC4Auto§7] §r").append(c);
   }

   public void sendTo(ServerPlayer player) {
      Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
   }

   public enum Kind {
      SUCCESS,
      FAILURE,
      PROGRESS;
   }
}
