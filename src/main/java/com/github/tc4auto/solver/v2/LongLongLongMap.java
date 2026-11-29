package com.github.tc4auto.solver.v2;

/**
 * Triple-long keyed hashmap (64-bit key in, 64-bit value out).
 *
 * Used by SteinerEngineV2 to pack (hexIdx, aspectId, mask) into a single
 * long:  {@code ((long)hexIdx << 40) | ((long)aspectId << 20) | (mask & 0xFFFFF)}.
 *
 * Internally identical to {@link LongLongMap} (open addressing, linear probing,
 * tri-state cells, load factor 0.7).  Kept as a separate type to keep the API
 * explicit at call sites and to allow independent capacity tuning if needed.
 */
public final class LongLongLongMap {
   private static final byte EMPTY = 0;
   private static final byte USED = 1;
   private static final byte DELETED = 2;

   private long[] keys;
   private long[] values;
   private byte[] states;
   private int capacity;
   private int size;
   private int mask;
   private int resizeThreshold;

   public LongLongLongMap(int initialCapacity) {
      int cap = nextPow2(Math.max(4, initialCapacity));
      this.keys = new long[cap];
      this.values = new long[cap];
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
      java.util.Arrays.fill(this.states, (byte) 0);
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
   }

   private void resize() {
      int oldCap = this.capacity;
      long[] oldKeys = this.keys;
      long[] oldValues = this.values;
      byte[] oldStates = this.states;

      int newCap = oldCap << 1;
      this.capacity = newCap;
      this.mask = newCap - 1;
      this.keys = new long[newCap];
      this.values = new long[newCap];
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
            this.size++;
         }
      }
   }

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