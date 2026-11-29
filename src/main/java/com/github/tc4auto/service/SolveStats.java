package com.github.tc4auto.service;

import com.github.tc4auto.TC4AutoResearch;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 1.0.11：<b>解算历史与统计</b>（功能 B）。
 *
 * <p><b>它解决什么问题</b>：以前玩家/服主完全<b>看不到</b>解算器的表现 ——
 * 成功率多少、平均要等几秒、哪张笔记最容易卡住，全靠感觉。
 * 出问题时（"怎么按 V 没反应"）更是两眼一抹黑。</p>
 *
 * <p><b>1.0.11 的做法</b>：服务端记录每次解算的结果，写进两个地方：</p>
 * <ul>
 *   <li><b>累计统计</b>（{@link Stats}）—— 总次数、成功率、平均耗时、
 *       平均要素消耗。用 {@code /tc4auto stats} 查看。</li>
 *   <li><b>最近历史</b>（{@link History}）—— 最近 N 次解算的摘要，
 *       包含笔记 key、档位、目标、成功与否、耗时、要素数。
 *       用 {@code /tc4auto stats history} 查看，
 *       出问题时这一条命令就能定位「是这张难，还是全都难」。</li>
 * </ul>
 *
 * <p><b>为什么全部放服务端</b>：统计是<b>全服共享</b>的（同一个解算器），
 * 而历史是<b>按玩家</b>的（谁解的）。两者都要服务端权威 ——
 * 客户端自己统计的话，多人联机时每个客户端都只看到自己那一份，
 * 服主想看全服表现就做不到了。</p>
 *
 * <p><b>持久化</b>：统计数据写在游戏目录下的
 * {@code tc4auto/solve_stats.json}。
 * 不写的话每次重启都归零，统计就没意义了。
 *
 * <p>放在<b>游戏目录</b>而不是存档目录是有意的 ——
 * 解算器是<b>全服共享</b>的统计口径，不属于某一个存档的世界，
 * 单机模式下多个存档也应当看到同一份总账。</p>
 */
public final class SolveStats {
   /** 历史保留条数上限。 */
   private static final int HISTORY_LIMIT = 50;

   private SolveStats() {
   }

   /**
    * 一次解算的记录。
    *
    * @param playerName  解算者（玩家名）
    * @param noteKey     笔记 key
    * @param modeId      档位 id
    * @param goalId      目标 id（1.0.11 新增）
    * @param success     是否成功
    * @param elapsedMs   耗时（毫秒）
    * @param placements  放置步数
    * @param combines    合成步数
    * @param failure     失败原因（成功时为 null）
    */
   public record Entry(
      String playerName,
      String noteKey,
      String modeId,
      String goalId,
      boolean success,
      long elapsedMs,
      int placements,
      int combines,
      String failure
   ) {
   }

   // ===== 累计统计 =====

   private static final AtomicLong TOTAL = new AtomicLong();
   private static final AtomicLong SUCCESS = new AtomicLong();
   private static final AtomicLong TOTAL_MS = new AtomicLong();
   private static final AtomicLong TOTAL_PLACEMENTS = new AtomicLong();
   private static final AtomicLong TOTAL_COMBINES = new AtomicLong();

   // ===== 最近历史 =====

   private static final Deque<Entry> HISTORY = new ArrayDeque<>();

