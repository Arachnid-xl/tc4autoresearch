package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.CellView;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.solver.domain.NoteView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.Map.Entry;

/**
 * 1.0.8：连通所需空白格的<b>最小预算</b>。
 *
 * <p><b>要解决的问题</b>：1.0.8 初版的前置体检用「最远两组锚点距离 d &gt; 空白格数 + 1
 * 就判定无解」。这个判据<b>是错的</b> —— 它假设路径只能走空白格，
 * 但实际上路径可以穿过<b>已经放了要素的锚点格 / 固定格</b>（那些格子不需要再填）。
 * 结果就是：明明能解的笔记会被误判为「几何上无解」而硬拦掉。</p>
 *
 * <p><b>正确判据</b>：把「填一个空白格」看作代价 1，「穿过已有要素的格子」看作代价 0，
 * 求连通各组锚点所需的<b>最小空白格数</b>。若这个最小值 &gt; 棋盘上的空白格总数，
 * 才真的无解。</p>
 *
 * <p><b>算法</b>：0-1 BFS（Dijkstra 的 0/1 权重特化）。
 * 格子代价：空白 = 1，锚点/固定 = 0，负片 = 不可通行。</p>
 *
 * <p><b>保守性（重要）</b>：这里只算「格子数」，<b>不</b>校验「该格子能放什么要素
 * 才能连上邻居」，也不校验要素与负片的邻接禁忌。因此算出来的预算是<b>下界</b>
 * （真正的需求只会更高）。用下界判「无解」是<b>安全</b>的 ——
 * 下界已经超过可用空白格时必然无解；下界没超时不一定能解，但那时我们不拦，
 * 让搜索去试。</p>
 */
public final class ConnectivityBudget {
   /** 不可通行。 */
   private static final int BLOCKED = Integer.MAX_VALUE;
   /** 「完全连不到」的哨兵值（避免和真实预算混淆）。 */
   private static final int UNREACHABLE = Integer.MAX_VALUE / 4;

   private ConnectivityBudget() {
   }

   /**
    * 连通预算报告。
    *
    * @param minBlanksNeeded 连通所有锚点组所需的最小空白格数（-1 = 无需连通）
    * @param availableBlanks 棋盘上的空白格总数
    * @param hardestPair 最难连通的那对锚点组（用于诊断文案）
    */
   public record Budget(int minBlanksNeeded, int availableBlanks, Pair hardestPair) {
      /**
       * 是否确定无解。
       *
       * <p>只有「最小需求 &gt; 可用空白」才判无解 —— 下界判据，<b>不会误杀</b>能解的盘。</p>
       */
      public boolean impossible() {
         return this.minBlanksNeeded > this.availableBlanks;
      }

      /** 余量（≥0 时说明预算够用）。 */
      public int slack() {
         return this.availableBlanks - this.minBlanksNeeded;
      }
   }

   /**
    * 一对锚点组。
    *
    * @param a 第一组的代表格
    * @param b 第二组的代表格
    * @param cost 这两组的最小空白格需求
    */
   public record Pair(HexCoord a, HexCoord b, int cost) {
   }

   /**
    * 计算连通预算。
    *
    * <p>优先使用 {@link NoteGeometry#components()} —— 那是本体规则下的权威分组
    * （按要素「相关」关系合并，不是按单纯相邻）。拿不到几何时退回按相邻分组。</p>
    *
    * @param geometry 几何信息（可为 null）
    * @param note 笔记视图（geometry 为 null 时使用）
    */
   public static ConnectivityBudget.Budget of(NoteGeometry geometry, NoteView note) {
      NoteView view = geometry != null ? geometry.note() : note;
      if (view == null || view.cells() == null || view.cells().isEmpty()) {
         return new ConnectivityBudget.Budget(-1, 0, null);
      }

      Map<HexCoord, CellView> cells = view.cells();

      // ---- 收集锚点格与空白格 ----
      List<HexCoord> anchors = new ArrayList<>();
      int blanks = 0;

      for (Entry<HexCoord, CellView> e : cells.entrySet()) {
         CellView c = e.getValue();
         if (c == null) {
            continue;
         }

         if (c.kind() == CellView.Kind.ANCHOR) {
            anchors.add(e.getKey());
         } else if (c.kind() == CellView.Kind.FREE) {
            blanks++;
         }
      }

      if (anchors.size() <= 1) {
         return new ConnectivityBudget.Budget(-1, blanks, null);
      }

      // ---- 分组 ----
      List<List<HexCoord>> groups = geometry != null
         ? anchorGroupsFromGeometry(geometry, anchors)
         : groupAnchorsByAdjacency(anchors);

      if (groups.size() <= 1) {
         // 所有锚点已经连成一片 —— 不需要空白格。
         return new ConnectivityBudget.Budget(0, blanks, null);
      }

      // ---- 两两求最小空白格需求，取最难的一对 ----
      int worst = 0;
      Pair worstPair = null;

      for (int i = 0; i < groups.size(); i++) {
         for (int j = i + 1; j < groups.size(); j++) {
            int cost = minBlanksBetween(groups.get(i), groups.get(j), cells);
            if (cost > worst) {
               worst = cost;
               worstPair = new Pair(groups.get(i).get(0), groups.get(j).get(0), cost);
            }
         }
      }

      return new ConnectivityBudget.Budget(worst, blanks, worstPair);
   }

