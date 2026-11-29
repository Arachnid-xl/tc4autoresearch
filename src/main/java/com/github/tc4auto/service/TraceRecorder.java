package com.github.tc4auto.service;

import com.github.tc4auto.solver.NoteGeometry;
import com.github.tc4auto.solver.domain.HexCoord;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 1.0.11：<b>解算轨迹录制</b>（功能 A，服务端部分）。
 *
 * <p><b>它做什么</b>：把求解器给出的「最终摆法」反推成一条
 * <b>有序的轨迹</b> —— 也就是「解算器是按什么顺序把路径连起来的」。</p>
 *
 * <p><b>为什么是反推而不是正放</b>：求解器内部是「选一个最大的锚点组件 →
 * 找一条路连到另一个组件 → 合并」，这个过程发生在 {@code ComponentChainer}
 * 内部，而且<b>没有把中间过程记录下来</b>。要正放就得给求解器加一条
 * 回调链 —— 那会动到搜索热路径（每次扩展都要回调），有拖慢搜索的风险。</p>
 *
 * <p>所以这里用<b>零侵入</b>的做法：从最终 placements 里，
 * 按「与锚点的连通距离」把格子分层 —— 距离锚点组件越近的格子，
 * 就是越早被连上的（求解器是从锚点往外生长的）。这样得到的轨迹
 * <b>忠实反映了求解器的生长顺序</b>，而且完全不碰求解器。</p>
 *
 * <p><b>分层算法</b>：</p>
 * <ol>
 *   <li>把所有锚点放进第 0 层（多源 BFS 的起点）。</li>
 *   <li>反复扫描：任何与已知层<b>相邻</b>的 placement 格子归入下一层。</li>
 *   <li>剩下的（被负片隔开、连不上的）放到最后一层。</li>
 * </ol>
 *
 * <p>这样得到的层数 = 解算路径的「深度」，层内顺序按坐标排序保证稳定。</p>
 */
public final class TraceRecorder {
   private TraceRecorder() {
   }

   /**
    * 轨迹的一步（服务端内部用）。
    *
    * @param index  第几步
    * @param q      列坐标
    * @param r      行坐标
    * @param tag    要素 tag
    * @param layer  层号（0 = 贴着锚点，越大越靠外）
    * @param anchor 该步所属的锚点组序号（-1 = 未归属）
    */
   public record TraceStep(int index, int q, int r, String tag, int layer, int anchor) {
   }

   /**
    * 从解算步骤里抽出「放置」步骤，转成坐标 → 要素的映射。
    *
    * <p>给 {@link #record} 的轻量版本用 —— 没有笔记几何时
    * 无法做锚点分层，但仍然能给出「按解算顺序排好的放置序列」，
    * 回放功能依然可用（只是少了个锚点归属）。</p>
    *
    * @param steps 解算步骤
    * @return 坐标 → 要素 tag（只含 PLACE 步骤）
    */
   public static Map<HexCoord, String> fromSteps(java.util.List<com.github.tc4auto.ResearchSolver.Step> steps) {
      Map<HexCoord, String> out = new java.util.LinkedHashMap<>();

      if (steps == null) {
         return out;
      }

      for (com.github.tc4auto.ResearchSolver.Step s : steps) {
         if (s.type() == com.github.tc4auto.ResearchSolver.Type.PLACE) {
            out.putIfAbsent(new HexCoord(s.q(), s.r()), s.a());
         }
      }

      return out;
   }

   /**
    * 录制轨迹。
    *
    * @param placements 最终摆法：坐标 → 要素 tag
    * @param geometry   笔记几何（用于拿到锚点）；可以为 null
    * @param maxSteps   最大步数（超出截断）
    * @return 轨迹步骤（已按生长顺序排好）
    */
   public static List<TraceStep> record(
      Map<HexCoord, String> placements, NoteGeometry geometry, int maxSteps
   ) {
      Set<HexCoord> anchors = geometry == null ? Set.of() : new HashSet<>(geometry.anchors());
      return record(placements, anchors, maxSteps);
   }

   /**
    * 1.0.11：录制轨迹（直接给锚点集合）。
    *
    * <p>这是<b>主入口</b> —— 调用方（{@code AutoResearchService}）手里
    * 拿得到的是解算结果里的锚点列表，不是完整的 {@link NoteGeometry}
    * （后者在求解上下文里，隔了几层拿不到）。</p>
    *
    * @param placements 最终摆法：坐标 → 要素 tag
    * @param anchors    锚点坐标集合；为空时退化为「纯坐标排序」
    * @param maxSteps   最大步数（超出截断）
    * @return 轨迹步骤（已按生长顺序排好）
    */
   public static List<TraceStep> record(
      Map<HexCoord, String> placements, Set<HexCoord> anchors, int maxSteps
   ) {
      List<TraceStep> out = new ArrayList<>();

      if (placements == null || placements.isEmpty()) {
         return out;
      }

      Set<HexCoord> anchorSet = anchors == null ? Set.of() : anchors;

      // 只关心「解算器放上去的」格子 —— 锚点自带要素，不算轨迹的一部分。
      List<HexCoord> cells = new ArrayList<>();

      for (HexCoord h : placements.keySet()) {
         if (!anchorSet.contains(h)) {
            cells.add(h);
         }
      }

      if (cells.isEmpty()) {
         return out;
      }

      Map<HexCoord, Integer> layer = layerize(cells, anchorSet);
      Map<HexCoord, Integer> anchorGroup = assignAnchorGroups(cells, anchorSet);

      // 稳定排序：先按层，再按坐标 —— 保证同一张笔记每次录出来的轨迹一样。
      cells.sort(
         (a, b) -> {
            int la = layer.getOrDefault(a, Integer.MAX_VALUE);
            int lb = layer.getOrDefault(b, Integer.MAX_VALUE);

            if (la != lb) {
               return Integer.compare(la, lb);
            }

            int qa = a.q();
            int qb = b.q();

            if (qa != qb) {
               return Integer.compare(qa, qb);
            }

            return Integer.compare(a.r(), b.r());
         }
      );

      int limit = Math.max(1, maxSteps);

      for (int i = 0; i < cells.size() && out.size() < limit; i++) {
         HexCoord h = cells.get(i);
         out.add(
            new TraceStep(
               out.size(),
               h.q(),
               h.r(),
               placements.get(h),
               layer.getOrDefault(h, 0),
               anchorGroup.getOrDefault(h, -1)
            )
         );
      }

      return out;
   }

