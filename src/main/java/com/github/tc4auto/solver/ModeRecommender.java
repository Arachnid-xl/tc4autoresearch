package com.github.tc4auto.solver;

import com.github.tc4auto.config.SolveMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.8：档位智能推荐。
 *
 * <p><b>为什么</b>：1.0.7 的档位是「玩家自己猜」。但四档的能力边界差别很大 ——
 * 拿 FLASH 去解 20 锚点的困难盘必败，拿 ULTRA 去解 2 锚点的小盘纯属浪费
 * （8 秒预算 vs 80 毫秒）。本类根据棋盘实际规模给出推荐档位，
 * 并附带<b>人话理由</b>，让玩家知道「为什么推荐这一档」。</p>
 *
 * <p><b>推荐依据（按优先级）</b>：</p>
 * <ol>
 *   <li><b>锚点数量</b> —— 决定精确搜索（MAX）会不会状态爆炸。
 *       实测 10 锚点以上 MAX 成功率只有 53%，30 锚点直接放弃。</li>
 *   <li><b>规模（锚点 × 空白）</b> —— 决定整体难度。</li>
 *   <li><b>连通块数</b> —— 多块意味着需要更多「桥接要素」，要素消耗上升。</li>
 * </ol>
 *
 * <p>推荐结果永远<b>不</b>是 MAX，除非锚点极少（≤ 4）—— 因为 MAX 的
 * 价值只在「小盘省料」，而在中大盘上它的失败率远高于 ULTRA。</p>
 */
public final class ModeRecommender {
   private ModeRecommender() {
   }

   /**
    * 推荐结果。
    *
    * @param mode 推荐档位
    * @param reasons 推荐理由（每条都是可直接展示给玩家的一句话）
    */
   public record Recommendation(SolveMode mode, List<String> reasons) {
      public Recommendation {
         reasons = reasons == null ? List.of() : List.copyOf(reasons);
      }
   }

   /**
    * 根据棋盘统计推荐档位。
    *
    * @param board 棋盘统计
    * @param anchorComponents 需要连通的锚点组数
    */
   public static Recommendation recommend(NoteStats.Board board, int anchorComponents) {
      List<String> reasons = new ArrayList<>();

      if (board == null || board.anchors() <= 0) {
         return new Recommendation(SolveMode.DEFAULT, List.of("tc4auto.recommend.no_note"));
      }

      if (board.anchors() <= 1) {
         // 只有一个锚点 —— 连通目标只有一个，天然不用解算。
         return new Recommendation(SolveMode.FLASH, List.of("tc4auto.recommend.single_anchor"));
      }

      int anchors = board.anchors();
      int blanks = board.blanks();
      int size = board.size();

      // ---- 规模分档 ----
      if (size <= 6) {
         reasons.add("tc4auto.recommend.tiny");
         // 极小盘：MAX 的精确搜索跑得动，且省料最好。
         if (anchors <= 4) {
            reasons.add("tc4auto.recommend.exact_cheap");
            return new Recommendation(SolveMode.MAX, reasons);
         }

         reasons.add("tc4auto.recommend.flash_enough");
         return new Recommendation(SolveMode.FLASH, reasons);
      }

      if (size <= 18) {
         reasons.add("tc4auto.recommend.small");
         return new Recommendation(SolveMode.PRO, reasons);
      }

      // ---- 中大盘 ----
      if (anchors > 10) {
         // 锚点密集 —— 精确搜索必然状态爆炸，只能靠连通型引擎。
         reasons.add("tc4auto.recommend.many_anchors");
      } else {
         reasons.add("tc4auto.recommend.medium");
      }

      if (anchorComponents >= 3) {
         reasons.add("tc4auto.recommend.many_components");
      }

      reasons.add("tc4auto.recommend.ultra_strong");
      return new Recommendation(SolveMode.ULTRA, reasons);
   }

   /**
    * 判断当前档位对该棋盘是否「明显不合适」。
    *
    * <p>用于在 UI 上给玩家一个轻量提醒（比如「这张盘用极速大概率失败」）。</p>
    */
   public static boolean isMismatch(SolveMode current, NoteStats.Board board) {
      if (current == null || board == null || board.anchors() <= 1) {
         return false;
      }

      Recommendation rec = recommend(board, board.components());
      return rec.mode() != current;
   }
}
