package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.HexCoord;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;

public final class ProPathSearch {
   private ProPathSearch() {
   }

   public static ProPathSearch.PathResult findAStarPath(
      SolverContext ctx,
      Set<HexCoord> from,
      Set<HexCoord> target,
      Map<HexCoord, String> placements,
      Random rng,
      long deadlineNs,
      boolean pro,
      SearchLimits limits
   ) {
      NoteGeometry g = ctx.geometry();
      AspectCosts costs = ctx.costs();
      double minStepCost = costs.minimumReachableCost();
      if (Double.isFinite(minStepCost) && !(minStepCost >= 5.0E11)) {
         PriorityQueue<ProPathSearch.PathEntry> pq = new PriorityQueue<>();
         Map<ProPathSearch.PathKey, Double> best = new HashMap<>();
         long serial = 0L;

         for (HexCoord start : from) {
            Integer aid = costs.idOf(aspectAt(g, placements, start));
            if (aid >= 0) {
               double h = HexDistance.pointToSet(start, target) * minStepCost;
               ProPathSearch.PathState ps = new ProPathSearch.PathState(start, aid, 0.0, serial++, null);
               pq.add(new ProPathSearch.PathEntry(start, aid, 0.0, h, ps.serial, ps));
               best.put(new ProPathSearch.PathKey(start, aid), 0.0);
            }
         }

         int expansions = 0;
         SolveBudget budget = new SolveBudget(deadlineNs, limits == null ? 120000 : limits.effectiveMaxExpansions());

         while (!pq.isEmpty()) {
            if (!budget.shouldContinue()) {
               return ProPathSearch.PathResult.fail(budget.stopReason(), expansions);
            }

            expansions++;
            ProPathSearch.PathEntry cur = pq.poll();
            Double known = best.get(new ProPathSearch.PathKey(cur.hex, cur.aspect));
               if (known != null && !(cur.g > known + 1.0E-9)) {
                  if (target.contains(cur.hex)) {
                     return ProPathSearch.PathResult.ok(reconstructPath(cur.state, g, costs), expansions);
                  }

               int[] dirs = new int[]{0, 1, 2, 3, 4, 5};
               shuffle(dirs, rng);

               for (int dir : dirs) {
                  HexCoord n = cur.hex.neighbor(dir);
                  String fixed = g.fixedAspect().get(n);
                  if (fixed == null) {
                     fixed = placements.get(n);
                  }

                  if (fixed != null) {
                     Integer nid = costs.idOf(fixed);
                     if (nid >= 0 && costs.catalog().areRelatedByTag(costs.aspect(cur.aspect).tag(), costs.aspect(nid).tag())) {
                        ProPathSearch.PathKey key = new ProPathSearch.PathKey(n, nid);
                        double ng = cur.g;
                        if (ng + 1.0E-9 < best.getOrDefault(key, 1.0E12)) {
                           best.put(key, ng);
                           ProPathSearch.PathState ns = new ProPathSearch.PathState(n, nid, ng, serial++, cur.state);
                           double nf = ng + HexDistance.pointToSet(n, target) * minStepCost;
                           pq.add(new ProPathSearch.PathEntry(n, nid, ng, nf, ns.serial, ns));
                        }
                     }
                  } else if (g.blanks().contains(n)) {
                     int[] candidates = candidateAspects(g, costs, cur.aspect, target, n, rng, pro, limits == null ? 16 : limits.effectiveCandidateLimit());

                     for (int nid : candidates) {
                        // safe() 负片邻接规则：关联要素不放负片隔壁
                        if (nid != cur.aspect && g.isSafeFromNegative(n, costs.aspect(nid).tag())) {
                           double stepCost = costs.unitCost(nid);
                           if (!(stepCost >= 5.0E11)) {
                              double ng = cur.g + stepCost;
                              ProPathSearch.PathKey key = new ProPathSearch.PathKey(n, nid);
                              if (!(ng + 1.0E-9 >= best.getOrDefault(key, 1.0E12)) && !containsRecentHex(cur.state, n, 48)) {
                                 best.put(key, ng);
                                 ProPathSearch.PathState ns = new ProPathSearch.PathState(n, nid, ng, serial++, cur.state);
                                 int hd = HexDistance.pointToSet(n, target);
                                 double nf = ng + hd * minStepCost;
                                 if (pro) {
                                    nf += rng.nextDouble() * 1.0E-7;
                                 }

                                 pq.add(new ProPathSearch.PathEntry(n, nid, ng, nf, ns.serial, ns));
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         return ProPathSearch.PathResult.fail(SolveFailure.Code.NO_PATH, expansions);
      } else {
         return ProPathSearch.PathResult.fail(SolveFailure.Code.NO_PATH);
      }
   }

   private static int[] candidateAspects(
      NoteGeometry g, AspectCosts costs, int current, Set<HexCoord> target, HexCoord position, Random rng, boolean pro, int candidateLimit
   ) {
      int[] all = g.compat[current];
      int limit = pro ? candidateLimit : all.length;
      if (limit > 0 && all.length > limit) {
         LinkedHashSet<Integer> selected = new LinkedHashSet<>();
         int cheap = Math.min(5, all.length);

         for (int i = 0; i < cheap; i++) {
            selected.add(all[i]);
         }

         for (int d = 0; d < 6 && selected.size() < limit; d++) {
            HexCoord nb = position.neighbor(d);
            if (target.contains(nb)) {
               String targetAspect = g.fixedAspect().get(nb);
               int tid = costs.idOf(targetAspect);
               if (tid >= 0) {
                  for (int x : all) {
                     if (x == tid || costs.catalog().areRelatedByTag(costs.aspect(x).tag(), costs.aspect(tid).tag())) {
                        selected.add(x);
                        if (selected.size() >= limit) {
                           break;
                        }
                     }
                  }
               }
            }
         }

         int attempts = Math.min(12, all.length);

         while (selected.size() < limit && attempts-- > 0) {
            selected.add(all[rng.nextInt(all.length)]);
         }

         return selected.stream().mapToInt(Integer::intValue).toArray();
      } else {
         return all;
      }
   }

   private static String aspectAt(NoteGeometry g, Map<HexCoord, String> placements, HexCoord h) {
      String x = g.fixedAspect().get(h);
      return x != null ? x : placements.get(h);
   }

   private static boolean containsRecentHex(ProPathSearch.PathState s, HexCoord hex, int maxDepth) {
      int n = 0;

      while (s != null && n++ < maxDepth) {
         if (s.hex.equals(hex)) {
            return true;
         }

         s = s.parent;
      }

      return false;
   }

   private static List<ProPathSearch.Placement> reconstructPath(ProPathSearch.PathState end, NoteGeometry g, AspectCosts costs) {
      List<ProPathSearch.Placement> reverse = new ArrayList<>();

      for (ProPathSearch.PathState s = end; s != null; s = s.parent) {
         if (s.parent != null && g.fixedAspect().get(s.hex) == null) {
            reverse.add(new ProPathSearch.Placement(s.hex, costs.aspect(s.aspect).tag()));
         }
      }

      Collections.reverse(reverse);
      LinkedHashMap<HexCoord, ProPathSearch.Placement> unique = new LinkedHashMap<>();

      for (ProPathSearch.Placement p : reverse) {
         unique.put(p.hex, p);
      }

      return new ArrayList<>(unique.values());
   }

   private static void shuffle(int[] a, Random rng) {
      for (int i = a.length - 1; i > 0; i--) {
         int j = rng.nextInt(i + 1);
         int t = a[i];
         a[i] = a[j];
         a[j] = t;
      }
   }

   private static final class PathEntry implements Comparable<ProPathSearch.PathEntry> {
      final HexCoord hex;
      final int aspect;
      final double g;
      final double f;
      final long serial;
      final ProPathSearch.PathState state;

      PathEntry(HexCoord hex, int aspect, double g, double f, long serial, ProPathSearch.PathState state) {
         this.hex = hex;
         this.aspect = aspect;
         this.g = g;
         this.f = f;
         this.serial = serial;
         this.state = state;
      }

      public int compareTo(ProPathSearch.PathEntry o) {
         int c = Double.compare(this.f, o.f);
         if (c != 0) {
            return c;
         }

         // 与本体自动连线一致：等长路径优先靠近棋盘中心
         c = Integer.compare(this.hex.centerDistance(), o.hex.centerDistance());
         if (c != 0) {
            return c;
         }

         c = Double.compare(this.g, o.g);
         return c != 0 ? c : Long.compare(this.serial, o.serial);
      }
   }

   private record PathKey(HexCoord hex, int aspect) {
   }

   public record PathResult(boolean found, List<ProPathSearch.Placement> path, SolveFailure failure, int expansions) {
      public PathResult(boolean found, List<ProPathSearch.Placement> path, SolveFailure failure) {
         this(found, path, failure, 0);
      }

      static ProPathSearch.PathResult ok(List<ProPathSearch.Placement> p, int expansions) {
         return new ProPathSearch.PathResult(true, p, SolveFailure.none(), expansions);
      }

      static ProPathSearch.PathResult ok(List<ProPathSearch.Placement> p) {
         return new ProPathSearch.PathResult(true, p, SolveFailure.none(), 0);
      }

      static ProPathSearch.PathResult fail(SolveFailure.Code c) {
         return new ProPathSearch.PathResult(false, List.of(), SolveFailure.of(c), 0);
      }

      static ProPathSearch.PathResult fail(SolveFailure.Code c, int expansions) {
         return new ProPathSearch.PathResult(false, List.of(), SolveFailure.of(c), expansions);
      }
   }

   public static final class PathState {
      public final HexCoord hex;
      public final int aspect;
      public final double g;
      public final long serial;
      public final ProPathSearch.PathState parent;

      public PathState(HexCoord hex, int aspect, double g, long serial, ProPathSearch.PathState parent) {
         this.hex = hex;
         this.aspect = aspect;
         this.g = g;
         this.serial = serial;
         this.parent = parent;
      }
   }

   public record Placement(HexCoord hex, String aspect) {
   }
}