   /**
    * 记一次解算。
    *
    * <p><b>绝不抛异常</b> —— 统计失败绝不能影响解算结果的交付。
    * 整段包在 try/catch 里。</p>
    */
   public static void record(Entry entry) {
      if (entry == null) {
         return;
      }

      try {
         TOTAL.incrementAndGet();

         if (entry.success()) {
            SUCCESS.incrementAndGet();
            TOTAL_MS.addAndGet(Math.max(0L, entry.elapsedMs()));
            TOTAL_PLACEMENTS.addAndGet(Math.max(0, entry.placements()));
            TOTAL_COMBINES.addAndGet(Math.max(0, entry.combines()));
         }

         synchronized (HISTORY) {
            HISTORY.addFirst(entry);

            while (HISTORY.size() > HISTORY_LIMIT) {
               HISTORY.removeLast();
            }
         }

         Save.markDirty();
      } catch (Throwable t) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 记录解算统计失败（不影响解算）", t);
      }
   }

   /**
    * 累计统计快照。
    *
    * @param total     总解算次数
    * @param successes 成功次数
    * @param avgMs     平均耗时（毫秒；只按成功次数平均）
    * @param avgPlacements 平均放置步数
    * @param avgCombines   平均合成步数
    */
   public record Stats(
      long total, long successes, long avgMs, long avgPlacements, long avgCombines
   ) {
      /** 成功率（0..100，已四舍五入到一位小数）。 */
      public double successRate() {
         return total <= 0L ? 0.0 : ((double) successes * 100.0) / (double) total;
      }
   }

   /** 当前累计统计。 */
   public static Stats snapshot() {
      long total = TOTAL.get();
      long succ = SUCCESS.get();

      return new Stats(
         total,
         succ,
         succ <= 0L ? 0L : TOTAL_MS.get() / succ,
         succ <= 0L ? 0L : TOTAL_PLACEMENTS.get() / succ,
         succ <= 0L ? 0L : TOTAL_COMBINES.get() / succ
      );
   }

   /** 最近的历史（最新在前）。 */
   public static List<Entry> history() {
      synchronized (HISTORY) {
         return List.copyOf(new ArrayList<>(HISTORY));
      }
   }

   /** 清空统计与历史。 */
   public static void reset() {
      TOTAL.set(0L);
      SUCCESS.set(0L);
      TOTAL_MS.set(0L);
      TOTAL_PLACEMENTS.set(0L);
      TOTAL_COMBINES.set(0L);

      synchronized (HISTORY) {
         HISTORY.clear();
      }

      Save.markDirty();
   }

   // ===== 持久化 =====

   /**
    * 统计的落盘读写。
    *
    * <p>拆成独立类是为了让 {@link SolveStats} 的热路径（每次解算都调用）
    * 保持干净 —— 落盘只在服务器停止时做一次。</p>
    */
   public static final class Save {
      private Save() {
      }

      private static volatile boolean dirty;

      static void markDirty() {
         dirty = true;
      }

      /** 服务器停止时落盘。 */
      public static void flush() {
         if (!dirty) {
            return;
         }

         try {
            net.minecraft.server.MinecraftServer server = TC4AutoResearch.serverOrNull();

            if (server == null) {
               return;
            }

            java.nio.file.Path dir = net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get().resolve("tc4auto");

            if (!java.nio.file.Files.isDirectory(dir)) {
               java.nio.file.Files.createDirectories(dir);
            }

            com.google.gson.Gson gson = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
            java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
            data.put("total", TOTAL.get());
            data.put("successes", SUCCESS.get());
            data.put("totalMs", TOTAL_MS.get());
            data.put("totalPlacements", TOTAL_PLACEMENTS.get());
            data.put("totalCombines", TOTAL_COMBINES.get());
            data.put("history", history());

            java.nio.file.Path file = dir.resolve("solve_stats.json");
            java.nio.file.Files.writeString(file, gson.toJson(data), java.nio.charset.StandardCharsets.UTF_8);
            dirty = false;
            TC4AutoResearch.LOGGER.info("[TC4Auto] 解算统计已保存到 {}", file);
         } catch (Throwable t) {
            TC4AutoResearch.LOGGER.warn("[TC4Auto] 保存解算统计失败（不影响游戏）", t);
         }
      }

      /** 启动时读回统计。 */
      public static void load() {
         try {
            net.minecraft.server.MinecraftServer server = TC4AutoResearch.serverOrNull();

            if (server == null) {
               return;
            }

            java.nio.file.Path file =
               net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get().resolve("tc4auto").resolve("solve_stats.json");

            if (!java.nio.file.Files.isRegularFile(file)) {
               return;
            }

            com.google.gson.Gson gson = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
            java.util.Map<String, Object> data =
               gson.fromJson(
                  java.nio.file.Files.readString(file, java.nio.charset.StandardCharsets.UTF_8),
                  new com.google.gson.reflect.TypeToken<java.util.Map<String, Object>>() {
                  }.getType()
               );

            if (data == null) {
               return;
            }

            TOTAL.set(asLong(data.get("total")));
            SUCCESS.set(asLong(data.get("successes")));
            TOTAL_MS.set(asLong(data.get("totalMs")));
            TOTAL_PLACEMENTS.set(asLong(data.get("totalPlacements")));
            TOTAL_COMBINES.set(asLong(data.get("totalCombines")));

            // 读回最近历史 —— 历史是持久化的一部分，
            // 否则重启后 /tc4auto stats history 会变空，与「持久化」的预期不符。
            List<Entry> restored = readHistory(data.get("history"));

            synchronized (HISTORY) {
               HISTORY.clear();

               if (!restored.isEmpty()) {
                  HISTORY.addAll(restored);
               }
            }

            dirty = false;
            TC4AutoResearch.LOGGER.info(
               "[TC4Auto] 已载入解算统计：{}（{} 条历史）", file, restored.size());
         } catch (Throwable t) {
            TC4AutoResearch.LOGGER.warn("[TC4Auto] 载入解算统计失败（按空统计处理）", t);
         }
      }

      private static long asLong(Object o) {
         if (o instanceof Number n) {
            return n.longValue();
         } else if (o instanceof String s) {
            try {
               return Long.parseLong(s);
            } catch (NumberFormatException e) {
               return 0L;
            }
         } else {
            return 0L;
         }
      }

      /**
       * 从落盘的 JSON 里读回历史列表。
       *
       * <p>用 {@link com.google.gson.reflect.TypeToken} 显式声明
       * {@code List<Entry>} 的完整类型 —— record 是嵌套类型，
       * 裸 {@code List.class} 会让 Gson 退化成 {@code List<Map>}，
       * 元素就再也还原不成 {@link Entry} 了。</p>
       *
       * <p>解析失败时返回空列表而不是抛异常 ——
       * 历史只是辅助信息，不该因为它坏掉就让整个统计读不回来。</p>
       */
      private static List<Entry> readHistory(Object raw) {
         if (raw == null) {
            return List.of();
         }

         try {
            com.google.gson.Gson gson = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
            java.lang.reflect.Type type =
               new com.google.gson.reflect.TypeToken<List<Entry>>() {
               }.getType();

            List<Entry> list = gson.fromJson(gson.toJson(raw), type);

            if (list == null || list.isEmpty()) {
               return List.of();
            }

            // 逐条过滤掉坏数据（比如旧版本写下的字段不全的条目），
            // 一条坏记录不该让整段历史作废。
            List<Entry> clean = new ArrayList<>();

            for (Entry e : list) {
               if (e != null && e.noteKey() != null && !e.noteKey().isEmpty()) {
                  clean.add(e);
               }
            }

            // 落盘时 newest-first，读回后保持同样的顺序。
            if (clean.size() > HISTORY_LIMIT) {
               clean = new ArrayList<>(clean.subList(0, HISTORY_LIMIT));
            }

            return clean;
         } catch (Throwable t) {
            TC4AutoResearch.LOGGER.warn("[TC4Auto] 读取解算历史失败（历史部分留空）", t);
            return List.of();
         }
      }
   }
}
