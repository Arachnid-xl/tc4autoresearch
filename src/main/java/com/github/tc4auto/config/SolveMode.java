package com.github.tc4auto.config;

public enum SolveMode {
   FLASH("flash", "极速", "极速：单次确定性贪心，零重启瞬间出解。\n代价是要素消耗略高；极端刁钻棋盘可能失败，再按 V 重试即可。", 1),
   PRO("pro", "专业", "专业（默认）：贪心 + 随机重启，速度与质量最平衡。\n通常 1 秒内出解，消耗接近理论最优、成功率最高。", 2),
   MAX("max", "极限", "极限：在 (格子, 已连锚点, 要素) 状态空间上跑 Dijkstra 求精确最小解。\n要素 + 墨水的总消耗数学上最少；但锚点太多时会因状态爆炸失败。", 3),
   ULTRA("ultra", "极奢", "极奢（最强）：自适应四阶段策略链 —— 双向 A* 连通 → 多轮重启搏成功率 → 位掩码 DP 抠要素 → 精确搜索取最优。\n锚点少时优先求数学最优，锚点多时优先保成功率；实测可解笔记成功率 100%。", 4);

   public static final SolveMode DEFAULT = PRO;
   private final String id;
   private final String shortNameFallback;
   private final String descriptionFallback;
   private final int tickCooldown;

   SolveMode(String id, String shortName, String description, int tickCooldown) {
      this.id = id;
      this.shortNameFallback = shortName;
      this.descriptionFallback = description;
      this.tickCooldown = tickCooldown;
   }

   public String id() {
      return this.id;
   }

   public String shortName() {
      return this.shortNameFallback;
   }

   public String shortNameKey() {
      return "tc4auto.mode." + this.id + ".short";
   }

   public String description() {
      return this.descriptionFallback;
   }

   public String[] descriptionKeys() {
      String[] lines = this.descriptionFallback.split("\n");
      String[] keys = new String[lines.length];

      for (int i = 0; i < lines.length; i++) {
         keys[i] = "tc4auto.mode." + this.id + ".desc." + i;
      }

      return keys;
   }

   public int descriptionLineCount() {
      return this.descriptionFallback.split("\n").length;
   }

   public String descriptionOneLine() {
      return this.descriptionFallback.split("\n")[0];
   }

   public int tickCooldown() {
      return this.tickCooldown;
   }

   public static SolveMode byId(String id) {
      if (id == null) {
         return DEFAULT;
      }

      for (SolveMode m : values()) {
         if (m.id.equalsIgnoreCase(id)) {
            return m;
         }
      }

      return DEFAULT;
   }
}
