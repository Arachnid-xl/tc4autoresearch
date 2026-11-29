package com.github.tc4auto.service;

import com.github.tc4auto.ResearchSolver;
import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

public final class ResultCache {
   public static final int DEFAULT_CAPACITY = 8;
   private volatile int capacity;
   private final Map<UUID, ResultCache.PlayerCache> perPlayer = new ConcurrentHashMap<>();

   public ResultCache() {
      this(8);
   }

   public ResultCache(int capacity) {
      this.capacity = checkCapacity(capacity);
   }

   private static int checkCapacity(int c) {
      if (c < 1) {
         throw new IllegalArgumentException("capacity must be >= 1, got " + c);
      } else {
         return c;
      }
   }

   public int capacity() {
      return this.capacity;
   }

   public void setCapacity(int newCapacity) {
      this.capacity = checkCapacity(newCapacity);
      if (!this.perPlayer.isEmpty()) {
         for (ResultCache.PlayerCache pc : this.perPlayer.values()) {
            pc.trimTo(this.capacity);
         }
      }
   }

   public ResearchSolver.Result get(UUID player, ResultCache.Key key) {
      if (player != null && key != null) {
         ResultCache.PlayerCache pc = this.perPlayer.get(player);
         return pc == null ? null : pc.get(key);
      } else {
         return null;
      }
   }

   public void put(UUID player, ResultCache.Key key, ResearchSolver.Result result) {
      if (player != null && key != null && result != null) {
         this.perPlayer.computeIfAbsent(player, p -> new ResultCache.PlayerCache(this::capacity)).put(key, result);
      }
   }

   public void evict(UUID player) {
      if (player != null) {
         this.perPlayer.remove(player);
      }
   }

   public void clear() {
      this.perPlayer.clear();
   }

   public int size() {
      int n = 0;

      for (ResultCache.PlayerCache pc : this.perPlayer.values()) {
         n += pc.size();
      }

      return n;
   }

   public int playerCount() {
      return this.perPlayer.size();
   }

   /**
    * 缓存键。
    *
    * <p><b>1.0.11</b>：加了 {@code goalOrdinal} —— 目标会改变解算结果
    * （「连通优先」和「省料优先」给的摆法可能完全不同），
    * 不把目标算进 key 的话，玩家切换目标后会拿到<b>上一种目标</b>的缓存，
    * 看起来像「目标没生效」。</p>
    */
   public record Key(long noteDigest, int modeOrdinal, int goalOrdinal, long knowledge) {
      public static ResultCache.Key of(long noteDigest, SolveMode mode, SolveGoal goal, long knowledge) {
         return new ResultCache.Key(noteDigest, mode.ordinal(), goal == null ? 0 : goal.ordinal(), knowledge);
      }
   }

   private static final class PlayerCache {
      private final LinkedHashMap<ResultCache.Key, ResearchSolver.Result> map;
      private final IntSupplier capacity;

      PlayerCache(IntSupplier capacity) {
         this.capacity = capacity;
         this.map = new LinkedHashMap<ResultCache.Key, ResearchSolver.Result>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Entry<ResultCache.Key, ResearchSolver.Result> eldest) {
               return this.size() > PlayerCache.this.capacity.getAsInt();
            }
         };
      }

      synchronized ResearchSolver.Result get(ResultCache.Key key) {
         return this.map.get(key);
      }

      synchronized void put(ResultCache.Key key, ResearchSolver.Result v) {
         this.map.put(key, v);
      }

      synchronized int size() {
         return this.map.size();
      }

      synchronized void trimTo(int cap) {
         // 注意：这是 access-order（LRU）的 LinkedHashMap。
         // 最久未用的项在尾部，最近使用的在头部 —— 要淘汰最久未用的，
         // 必须从<b>尾部</b>往前删。
         //
         // 关键：不能用 map.descendingMap()（那是按 key 倒序，和访问顺序无关），
         // 也不能用 entrySet().descendingIterator()（Set 接口没这个方法，
         // 只有 NavigableSet 才有 —— 编译期直接找不到符号）。
         //
         // 正确做法：先按迭代顺序收集全部 key，再<b>倒序</b>从尾部开始删。
         // LinkedHashMap 的迭代顺序就是访问顺序，所以倒序即「最久未用优先」。
         java.util.List<ResultCache.Key> toRemove = new java.util.ArrayList<>();
         for (ResultCache.Key k : this.map.keySet()) {
            toRemove.add(k);
         }
         // 倒序遍历：最后一个 key 才是最久未用的。
         java.util.Collections.reverse(toRemove);
         int excess = this.map.size() - cap;
         for (int i = 0; i < excess && i < toRemove.size(); i++) {
            this.map.remove(toRemove.get(i));
         }
      }
   }
}
