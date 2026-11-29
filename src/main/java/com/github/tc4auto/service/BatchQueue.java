package com.github.tc4auto.service;

import com.github.tc4auto.AutoResearchService;
import com.github.tc4auto.ResearchSolver;
import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.SolverToastPacket;
import com.github.tc4auto.solver.PreFlightCheck;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import tc4revival.aspect.AspectCatalog;
import tc4revival.aspect.TCAspects;
import tc4revival.content.ResearchTableMenu;
import tc4revival.content.TCItems;
import tc4revival.research.KnowledgeSavedData;
import tc4revival.research.PlayerKnowledge;

/**
 * 批量解算队列。
 *
 * <p><b>1.0.8 增强</b>：</p>
 * <ul>
 *   <li><b>预筛（skip unsolvable）</b> —— 收集笔记时先用
 *       {@link ResearchSolver#quickScreen} 快速体检，把「几何上就无解」
 *       的笔记直接挑出来跳过，不浪费一次完整解算。</li>
 *   <li><b>失败归类</b> —— 记录每张失败笔记的原因，结束时给出分类汇总
 *       （玩家能一眼看出「3 张缺原色、2 张几何无解」）。</li>
 *   <li><b>耗时统计</b> —— 汇总总耗时与平均每张耗时。</li>
 * </ul>
 *
 * <p><b>为什么要预筛</b>：批量场景下玩家往往一次丢进去十几张笔记，
 * 其中可能混着「锚点不够」「间距不够」的废盘。原实现会一张张跑，
 * 每张都要等几秒才发现无解 —— 十几张就是几分钟的干等。
 * 预筛把这部分时间降到毫秒级。</p>
 */
public final class BatchQueue {
   private static final ConcurrentHashMap<UUID, BatchQueue.Job> JOBS = new ConcurrentHashMap<>();

   private BatchQueue() {
   }

   public static boolean isRunning(ServerPlayer player) {
      BatchQueue.Job j = JOBS.get(player.getUUID());
      return j != null && j.phase == BatchQueue.Phase.RUNNING;
   }

   public static int remaining(ServerPlayer player) {
      BatchQueue.Job j = JOBS.get(player.getUUID());
      return j == null ? 0 : Math.max(0, j.notes.size() - j.index);
   }

   public static int start(ServerPlayer player) {
      if (isRunning(player)) {
         player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.already_running"));
         return 0;
      } else {
         BatchQueue.Collected collected = collect(player);
         if (collected.notes().isEmpty()) {
            if (!collected.skipped().isEmpty()) {
               // 全被预筛掉了 —— 明确告诉玩家为什么，而不是「没有笔记」。
               player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.all_skipped", collected.skipped().size()));
               reportSkipped(player, collected.skipReasons());
            } else {
               player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.no_notes"));
            }

            return 0;
         } else {
            BatchQueue.Job job = new BatchQueue.Job(player.getUUID());
            job.notes.addAll(collected.notes());
            // 1.0.8：锁定这一批使用的档位。整批用同一档位，
            // 中途切档位不会让前后笔记用不同档位（结果不可比）。
            job.mode = TC4AutoResearch.mode();
            job.startedMs = System.currentTimeMillis();
            JOBS.put(player.getUUID(), job);

            if (!collected.skipped().isEmpty()) {
               player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.skipped", collected.skipped().size()));
               reportSkipped(player, collected.skipReasons());
            }

            player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.started", job.notes.size()));
            advance(player);
            return job.notes.size();
         }
      }
   }

   /**
    * 1.0.8：收集笔记 + 预筛。
    */
   private static BatchQueue.Collected collect(ServerPlayer player) {
      List<ItemStack> candidates = new ArrayList<>();
      List<ItemStack> skipped = new ArrayList<>();
      Map<String, Integer> skipReasons = new LinkedHashMap<>();

      if (player.containerMenu instanceof ResearchTableMenu menu) {
         for (Slot slot : menu.slots) {
            ItemStack s = slot.getItem();
            if (isNote(s)) {
               candidates.add(s.copy());
            }
         }
      }

      addIfNote(candidates, player.getMainHandItem());
      addIfNote(candidates, player.getOffhandItem());

      // ---- 预筛 ----
      List<ItemStack> keep = new ArrayList<>();

      for (ItemStack stack : candidates) {
         String reason = screenNote(player, stack);
         if (reason == null) {
            keep.add(stack);
         } else {
            skipped.add(stack);
            skipReasons.merge(reason, 1, Integer::sum);
         }
      }

      return new BatchQueue.Collected(List.copyOf(keep), List.copyOf(skipped), Map.copyOf(skipReasons));
   }

   /**
    * 1.0.8：预筛单张笔记。
    *
    * @return 跳过原因（lang key）；可解时返回 null
    */
   private static String screenNote(ServerPlayer player, ItemStack stack) {
      try {
         AspectCatalog catalog = TCAspects.catalog();
         Optional<tc4revival.research.ResearchNote> noteOpt =
            tc4revival.research.ResearchNoteNbt.read(stack.getTag(), catalog).note();
         if (noteOpt.isEmpty()) {
            // 读不出笔记 —— 交给正常流程处理，不要在这里误杀。
            return null;
         }

         PlayerKnowledge snap = KnowledgeSavedData.get(player.getServer())
            .snapshot(player.getUUID())
            .orElse(null);
         if (snap == null) {
            return null;
         }

         PreFlightCheck.Report report = ResearchSolver.quickScreen(noteOpt.get(), catalog, snap);
         if (report != null && report.blocked()) {
            return report.advice();
         }

         return null;
      } catch (RuntimeException e) {
         // 预筛是优化，不是关卡 —— 出错就当它能解。
         return null;
      }
   }

