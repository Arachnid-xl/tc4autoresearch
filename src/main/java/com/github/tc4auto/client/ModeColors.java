package com.github.tc4auto.client;

import com.github.tc4auto.config.SolveMode;
import java.util.EnumMap;
import java.util.Map;

public final class ModeColors {
   public static final int FLASH = -10835482;
   public static final int PRO = -1007536;
   public static final int ULTRA = -16711691;
   public static final int MAX = -6586400;
   private static final Map<SolveMode, Integer> BY_MODE = new EnumMap<>(SolveMode.class);

   private ModeColors() {
   }

   public static int of(SolveMode mode) {
      Integer c = BY_MODE.get(mode);
      return c == null ? -6586400 : c;
   }

   static {
      BY_MODE.put(SolveMode.FLASH, -10835482);
      BY_MODE.put(SolveMode.PRO, -1007536);
      BY_MODE.put(SolveMode.ULTRA, -16711691);
      BY_MODE.put(SolveMode.MAX, -6586400);
   }
}
