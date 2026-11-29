package com.github.tc4auto.service;

import com.github.tc4auto.ResearchSolver;
import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.config.Tc4Config;
import com.github.tc4auto.solver.SearchLimits;
import com.github.tc4auto.solver.SolveFailure;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import tc4revival.aspect.Aspect;
import tc4revival.aspect.AspectCatalog;
import tc4revival.research.PlayerKnowledge;
import tc4revival.research.ResearchHex;
import tc4revival.research.ResearchNote;
import tc4revival.research.ResearchNote.Cell;

public final class SolveScheduler {
   private static final AtomicInteger THREAD_SEQ = new AtomicInteger();
   private static final AtomicReference<ExecutorService> POOL = new AtomicReference<>(newPool(defaultPoolSize()));
   private final Map<UUID, SolveScheduler.Pending> pending = new ConcurrentHashMap<>();
   private final Map<UUID, SolveScheduler.Row> rows = new ConcurrentHashMap<>();
   private final ResultCache cache;
   private static final long FNV_OFFSET = -3750763034362895579L;
   private static final long FNV_PRIME = 1099511628211L;

   private static int defaultPoolSize() {
      int cpus = Runtime.getRuntime().availableProcessors();
      return Math.max(2, cpus - 1);
   }

   private static ThreadFactory factory() {
      return r -> {
         Thread t = new Thread(r, "TC4Auto-Solver-" + THREAD_SEQ.incrementAndGet());
         t.setDaemon(true);
         t.setPriority(4);
         return t;
      };
   }

   private static ExecutorService newPool(int size) {
      ThreadPoolExecutor tpe = new ThreadPoolExecutor(size, size, 60L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(1024), factory());
      tpe.allowCoreThreadTimeOut(true);
      return tpe;
   }

   public static int poolSize() {
      ThreadPoolExecutor tpe = (ThreadPoolExecutor)POOL.get();
      return tpe.getCorePoolSize();
   }

   public static void retunePool(int threads) {
      int n = threads <= 0 ? defaultPoolSize() : Math.min(threads, 64);
      if (n != poolSize()) {
         ExecutorService old = POOL.getAndSet(newPool(n));
         // 优雅关闭旧线程池：先停止接收新任务，再等待已提交任务完成
         old.shutdown();
         try {
            if (!old.awaitTermination(10, TimeUnit.SECONDS)) {
               // 超时则强制关闭
               old.shutdownNow();
            }
         } catch (InterruptedException e) {
            old.shutdownNow();
            Thread.currentThread().interrupt();
         }
         TC4AutoResearch.LOGGER.info("[TC4Auto] 求解线程池已调整为 {} 线程", n);
      }
   }

   public SolveScheduler(ResultCache cache) {
      this.cache = cache;
   }

   public boolean isBusy(UUID player) {
      return this.pending.containsKey(player);
   }

   public SolveScheduler.Pending pendingOf(UUID player) {
      return this.pending.get(player);
   }

   public int pendingCount() {
      return this.pending.size();
   }

   public ResultCache cache() {
      return this.cache;
   }

   public void schedule(
      UUID player,
      ResearchNote note,
      PlayerKnowledge snap,
      AspectCatalog catalog,
      SolveMode mode,
      SolveGoal goal,
      Consumer<ResearchSolver.Result> onDone
   ) {
      ResultCache.Key key = cacheKeyOf(note, mode, goal, catalog, snap);
      List<SolveMode> modes = new ArrayList<>();
      if (Tc4Config.get().concurrency.parallelRace) {
         modes.add(mode);

         for (SolveMode m : SolveMode.values()) {
            if (m != mode) {
               modes.add(m);
            }
         }
      } else {
         modes.add(mode);
      }

      List<CompletableFuture<ResearchSolver.Result>> racers = new ArrayList<>(modes.size());

      for (SolveMode m : modes) {
         SolveMode fm = m;
         racers.add(CompletableFuture.supplyAsync(() -> this.solveIsolated(note, catalog, snap, fm, goal), POOL.get()));
      }

      this.pending.put(player, new SolveScheduler.Pending(mode, racers, modes));
      this.rows.put(player, new SolveScheduler.Row(key, onDone));
   }

   public int pump(Consumer<SolveScheduler.Progress> onProgress) {
      if (this.pending.isEmpty()) {
         return 0;
      }

      int harvested = 0;
      Iterator<Entry<UUID, SolveScheduler.Pending>> it = this.pending.entrySet().iterator();

      while (it.hasNext()) {
         Entry<UUID, SolveScheduler.Pending> e = it.next();
         SolveScheduler.Pending p = e.getValue();
         SolveScheduler.Pending.Harvest h = p.harvest();
         if (!h.done()) {
            if (!p.allDone()) {
               if (onProgress != null && p.shouldReportProgress()) {
                  onProgress.accept(new SolveScheduler.Progress(e.getKey(), p));
               }
               continue;
            }

            h = SolveScheduler.Pending.Harvest.failed(ResearchSolver.Result.fail(SolveFailure.Code.ALL_STRATEGIES_FAILED));
         }

         UUID player = e.getKey();
         it.remove();
         SolveScheduler.Row row = this.rows.remove(player);
         if (row != null) {
            ResearchSolver.Result r = h.result();
            if (r == null) {
               r = ResearchSolver.Result.fail(SolveFailure.Code.INTERNAL_ERROR);
            }

            if (r.success()) {
               p.cancelRemaining();
               if (Tc4Config.get().cacheEnabled()) {
                  this.cache.put(player, row.cacheKey(), r);
               }

               row.onDone().accept(r);
            } else {
               if (!p.allDone()) {
                  this.pending.putIfAbsent(player, p);
                  this.rows.putIfAbsent(player, row);
                  continue;
               }

               row.onDone().accept(r);
            }

            harvested++;
         }
      }

      return harvested;
   }

