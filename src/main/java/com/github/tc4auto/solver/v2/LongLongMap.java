package com.github.tc4auto.solver.v2;

import java.util.Arrays;

/**
 * Open-addressing long -> long hashmap.
 * Capacity is always a power of two so that the index is (h &amp; (cap-1)).
 * Linear probing, load factor 0.7, tri-state cells (empty / used / deleted).
 *
 * Designed for hot loops in PathEngineV2 / SteinerEngineV2 where the GC cost of
 * HashMap&lt;Long, ...&gt; or boxed Long keys dominates.  Allocation-free per put/get
 * (modulo resize) and cache-friendly for sequential probing.
 *
 * Each used slot carries an optional {@code stamp} (initialised to 0, settable
 * via {@link #putStamped}) so that a transposition table can implement TTL.
 *
 * Not thread safe.
 */
public final class LongLongMap {
   private static final byte EMPTY = 0;
   private static final byte USED = 1;
   private static final byte DELETED = 2;

   private long[] keys;
   private long[] values;
   private long[] stamps;
   private byte[] states;
   private int capacity;
   private int size;
   private int mask;
   private int resizeThreshold;

   public LongLongMap(int initialCapacity) {
      int cap = nextPow2(Math.max(4, initialCapacity));
      this.keys = new long[cap];
      this.values = new long[cap];
      this.stamps = new long[cap];
      this.states = new byte[cap];
      this.capacity = cap;
      this.mask = cap - 1;
      this.size = 0;
      this.resizeThreshold = (int) (cap * 0.7);
   }

   private static int nextPow2(int v) {
      int n = 1;
      while (n < v) {
         n <<= 1;
      }
      return n;
   }

   public void clear() {
      Arrays.fill(this.states, (byte) 0);
      this.size = 0;
   }

   public int size() {
      return this.size;
   }

   public int capacity() {
      return this.capacity;
   }

   public boolean contains(long key) {
      int idx = probe(key, false);
      return idx >= 0 && this.states[idx] == USED;
   }

   public long getOrDefault(long key, long defaultValue) {
      int idx = probe(key, false);
      if (idx >= 0 && this.states[idx] == USED) {
         return this.values[idx];
      }
      return defaultValue;
   }

   public void put(long key, long value) {
      putStamped(key, value, 0L);
   }

   /**
    * Insert with an associated "stamp" (used by transposition tables to
    * implement TTL / generation counters).
    */
   public void putStamped(long key, long value, long stamp) {
      if (this.size >= this.resizeThreshold) {
         resize();
      }
      int idx = probe(key, true);
      if (this.states[idx] != USED) {
         this.states[idx] = USED;
         this.keys[idx] = key;
         this.size++;
      }
      this.values[idx] = value;
      this.stamps[idx] = stamp;
   }

   public long stamp(long key) {
      int idx = probe(key, false);
      if (idx >= 0 && this.states[idx] == USED) {
         return this.stamps[idx];
      }
      return -1L;
   }

   private void resize() {
      int oldCap = this.capacity;
      long[] oldKeys = this.keys;
      long[] oldValues = this.values;
      byte[] oldStates = this.states;
      long[] oldStamps = this.stamps;

      int newCap = oldCap << 1;
      this.capacity = newCap;
      this.mask = newCap - 1;
      this.keys = new long[newCap];
      this.values = new long[newCap];
      this.stamps = new long[newCap];
      this.states = new byte[newCap];
      this.resizeThreshold = (int) (newCap * 0.7);
      this.size = 0;

      for (int i = 0; i < oldCap; i++) {
         if (oldStates[i] == USED) {
            long k = oldKeys[i];
            int idx = probe(k, true);
            this.states[idx] = USED;
            this.keys[idx] = k;
            this.values[idx] = oldValues[i];
            this.stamps[idx] = oldStamps[i];
            this.size++;
         }
      }
   }

   /**
    * Linear probe.  If {@code forInsert} is true we return the first empty or
    * deleted slot (insertion point).  Otherwise we return -1 if not found.
    */
   private int probe(long key, boolean forInsert) {
      int h = spread(key);
      int idx = h & this.mask;
      while (true) {
         byte s = this.states[idx];
         if (s == EMPTY) {
            return forInsert ? idx : -1;
         }
         if (s == USED && this.keys[idx] == key) {
            return idx;
         }
         idx = (idx + 1) & this.mask;
      }
   }

   private static int spread(long h) {
      long x = h * 0x9E3779B97F4A7C15L;
      return (int) (x ^ (x >>> 32));
   }

   /** Snapshot of all used keys.  Allocates a new array. */
   public long[] keys() {
      long[] out = new long[this.size];
      int j = 0;
      for (int i = 0; i < this.capacity; i++) {
         if (this.states[i] == USED) {
            out[j++] = this.keys[i];
         }
      }
      return out;
   }

   public long[] values() {
      long[] out = new long[this.size];
      int j = 0;
      for (int i = 0; i < this.capacity; i++) {
         if (this.states[i] == USED) {
            out[j++] = this.values[i];
         }
      }
      return out;
   }
}