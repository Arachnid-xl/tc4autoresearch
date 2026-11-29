package com.github.tc4auto.service;

import com.github.tc4auto.ResearchSolver;
import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.config.Tc4Config;
import com.github.tc4auto.network.Msg;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import tc4revival.aspect.AspectCatalog;
import tc4revival.aspect.TCAspects;
import tc4revival.content.ResearchTableBlockEntity;
import tc4revival.content.ResearchTableMenu;
import tc4revival.content.ResearchTableBlockEntity.Action;
import tc4revival.research.KnowledgeSavedData;
import tc4revival.research.ResearchNote;

public final class JobExecutor {
   private final Map<UUID, JobExecutor.Job> jobs = new ConcurrentHashMap<>();
   private static final int MAX_RETRY_PER_STEP = 2;

   private static int retryLimit() {
      int cfg = Tc4Config.get().execution.maxRetriesPerStep;
      return Math.max(0, Math.min(cfg, 16));
   }

   public int jobCount() {
      return this.jobs.size();
   }

   public boolean isRunning(UUID player) {
      return this.jobs.containsKey(player);
   }

   public void enqueue(ServerPlayer player, ResearchTableBlockEntity table, List<ResearchSolver.Step> steps) {
      this.jobs.put(player.getUUID(), new JobExecutor.Job(player, table, new ArrayDeque<>(steps)));
   }

   public void evict(UUID player) {
      this.jobs.remove(player);
   }

   public int tick() {
      if (this.jobs.isEmpty()) {
         return 0;
      }

      int progressed = 0;
      AspectCatalog catalog = TCAspects.catalog();
      Iterator<Entry<UUID, JobExecutor.Job>> it = this.jobs.entrySet().iterator();

      while (it.hasNext()) {
         Entry<UUID, JobExecutor.Job> e = it.next();
         JobExecutor.Job job = e.getValue();
         JobExecutor.Outcome outcome = this.advance(job, catalog);
         if (outcome.terminal()) {
            it.remove();
            // 1.0.8：终态通知批量队列 —— 成功或失败都要报，
            // 否则批量会卡在失败的那张上。
            if (outcome == JobExecutor.Outcome.SUCCEEDED) {
               BatchQueue.onNoteDone(job.player, true);
               // 1.0.9：持续研究 —— 放置动作全部完成。
               // 同一张笔记此后不会被自动重复解算。
               ContinuousMode.onSolveFinished(job.player);
            } else {
               BatchQueue.onNoteDone(job.player, false);
               // 1.0.9：持续研究 —— 执行阶段失败（台子关了 / 笔记被拿走 /
               // 步骤执行失败）。失败同样不自动重试（避免无限重试烧 CPU）。
               ContinuousMode.onSolveFailed(job.player);
            }
         } else if (job.cooldown == 0) {
            progressed++;
         }
      }

      return progressed;
   }

   /**
    * 推进一个 job 一步。
    *
    * <p>1.0.8 重大修复：<b>失败路径必须回调 {@link BatchQueue#onNoteDone}</b>。</p>
    *
    * <p>1.0.7 的问题：{@code BatchQueue.onNoteDone(player, success)} 的 success 参数
    * 只有一个调用点（{@code GateCheck.handleNoteComplete}），而且硬编码传 true。
    * 「执行失败」「研究台关闭」「笔记被取走」这三条路径<b>根本不调 onNoteDone</b> ——
    * 于是批量解算会卡死在失败的那张笔记上（队列不再前进），
    * 且成功/失败统计也是错的。</p>
    *
    * <p>现在把 Outcome 扩展为带成功标记的终态：任何<b>非成功完成</b>的终态
    * 都会以 {@code false} 通知批量队列，让它计入失败并继续下一张。</p>
    */
   private JobExecutor.Outcome advance(JobExecutor.Job job, AspectCatalog catalog) {
      ServerPlayer player = job.player;
      if (!(player.containerMenu instanceof ResearchTableMenu menu && menu.table() == job.table)) {
         player.sendSystemMessage(Msg.tableClosed());
         return JobExecutor.Outcome.failed();
      } else {
         if (player.hasDisconnected()) {
            // 玩家离线 —— 不发消息，但批量队列仍需知道这张没成，否则会卡住。
            return JobExecutor.Outcome.failed();
         }

         if (job.cooldown-- > 0) {
            if (job.cooldown < 0) {
               job.cooldown = 0;
            }

            return JobExecutor.Outcome.COOLDOWN;
         } else {
            ResearchSolver.Step step = job.steps.poll();
            if (step == null) {
               // 步骤耗尽但笔记没标记完成 —— 说明中途出了岔子，按失败处理。
               return JobExecutor.Outcome.failed();
            } else if (!this.executeStep(job, step, catalog)) {
               player.sendSystemMessage(Msg.stepFailed(job.steps.size()));
               return JobExecutor.Outcome.failed();
            } else {
               job.retries = 0;
               job.cooldown = cooldownFor();
               Optional<ResearchNote> now = NoteReader.readFrom(job.table, catalog);
               if (now.isPresent() && now.get().complete()) {
                  GateCheck.handleNoteComplete(player, now.get());
                  return JobExecutor.Outcome.succeeded();
               } else if (now.isEmpty()) {
                  player.sendSystemMessage(Msg.noteRemoved());
                  return JobExecutor.Outcome.failed();
               } else {
                  return JobExecutor.Outcome.PROGRESSED;
               }
            }
         }
      }
   }

