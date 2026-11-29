package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.CellView;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.solver.domain.NoteView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;

/**
 * 1.0.8：笔记棋盘统计。
 *
 * <p>用途：<b>在解算之前</b>就知道这张笔记长什么样 —— 多少锚点、多少空白、
 * 几个连通块。档位推荐、可行性预检、UI 徽章全都基于它。</p>
 *
 * <p><b>为什么不用 {@link NoteGeometry}</b>：{@code NoteGeometry.build} 在锚点
 * 少于 2 个时会直接返回「无效」—— 而统计恰恰要能在这种情况下照常给出数字
 * （告诉玩家「这张只有 1 个锚点，本来就不用解算」比报错更有用）。</p>
 *
 * <p>连通块口径与 {@code NoteGeometry} 一致：<b>锚点格 + 固定要素格</b>，
 * 两个相邻格要素「相关」（{@code areRelatedByTag}）则归入同一块。</p>
 */
public final class NoteStats {
   private NoteStats() {
   }

   /**
    * 棋盘统计。
    *
    * @param anchors 锚点格数（自带要素，必须连通的目标）
    * @param blanks 空白格数（可以放置要素的位置）
    * @param fixedCells 固定要素格数（自带要素，但不算锚点）
    * @param blockedCells 负片格数（不可通行、不可放置）
    * @param components 连通块数（锚点 + 固定要素按相关性合并）
    */
   public record Board(int anchors, int blanks, int fixedCells, int blockedCells, int components) {
      /** 难度规模指标：锚点数 × 空白格数。 */
      public int size() {
         return this.anchors * Math.max(1, this.blanks);
      }

      /** 锚点所属的连通块数（需要连通的组件数）。 */
      public int anchorComponents(int anchorComponentCount) {
         return anchorComponentCount;
      }
   }

   /** 空棋盘统计。 */
   public static final Board EMPTY = new Board(0, 0, 0, 0, 0);

   /**
    * 统计棋盘。
    *
    * @param note 笔记视图（可为 null）
    * @param catalog 要素目录（用于判定要素相关性）
    */
   public static Board of(NoteView note, CatalogView catalog) {
      if (note == null || note.cells() == null || note.cells().isEmpty()) {
         return EMPTY;
      }

      int anchors = 0;
      int blanks = 0;
      int fixed = 0;
      int blocked = 0;
      Map<HexCoord, String> aspectAt = new HashMap<>();

      for (Entry<HexCoord, CellView> e : note.cells().entrySet()) {
         CellView cell = e.getValue();
         if (cell == null) {
            continue;
         }

         switch (cell.kind()) {
            case ANCHOR -> {
               anchors++;
               if (cell.aspectTag() != null) {
                  aspectAt.put(e.getKey(), cell.aspectTag());
               }
            }
            case FIXED -> {
               fixed++;
               if (cell.aspectTag() != null) {
                  aspectAt.put(e.getKey(), cell.aspectTag());
               }
            }
            case FREE -> blanks++;
            case BLOCKED -> blocked++;
            case OUT_OF_BOARD -> {
            }
         }
      }

      return new Board(anchors, blanks, fixed, blocked, countComponents(aspectAt, catalog));
   }

   /**
    * 计算「锚点 + 固定要素」的连通块数。
    *
    * <p>用并查集：相邻两格都带要素且两者「相关」时合并。</p>
    */
   public static int countComponents(Map<HexCoord, String> aspectAt, CatalogView catalog) {
      if (aspectAt == null || aspectAt.isEmpty()) {
         return 0;
      }

      Map<HexCoord, HexCoord> parent = new HashMap<>();

      for (HexCoord h : aspectAt.keySet()) {
         parent.put(h, h);
      }

      for (Entry<HexCoord, String> e : aspectAt.entrySet()) {
         HexCoord cur = e.getKey();
         String curAspect = e.getValue();

         for (int d = 0; d < 6; d++) {
            HexCoord nb = cur.neighbor(d);
            String nbAspect = aspectAt.get(nb);
            if (nbAspect == null) {
               continue;
            }

            if (related(catalog, curAspect, nbAspect)) {
               union(parent, cur, nb);
            }
         }
      }

      Set<HexCoord> roots = new HashSet<>();

      for (HexCoord h : parent.keySet()) {
         roots.add(find(parent, h));
      }

      return roots.size();
   }

   private static boolean related(CatalogView catalog, String a, String b) {
      if (catalog == null || a == null || b == null) {
         return false;
      }

      try {
         return catalog.areRelatedByTag(a, b);
      } catch (RuntimeException e) {
         return false;
      }
   }

   private static HexCoord find(Map<HexCoord, HexCoord> parent, HexCoord h) {
      HexCoord p = parent.get(h);
      if (p == null || p.equals(h)) {
         return h;
      }

      HexCoord root = find(parent, p);
      parent.put(h, root);
      return root;
   }

   private static void union(Map<HexCoord, HexCoord> parent, HexCoord a, HexCoord b) {
      HexCoord ra = find(parent, a);
      HexCoord rb = find(parent, b);
      if (!ra.equals(rb)) {
         parent.put(ra, rb);
      }
   }

   /**
    * 找出「带要素的格子」按相关性分组后的各组要素集合。
    *
    * <p>用于诊断：哪些锚点组之间需要「桥接要素」。</p>
    */
   public static List<List<String>> aspectGroups(NoteView note, CatalogView catalog) {
      List<List<String>> groups = new ArrayList<>();

      if (note == null || note.cells() == null) {
         return groups;
      }

      Map<HexCoord, String> aspectAt = new HashMap<>();

      for (Entry<HexCoord, CellView> e : note.cells().entrySet()) {
         CellView c = e.getValue();
         if (c != null && (c.kind() == CellView.Kind.ANCHOR || c.kind() == CellView.Kind.FIXED) && c.aspectTag() != null) {
            aspectAt.put(e.getKey(), c.aspectTag());
         }
      }

      Map<HexCoord, HexCoord> parent = new HashMap<>();

      for (HexCoord h : aspectAt.keySet()) {
         parent.put(h, h);
      }

      for (Entry<HexCoord, String> e : aspectAt.entrySet()) {
         for (int d = 0; d < 6; d++) {
            HexCoord nb = e.getKey().neighbor(d);
            String nbAspect = aspectAt.get(nb);
            if (nbAspect != null && related(catalog, e.getValue(), nbAspect)) {
               union(parent, e.getKey(), nb);
            }
         }
      }

      Map<HexCoord, List<String>> byRoot = new HashMap<>();

      for (Entry<HexCoord, String> e : aspectAt.entrySet()) {
         byRoot.computeIfAbsent(find(parent, e.getKey()), k -> new ArrayList<>()).add(e.getValue());
      }

      for (List<String> g : byRoot.values()) {
         groups.add(List.copyOf(g));
      }

      return groups;
   }
}