   public void evict(UUID player) {
      SolveScheduler.Pending p = this.pending.remove(player);
      if (p != null) {
         p.cancelRemaining();
      }

      this.rows.remove(player);
      this.cache.evict(player);
   }

   private ResearchSolver.Result solveIsolated(
      ResearchNote note, AspectCatalog catalog, PlayerKnowledge snap, SolveMode mode, SolveGoal goal
   ) {
      try {
         SearchLimits limits = SearchLimits.from(Tc4Config.get());
         return ResearchSolver.solveTimed(note, catalog, snap, mode, goal, limits);
      } catch (Throwable t) {
         TC4AutoResearch.LOGGER.error("[TC4Auto] 解算内部异常（mode={} goal={}）", mode, goal, t);
         return ResearchSolver.Result.fail(SolveFailure.Code.INTERNAL_ERROR);
      }
   }

   public static ResultCache.Key cacheKeyOf(ResearchNote note, SolveMode mode, SolveGoal goal, AspectCatalog catalog, PlayerKnowledge snap) {
      return ResultCache.Key.of(digestOf(note), mode, goal, knowledgeFingerprint(catalog, snap));
   }

   public static long digestOf(ResearchNote note) {
      long h = -3750763034362895579L;
      if (note == null) {
         return h;
      }

      Map<ResearchHex, Cell> grid = note.grid();
      if (grid == null) {
         return fnvMix(h, 0);
      }

      h = fnvMix(h, grid.size());
      List<String> cells = new ArrayList<>(grid.size());

      for (Entry<ResearchHex, Cell> e : grid.entrySet()) {
         ResearchHex hex = e.getKey();
         Cell cell = e.getValue();
         cells.add(hex.q() + "," + hex.r() + ":" + (cell == null ? "" : cell.aspect()) + ":" + (cell != null && cell.anchor() ? "A" : ""));
      }

      Collections.sort(cells);

      for (String s : cells) {
         for (int i = 0; i < s.length(); i++) {
            h = fnvMix(h, s.charAt(i));
         }

         h = fnvMix(h, 10);
      }

      return h;
   }

   public static long knowledgeFingerprint(AspectCatalog catalog, PlayerKnowledge snap) {
      if (catalog != null && snap != null) {
         try {
            Set<String> held = new TreeSet<>();

            for (Aspect a : catalog.all()) {
               if (a != null && a.tag() != null) {
                  try {
                     if (snap.pool(a) > 0) {
                        held.add(a.tag());
                     }
                  } catch (RuntimeException var6) {
                  }
               }
            }

            return KnowledgeFingerprint.ofSet(held);
         } catch (Throwable t) {
            TC4AutoResearch.LOGGER.debug("[TC4Auto] 知识指纹计算失败，缓存将被保守跳过", t);
            return Long.MIN_VALUE;
         }
      } else {
         return Long.MIN_VALUE;
      }
   }

   private static long fnvMix(long h, int v) {
      h ^= v & 4294967295L;
      return h * 1099511628211L;
   }

   public static final class Pending {
      private final SolveMode requestedMode;
      private final long startNs;
      private final List<CompletableFuture<ResearchSolver.Result>> racers;
      private final List<SolveMode> racerModes;
      private volatile int lastProgressSec;

      Pending(SolveMode requestedMode, List<CompletableFuture<ResearchSolver.Result>> racers, List<SolveMode> racerModes) {
         this.requestedMode = requestedMode;
         this.racers = racers;
         this.racerModes = racerModes;
         this.startNs = System.nanoTime();
      }

      public SolveMode requestedMode() {
         return this.requestedMode;
      }

      public List<SolveMode> racerModes() {
         return this.racerModes;
      }

      public long startNs() {
         return this.startNs;
      }

      public long elapsedMs() {
         return (System.nanoTime() - this.startNs) / 1000000L;
      }

      public CompletableFuture<ResearchSolver.Result> future() {
         return this.racers.isEmpty() ? null : this.racers.get(0);
      }

      public boolean hasSuccess() {
         for (CompletableFuture<ResearchSolver.Result> f : this.racers) {
            if (f.isDone() && !f.isCompletedExceptionally()) {
               try {
                  ResearchSolver.Result r = f.getNow(null);
                  if (r != null && r.success()) {
                     return true;
                  }
               } catch (RuntimeException ex) {
                  // getNow 在极端竞态下可能抛 CompletionException —— 视为该 future 无结果
               }
            }
         }

         return false;
      }