   /**
    * 多源 BFS 分层：从锚点往外，一圈一圈地给格子贴层号。
    *
    * <p>解算器是从锚点组件<b>往外生长</b>的，所以「离锚点越近的格子
    * 越先被连上」—— 层的顺序 ≈ 生长顺序。</p>
    */
   private static Map<HexCoord, Integer> layerize(List<HexCoord> cells, Set<HexCoord> anchors) {
      Map<HexCoord, Integer> layer = new java.util.HashMap<>();
      Set<HexCoord> remaining = new HashSet<>(cells);
      Set<HexCoord> frontier = new HashSet<>(anchors);
      int current = 0;

      // 第一轮：贴着锚点的格子 = 第 1 层。
      while (!remaining.isEmpty() && !frontier.isEmpty() && current < 4096) {
         Set<HexCoord> next = new HashSet<>();

         for (HexCoord h : frontier) {
            for (int d = 0; d < 6; d++) {
               HexCoord nb = h.neighbor(d);

               if (remaining.remove(nb)) {
                  layer.put(nb, current + 1);
                  next.add(nb);
               }
            }
         }

         if (next.isEmpty()) {
            break;
         }

         frontier = next;
         current++;
      }

      // 连不上的（被负片隔开）：全部塞进最后一层。
      if (!remaining.isEmpty()) {
         int last = current + 1;

         for (HexCoord h : remaining) {
            layer.put(h, last);
         }
      }

      return layer;
   }

   /**
    * 给每个格子归属一个「锚点组」。
    *
    * <p>语义：<b>直接接在某个锚点组件上的那一跳</b> 属于该组件的组 ——
    * 回放时用来显示「这一步把 A 组接上了」。</p>
    *
    * <p><b>只标第一跳是有意的</b>：链路中间的格子同时挨着上一跳和新的一跳，
    * 归属哪边都有道理；硬要标反而会给出误导性的信息。
    * 没被标到的格子 {@code anchor = -1}（未归属），回放时按「中继步」处理。</p>
    */
   private static Map<HexCoord, Integer> assignAnchorGroups(List<HexCoord> cells, Set<HexCoord> anchors) {
      Map<HexCoord, Integer> group = new java.util.HashMap<>();
      List<Set<HexCoord>> components = new java.util.ArrayList<>();

      // 用本体的组件划分：同一组件的锚点算一组。
      for (Set<HexCoord> comp : anchorComponents(cells, anchors)) {
         components.add(comp);
      }

      int gi = 0;

      for (Set<HexCoord> comp : components) {
         Set<HexCoord> members = new HashSet<>(comp);

         for (HexCoord h : cells) {
            for (int d = 0; d < 6; d++) {
               if (members.contains(h.neighbor(d))) {
                  group.put(h, gi);
                  break;
               }
            }
         }

         gi++;
      }

      return group;
   }

   /**
    * 把锚点按 6 邻域 + 要素关联关系分组。
    *
    * <p>这里简化为「纯几何连通」—— 锚点之间的要素关联判断需要完整的
    * catalog，在回放场景里精度要求没那么高，几何连通足够表达
    * 「这一步连的是哪一堆」。</p>
    */
   private static List<Set<HexCoord>> anchorComponents(List<HexCoord> cells, Set<HexCoord> anchors) {
      List<Set<HexCoord>> comps = new ArrayList<>();
      Set<HexCoord> remaining = new HashSet<>(anchors);

      while (!remaining.isEmpty()) {
         HexCoord seed = remaining.iterator().next();
         Set<HexCoord> comp = new HashSet<>();
         ArrayList<HexCoord> queue = new ArrayList<>();
         queue.add(seed);
         comp.add(seed);
         remaining.remove(seed);

         for (int i = 0; i < queue.size(); i++) {
            HexCoord cur = queue.get(i);

            for (int d = 0; d < 6; d++) {
               HexCoord nb = cur.neighbor(d);

               if (remaining.remove(nb)) {
                  comp.add(nb);
                  queue.add(nb);
               }
            }
         }

         comps.add(comp);
      }

      return comps;
   }
}