   /**
    * 1.0.8：报告被跳过的笔记及原因。
    *
    * @param reasons 原因 lang key → 数量（由预筛阶段算好，这里不再重算）
    */
   private static void reportSkipped(ServerPlayer player, Map<String, Integer> reasons) {
      for (Map.Entry<String, Integer> e : reasons.entrySet()) {
         player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.skip_reason", e.getValue(), Msg.translatable(e.getKey()).getString()));
      }
   }

   private static void addIfNote(List<ItemStack> out, ItemStack s) {
      if (isNote(s)) {
         out.add(s.copy());
      }
   }

   private static boolean isNote(ItemStack s) {
      if (s != null && !s.isEmpty()) {
         Item item = s.getItem();
         return item == TCItems.RESEARCH_NOTES.get() || item == TCItems.UNKNOWN_RESEARCH_NOTES.get();
      } else {
         return false;
      }
   }

   public static boolean advance(ServerPlayer player) {
      BatchQueue.Job j = JOBS.get(player.getUUID());
      if (j == null || j.phase != BatchQueue.Phase.RUNNING) {
         return false;
      }

      if (!player.isRemoved() && player.level() != null && !player.level().isClientSide) {
         if (j.index >= j.notes.size()) {
            finish(player, j);
            return false;
         }

         if (player.containerMenu instanceof ResearchTableMenu menu) {
            ItemStack var5 = j.notes.get(j.index);
            Optional<Slot> slot = LegacyNote.findNoteSlot(menu);
            if (slot.isEmpty()) {
               player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.no_slot"));
               abort(player, j);
               return false;
            } else {
               slot.get().set(var5.copy());
               j.index++;
               player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.progress", j.index, j.notes.size(), j.succeeded, j.failed));
               // 用批量开始时锁定的档位，而不是每次重新读全局状态 ——
               // 中途切档位不应让同一批笔记前后用不同档位解算。
               AutoResearchService.start(player, j.mode);
               return true;
            }
         } else {
            player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.table_closed"));
            abort(player, j);
            return false;
         }
      } else {
         JOBS.remove(player.getUUID());
         return false;
      }
   }

   public static void onNoteDone(ServerPlayer player, boolean success) {
      BatchQueue.Job j = JOBS.get(player.getUUID());
      if (j != null && j.phase == BatchQueue.Phase.RUNNING) {
         if (success) {
            j.succeeded++;
         } else {
            j.failed++;
         }

         player.server.execute(() -> advance(player));
      }
   }

   /**
    * 1.0.8：记录一张失败笔记的原因。
    *
    * <p>由 {@link AutoResearchService} 在解算失败时调用，让结束时的
    * 分类汇总能告诉玩家「为什么失败」。</p>
    */
   public static void onNoteFailed(ServerPlayer player, String reasonKey) {
      BatchQueue.Job j = JOBS.get(player.getUUID());
      if (j != null && j.phase == BatchQueue.Phase.RUNNING && reasonKey != null && !reasonKey.isEmpty()) {
         j.failReasons.merge(reasonKey, 1, Integer::sum);
      }
   }

   private static void finish(ServerPlayer player, BatchQueue.Job j) {
      j.phase = BatchQueue.Phase.DONE;
      JOBS.remove(player.getUUID());
      long ms = System.currentTimeMillis() - j.startedMs;
      player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.finished", j.succeeded, j.failed, j.notes.size(), ms));
      SolverToastPacket.success(Msg.toastSuccess(String.valueOf(j.succeeded), j.succeeded + j.failed)).sendTo(player);
      // 1.0.8：失败原因分类汇总 —— 让玩家知道该去补什么，而不是只看到一个数字。
      for (Map.Entry<String, Integer> e : j.failReasons.entrySet()) {
         player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.fail_reason", e.getValue(), Msg.translatable(e.getKey()).getString()));
      }
   }

   private static void abort(ServerPlayer player, BatchQueue.Job j) {
      j.phase = BatchQueue.Phase.DONE;
      JOBS.remove(player.getUUID());
      player.sendSystemMessage(Msg.translatable("tc4auto.msg.batch.aborted", j.succeeded, j.failed, j.index, j.notes.size()));
   }

   public static void onPlayerLogout(ServerPlayer player) {
      JOBS.remove(player.getUUID());
   }

   public static void stop(ServerPlayer player) {
      BatchQueue.Job j = JOBS.get(player.getUUID());
      if (j != null) {
         j.phase = BatchQueue.Phase.DONE;
         JOBS.remove(player.getUUID());
      }
   }

   /**
    * 1.0.8：收集结果。
    *
    * @param notes 通过预筛、进入队列的笔记
    * @param skipped 被预筛跳过的笔记
    * @param skipReasons 跳过原因 → 数量
    */
   private record Collected(List<ItemStack> notes, List<ItemStack> skipped, Map<String, Integer> skipReasons) {
   }

   private static final class Job {
      final UUID uuid;
      final List<ItemStack> notes = new ArrayList<>();
      /** 1.0.8：本批锁定的档位。 */
      SolveMode mode = SolveMode.DEFAULT;
      int index;
      int succeeded;
      int failed;
      long startedMs;
      /** 1.0.8：失败原因分类计数。 */
      final Map<String, Integer> failReasons = new LinkedHashMap<>();
      BatchQueue.Phase phase = BatchQueue.Phase.RUNNING;

      Job(UUID uuid) {
         this.uuid = uuid;
      }
   }

   private enum Phase {
      RUNNING,
      DONE;
   }
}