   /**
    * 用 {@link NoteGeometry} 的权威分组（按要素相关性合并）取「含锚点的组」。
    */
   private static List<List<HexCoord>> anchorGroupsFromGeometry(NoteGeometry geometry, List<HexCoord> anchors) {
      Set<HexCoord> anchorSet = new HashSet<>(anchors);
      List<List<HexCoord>> groups = new ArrayList<>();

      for (Set<HexCoord> comp : geometry.components()) {
         List<HexCoord> withAnchors = new ArrayList<>();

         for (HexCoord h : comp) {
            if (anchorSet.contains(h)) {
               withAnchors.add(h);
            }
         }

         if (!withAnchors.isEmpty()) {
            groups.add(withAnchors);
         }
      }

      // 兜底：几何里没覆盖到的锚点单独成组（不该发生，但别漏）。
      if (groups.isEmpty()) {
         return groupAnchorsByAdjacency(anchors);
      }

      return groups;
   }

   /**
    * 退化分组：只按「格子相邻」把锚点聚成组。
    *
    * <p>仅在拿不到 {@link NoteGeometry} 时使用（例如批量预筛的快捷路径）。</p>
    */
   private static List<List<HexCoord>> groupAnchorsByAdjacency(List<HexCoord> anchors) {
      Set<HexCoord> anchorSet = new HashSet<>(anchors);
      List<List<HexCoord>> groups = new ArrayList<>();
      Set<HexCoord> seen = new HashSet<>();

      for (HexCoord a : anchors) {
         if (seen.contains(a)) {
            continue;
         }

         List<HexCoord> group = new ArrayList<>();
         ArrayDeque<HexCoord> queue = new ArrayDeque<>();
         queue.add(a);
         seen.add(a);

         while (!queue.isEmpty()) {
            HexCoord cur = queue.removeFirst();
            group.add(cur);

            for (int d = 0; d < 6; d++) {
               HexCoord nb = cur.neighbor(d);
               if (anchorSet.contains(nb) && !seen.contains(nb)) {
                  seen.add(nb);
                  queue.addLast(nb);
               }
            }
         }

         groups.add(group);
      }

      return groups;
   }

   /**
    * 求两组之间连通的最小空白格需求（0-1 BFS）。
    *
    * <p>代价模型：空白格 = 1（要填），锚点/固定格 = 0（已有要素），负片 = 不可通行，
    * 不在棋盘上的格子 = 不可通行（与求解器的落子模型一致）。</p>
    */
   private static int minBlanksBetween(
      List<HexCoord> from, List<HexCoord> to, Map<HexCoord, CellView> cells
   ) {
      Set<HexCoord> targets = new HashSet<>(to);
      Map<HexCoord, Integer> dist = new HashMap<>();

      // 0-1 BFS：代价 0 的边塞队首，代价 1 的边塞队尾。
      PriorityQueue<Step> pq = new PriorityQueue<>(Comparator.comparingInt(Step::cost));
      Set<HexCoord> done = new HashSet<>();

      for (HexCoord start : from) {
         dist.put(start, 0);
         pq.add(new Step(start, 0));
      }

      while (!pq.isEmpty()) {
         Step cur = pq.poll();
         if (!done.add(cur.hex())) {
            continue;
         }

         if (targets.contains(cur.hex())) {
            return cur.cost();
         }

         for (int d = 0; d < 6; d++) {
            HexCoord nb = cur.hex().neighbor(d);
            if (done.contains(nb)) {
               continue;
            }

            int stepCost = stepCost(nb, cells);
            if (stepCost == BLOCKED) {
               continue;
            }

            int nd = cur.cost() + stepCost;
            Integer old = dist.get(nb);

            if (old == null || nd < old) {
               dist.put(nb, nd);
               pq.add(new Step(nb, nd));
            }
         }
      }

      // 到不了 —— 视为不可连通（预算无穷大）。
      return UNREACHABLE;
   }

   /** 进入某格的代价。 */
   private static int stepCost(HexCoord h, Map<HexCoord, CellView> cells) {
      CellView c = cells.get(h);
      if (c == null) {
         // 不在棋盘上的格子 —— 不可通行。
         return BLOCKED;
      }

      return switch (c.kind()) {
         case FREE -> 1;
         case ANCHOR, FIXED -> 0;
         case BLOCKED, OUT_OF_BOARD -> BLOCKED;
      };
   }

   private record Step(HexCoord hex, int cost) {
   }
}