      public boolean allDone() {
         for (CompletableFuture<ResearchSolver.Result> f : this.racers) {
            if (!f.isDone()) {
               return false;
            }
         }

         return true;
      }

      public SolveScheduler.Pending.Harvest harvest() {
         ResearchSolver.Result lastFailure = null;
         ResearchSolver.Result cancelFailure = null;
         boolean sawCancel = false;
         // 用户所选档位的成功结果 —— 优先级最高（用户选 ULTRA 就该拿 ULTRA 的质量）
         ResearchSolver.Result requestedSuccess = null;
         // 其它档位的成功结果 —— 只在所选档位失败时作为兜底
         ResearchSolver.Result fallbackSuccess = null;
         SolveMode fallbackMode = null;
         boolean requestedDone = false;

         for (int i = 0; i < this.racers.size(); i++) {
            CompletableFuture<ResearchSolver.Result> f = this.racers.get(i);
            boolean isRequested = this.racerModes.get(i) == this.requestedMode;

            if (f.isDone()) {
               if (isRequested) {
                  requestedDone = true;
               }

               ResearchSolver.Result r;
               try {
                  r = f.getNow(null);
               } catch (RuntimeException t) {
                  // 该 future 异常完成 —— 跳过它，继续看其它 racer
                  continue;
               }

               if (r != null) {
                  if (r.success()) {
                     if (this.racerModes.get(i) == this.requestedMode) {
                        requestedSuccess = r;
                     } else if (fallbackSuccess == null || cheaper(r, fallbackSuccess)) {
                        fallbackSuccess = r;
                        fallbackMode = this.racerModes.get(i);
                     }
                  } else if (isCancellation(r)) {
                     if (!sawCancel) {
                        sawCancel = true;
                        cancelFailure = r;
                     }
                  } else {
                     lastFailure = r;
                  }
               }
            }
         }

         // 所选档位还没跑完 —— 必须等它。
         // 否则用户选 ULTRA 时，FLASH(80ms) 会先返回，把 ULTRA 的高质量白等没了。
         if (!requestedDone && requestedSuccess == null) {
            return SolveScheduler.Pending.Harvest.pending();
         }

         if (requestedSuccess != null) {
            return SolveScheduler.Pending.Harvest.success(requestedSuccess, this.requestedMode);
         } else if (fallbackSuccess != null) {
            return SolveScheduler.Pending.Harvest.success(fallbackSuccess, fallbackMode);
         } else if (lastFailure != null) {
            return SolveScheduler.Pending.Harvest.failed(lastFailure);
         } else {
            return cancelFailure != null ? SolveScheduler.Pending.Harvest.failed(cancelFailure) : SolveScheduler.Pending.Harvest.pending();
         }
      }

      /** 比较两个成功解的优劣：要素消耗越少越好（放置步数少 = 消耗少）。 */
      private static boolean cheaper(ResearchSolver.Result a, ResearchSolver.Result b) {
         return costOf(a) < costOf(b);
      }

      private static long costOf(ResearchSolver.Result r) {
         if (r == null || !r.success()) {
            return Long.MAX_VALUE;
         }

         long places = 0L;
         for (ResearchSolver.Step s : r.steps()) {
            if (s.type() == ResearchSolver.Type.PLACE) {
               places++;
            }
         }

         return places;
      }

      private static boolean isCancellation(ResearchSolver.Result r) {
         return r.failure() != null && r.failure().code() == SolveFailure.Code.CANCELLED;
      }

      public boolean shouldReportProgress() {
         int every = Tc4Config.get().execution.progressAfterSec;
         if (every <= 0) {
            return false;
         }

         int sec = (int)(this.elapsedMs() / 1000L);
         if (sec <= this.lastProgressSec) {
            return false;
         }

         this.lastProgressSec = sec;
         return true;
      }

      public void cancelRemaining() {
         for (CompletableFuture<ResearchSolver.Result> f : this.racers) {
            if (!f.isDone()) {
               f.cancel(true);
            }
         }
      }

      public record Harvest(boolean done, boolean success, ResearchSolver.Result result, SolveMode winner) {
         static SolveScheduler.Pending.Harvest pending() {
            return new SolveScheduler.Pending.Harvest(false, false, null, null);
         }

         static SolveScheduler.Pending.Harvest success(ResearchSolver.Result r, SolveMode m) {
            return new SolveScheduler.Pending.Harvest(true, true, r, m);
         }

         static SolveScheduler.Pending.Harvest failed(ResearchSolver.Result r) {
            return new SolveScheduler.Pending.Harvest(true, false, r, null);
         }
      }
   }

   public record Progress(UUID player, SolveMode mode, long elapsedSec) {
      public Progress(UUID player, SolveScheduler.Pending p) {
         this(player, p.requestedMode(), Math.max(1L, p.elapsedMs() / 1000L));
      }
   }

   private record Row(ResultCache.Key cacheKey, Consumer<ResearchSolver.Result> onDone) {
   }
}
