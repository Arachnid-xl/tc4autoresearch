package com.github.tc4auto.config;

/**
 * 1.0.11 新增：<b>解算目标选择器</b>（功能 D）。
 *
 * <p><b>解决的问题</b>：原来档位（FLASH / PRO / MAX / ULTRA）同时混合了
 * 两个互相冲突的优化目标：</p>
 * <ul>
 *   <li><b>连通优先</b> —— 只要能连通就行，要素多耗一点无所谓；</li>
 *   <li><b>省料优先</b> —— 在能连通的前提下尽量省要素 / 省墨水。</li>
 * </ul>
 *
 * <p>这两个目标的最优解<b>不一样</b>。同一条棋盘，
 * 「最省料」的那条路可能又长又刁钻（要绕远路接上最后几个锚点），
 * 而「最短连通」的那条路可能要多用好几个要素。
 * 以前玩家只能通过换档位来间接调这两个维度，很别扭。</p>
 *
 * <p><b>1.0.11 的做法</b>：把这两个目标<b>从档位里拆出来，变成正交的第二个旋钮</b>。
 * 玩家选档位（要多少算力/时间）+ 选目标（省料还是保连通），
 * 两个维度自由组合。求解器按目标决定<b>候选解的取舍标准</b>。</p>
 *
 * <p><b>默认值</b>：{@link #BALANCED}。
 * 它在两者之间取平衡 —— 连通解和精确解都收，
 * 但优先保留已经连通的那一个（宁可多耗一点料也不要交一个解不开的摆法）。</p>
 */
public enum SolveGoal {
   /**
    * 平衡（默认）：连通解与精确解都接受，
    * 但同等条件下优先要素更省的那个。
    */
   BALANCED("balanced", "平衡", "平衡：连通与省料兼顾，优先要素更省的连通解。"),
   /**
    * 连通优先：<b>只要连得通就行</b>。
    *
    * <p>要素消耗<b>不参与</b>取舍 —— 一个只放 3 个要素但绕远路的解
    * 会赢过一个放 8 个要素但直连的解。对「材料快没了但急需过这道关」的
    * 玩家最有用。</p>
    */
   CONNECTIVITY("connectivity", "连通优先", "连通优先：只要能连通即可，要素消耗不参与取舍。"),
   /**
    * 省料优先：在<b>保证连通</b>的前提下尽量省要素 / 省墨水。
    *
    * <p>取舍标准<b>严格</b>于连通优先：只有当新解既连通又更省时才替换 incumbent。
    * 代价是搜索更慢（要等精确搜索那一阶段）。</p>
    */
   ECONOMY("economy", "省料优先", "省料优先：在保证连通的前提下尽量省要素与墨水。");

   public static final SolveGoal DEFAULT = BALANCED;

   private final String id;
   private final String shortNameFallback;
   private final String descriptionFallback;

   SolveGoal(String id, String shortName, String description) {
      this.id = id;
      this.shortNameFallback = shortName;
      this.descriptionFallback = description;
   }

   public String id() {
      return this.id;
   }

   public String shortName() {
      return this.shortNameFallback;
   }

   public String shortNameKey() {
      return "tc4auto.goal." + this.id + ".short";
   }

   public String description() {
      return this.descriptionFallback;
   }

   public String descriptionKey() {
      return "tc4auto.goal." + this.id + ".desc";
   }

   public String descriptionOneLine() {
      return this.descriptionFallback.split("\n")[0];
   }

   /**
    * 这个目标是否要求「更省的解必须连通」。
    *
    * <p>{@link #CONNECTIVITY} 返回 false —— 它根本不看要素成本，
    * 所以任何连通解都可以直接替换 incumbent。</p>
    */
   public boolean requiresConnectivity() {
      return this != CONNECTIVITY;
   }

   /**
    * 这个目标是否把「要素成本」纳入取舍。
    *
    * <p>只有 {@link #CONNECTIVITY} 不看成本。</p>
    */
   public boolean weightsCost() {
      return this != CONNECTIVITY;
   }

   public static SolveGoal byId(String id) {
      if (id == null) {
         return DEFAULT;
      }

      for (SolveGoal g : values()) {
         if (g.id.equalsIgnoreCase(id)) {
            return g;
         }
      }

      return DEFAULT;
   }
}
