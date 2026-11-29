package com.github.tc4auto.service;

import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.SolverToastPacket;
import com.github.tc4auto.solver.SolveFailure;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import tc4revival.aspect.AspectCatalog;
import tc4revival.aspect.TCAspects;
import tc4revival.content.ResearchTableBlockEntity;
import tc4revival.content.ResearchTableMenu;
import tc4revival.research.KnowledgeSavedData;
import tc4revival.research.PlayerKnowledge;
import tc4revival.research.ResearchNote;
import tc4revival.research.ResearchNote.Cell;

public final class GateCheck {
   private GateCheck() {
   }

   public static GateCheck.Context validate(ServerPlayer player) {
      SolveFailure.Code reject = check(player);
      if (reject != null) {
         if (reject == SolveFailure.Code.RESEARCH_NOT_UNLOCKED) {
            // 1.0.11：门禁未通过 —— 把「还差哪条研究」写进提示里，
            // 玩家不用去翻手册目录猜。
            java.util.List<String> missing = ResearchGate.missing(player);
            player.sendSystemMessage(
               missing.isEmpty()
                  ? Msg.gateRejected(reject)
                  : Msg.researchGateLocked(describeMissing(missing))
            );
         } else {
            player.sendSystemMessage(Msg.gateRejected(reject));
         }

         return null;
      }

      ResearchTableBlockEntity table = ((ResearchTableMenu)player.containerMenu).table();
      AspectCatalog catalog = TCAspects.catalog();
      Optional<ResearchNote> noteOpt = NoteReader.readFrom(table, catalog);
      ResearchNote note = noteOpt.orElseThrow();
      if (LegacyNote.isLegacyKey(note.key())) {
         TC4AutoResearch.LOGGER.info("[TC4Auto] 笔记 {} 为旧版密钥格式，启用崩溃绕过模式", note.key());
      }

      KnowledgeSavedData data = KnowledgeSavedData.get(player.getServer());
      PlayerKnowledge snap = (PlayerKnowledge)data.snapshot(player.getUUID()).orElseThrow(() -> new IllegalStateException("KNOWLEDGE_UNAVAILABLE"));
      return new GateCheck.Context(table, catalog, data, note, snap);
   }

   public static SolveFailure.Code check(ServerPlayer player) {
      // 1.0.9：<b>不再要求原版 1.7.10 模组在场</b>。
      //
      // 移除这条门禁的依据（1.0.9 逐条核查）：
      //   1) 旧模组 TCAutoResearchByEmil 是 1.7.10 时代的产物 —— 无 mods.toml，
      //      mixin 引用 cpw.mods.fml.* / thaumcraft.common.*，
      //      这些类在 1.20.1 里根本不存在 → 旧模组在现代本体上本来就跑不起来；
      //   2) 本体 TC4 完全不引用旧模组（扫过 jar 内全部 class，0 命中）；
      //   3) 我们自己的代码 0 处引用旧模组 —— 算法层（solver/）全是自己的实现，
      //      只通过 solver/domain/ 的 7 个接口与本体交互。
      //
      // 所以这条门禁从来就没有技术必要，只是一道人为的「原版必须在场」要求。
      if (!(player.containerMenu instanceof ResearchTableMenu)) {
         return SolveFailure.Code.NO_RESEARCH_TABLE_OPEN;
      }

      // 1.0.11：<b>魔导手册研究解锁门禁</b>。
      //
      // 位置很讲究 —— 放在「有没有开研究台」之后、「台子里有没有笔记」之前：
      //   · 先确认玩家确实在研究台前（不然弹「请先在魔导手册研究 X」会让人一头雾水）；
      //   · 再拦下未解锁的玩家，不浪费一次笔记解析和一次解算调度。
      if (!ResearchGate.isUnlocked(player)) {
         return SolveFailure.Code.RESEARCH_NOT_UNLOCKED;
      }

      ResearchTableBlockEntity table = ((ResearchTableMenu)player.containerMenu).table();
      AspectCatalog catalog = TCAspects.catalog();
      Optional<ResearchNote> noteOpt = NoteReader.readFrom(table, catalog);
      if (noteOpt.isEmpty()) {
         return SolveFailure.Code.NO_NOTE_IN_TABLE;
      }

      if (noteOpt.get().complete()) {
         return SolveFailure.Code.NOTE_ALREADY_COMPLETE;
      }

      KnowledgeSavedData data = KnowledgeSavedData.get(player.getServer());
      return data.snapshot(player.getUUID()).isEmpty() ? SolveFailure.Code.KNOWLEDGE_UNAVAILABLE : null;
   }

   public static void revealUnknownAspects(ServerPlayer player, KnowledgeSavedData data, AspectCatalog catalog, ResearchNote note) {
      Set<String> gridAspects = new LinkedHashSet<>();

      for (Cell cell : note.grid().values()) {
         if (cell.aspect() != null) {
            gridAspects.add(cell.aspect());
         }
      }

      if (!gridAspects.isEmpty()) {
         String[] discoveredRef = new String[]{""};
         data.update(player.getUUID(), i -> i, pk -> {
            Set<String> d = AspectUtils.discover(gridAspects, catalog, pk);
            discoveredRef[0] = String.join(", ", d);
            return null;
         });
         if (!discoveredRef[0].isEmpty()) {
            int count = discoveredRef[0].split(", ").length;
            player.sendSystemMessage(Msg.discoveredAspects(count, discoveredRef[0]));
         }
      }
   }

   public static void handleNoteComplete(ServerPlayer player, ResearchNote note) {
      boolean legacy = LegacyNote.isLegacyKey(note.key());
      if (legacy && player.containerMenu instanceof ResearchTableMenu tableMenu) {
         Optional<Slot> noteSlot = LegacyNote.consumeNoteSlot(tableMenu);
         noteSlot.ifPresent(slot -> slot.set(ItemStack.EMPTY));
         TC4AutoResearch.LOGGER.info("[TC4Auto] 旧版密钥笔记 {} 已完成，已消耗笔记绕过本体崩溃路径", note.key());
      }

      player.sendSystemMessage(Msg.noteComplete(legacy));
      SolverToastPacket.success(Msg.toastNoteComplete(legacy)).sendTo(player);
      // 1.0.8：这里<b>不再</b>调用 BatchQueue.onNoteDone(player, true)。
      // 批量队列的通知统一由 JobExecutor 在终态时发出（成功/失败都发），
      // 否则会重复计数 —— 成功一次被记成两次。
   }

   /**
    * 1.0.11：把「还差的研究条目」拼成一句人话。
    *
    * <p>优先用魔导手册的本地化名；服务端拿不到客户端的 I18n（I18n 是
    * 客户端侧资源，服务端读会得到空串），所以这里只用 key ——
    * 玩家在手册里搜 key 也能搜到。</p>
    */
   private static String describeMissing(java.util.List<String> missing) {
      if (missing == null || missing.isEmpty()) {
         return "";
      }

      return String.join(" / ", missing);
   }

   public record Context(ResearchTableBlockEntity table, AspectCatalog catalog, KnowledgeSavedData data, ResearchNote note, PlayerKnowledge snap) {
      public boolean alreadyComplete() {
         return this.note == null;
      }
   }

   public record Rejected(SolveFailure.Code reason) {
   }
}