   private static int cooldownFor() {
      return Math.max(1, TC4AutoResearch.mode().tickCooldown());
   }

   private boolean executeStep(JobExecutor.Job job, ResearchSolver.Step step, AspectCatalog catalog) {
      if (step.type() == ResearchSolver.Type.COMBINE) {
         return job.table.act(job.player, Action.COMBINE, 0, 0, step.a(), step.b());
      }

      boolean ok = job.table.act(job.player, Action.PLACE, step.q(), step.r(), step.a(), "");
      if (ok || job.retries >= retryLimit()) {
         return ok;
      }

      if (poolOf(job.player, catalog, step.a()) != 0) {
         return false;
      }

      Deque<ResearchSolver.Step> plan = ResearchSolver.synthesizeOnePlan(step.a(), catalog);
      if (plan.isEmpty()) {
         return false;
      }

      job.steps.addFirst(step);

      while (!plan.isEmpty()) {
         job.steps.addFirst(plan.removeLast());
      }

      job.retries++;
      return true;
   }

   private static int poolOf(ServerPlayer player, AspectCatalog catalog, String tag) {
      try {
         KnowledgeSavedData data = KnowledgeSavedData.get(player.getServer());
         return data.snapshot(player.getUUID()).map(pk -> Integer.valueOf(pk.pool(catalog.require(tag)))).orElse(0);
      } catch (RuntimeException e) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 读要素存量失败（tag={}），按 0 处理", tag, e);
         return 0;
      }
   }

   public static void revealUsedAspects(ServerPlayer player, List<ResearchSolver.Step> steps) {
      Set<String> used = new HashSet<>();

      for (ResearchSolver.Step s : steps) {
         used.add(s.a());
         if (s.b() != null && !s.b().isEmpty()) {
            used.add(s.b());
         }
      }

      if (!used.isEmpty()) {
         try {
            KnowledgeSavedData data = KnowledgeSavedData.get(player.getServer());
            AspectCatalog catalog = TCAspects.catalog();
            data.update(player.getUUID(), i -> i, pk -> {
               AspectUtils.discover(used, catalog, pk);
               return null;
            });
         } catch (RuntimeException e) {
            TC4AutoResearch.LOGGER.warn("[TC4Auto] 标记已用要素为已知时失败（不影响放置，只是可能出现 UNKNOWN_ASPECT）", e);
         }
      }
   }

   int remainingFor(UUID player) {
      JobExecutor.Job j = this.jobs.get(player);
      return j == null ? -1 : j.remaining();
   }

   static final class Job {
      final ServerPlayer player;
      final ResearchTableBlockEntity table;
      final Deque<ResearchSolver.Step> steps;
      int cooldown;
      int retries;

      Job(ServerPlayer player, ResearchTableBlockEntity table, Deque<ResearchSolver.Step> steps) {
         this.player = player;
         this.table = table;
         this.steps = steps;
      }

      int remaining() {
         return this.steps.size();
      }
   }

   /**
    * job 的一次推进结果。
    *
    * <p>1.0.8：区分「成功结束」与「失败结束」，让调用方能正确通知批量队列。</p>
    */
   public enum Outcome {
      /** 本 tick 成功执行了一步，还有后续步骤。 */
      PROGRESSED,
      /** 本 tick 处于冷却期，未执行。 */
      COOLDOWN,
      /** 笔记解锁成功（终态）。 */
      SUCCEEDED,
      /** 执行失败 / 中断 / 被中断（终态）。 */
      FAILED;

      public boolean terminal() {
         return this == SUCCEEDED || this == FAILED;
      }

      public boolean success() {
         return this == SUCCEEDED;
      }

      static Outcome succeeded() {
         return SUCCEEDED;
      }

      static Outcome failed() {
         return FAILED;
      }
   }
}
