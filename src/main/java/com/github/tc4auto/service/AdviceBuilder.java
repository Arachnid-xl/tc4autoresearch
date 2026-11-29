package com.github.tc4auto.service;

import com.github.tc4auto.network.SolveAdvicePacket;
import com.github.tc4auto.solver.AspectRouteAdvisor;
import com.github.tc4auto.solver.ModeRecommender;
import com.github.tc4auto.solver.NoteStats;
import com.github.tc4auto.solver.PreFlightCheck;
import com.github.tc4auto.solver.SolveFailure;
import com.github.tc4auto.solver.SolverDiagnostics;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 1.0.8：把诊断结果翻译成「解题建议卡」。
 *
 * <p>输入是 {@link SolverDiagnostics.Diagnosis}（含发现项）与
 * {@link PreFlightCheck.Report}（含前置体检结论）；
 * 输出是一组带 lang key 的建议行，由 {@link SolveAdvicePacket} 传给客户端。</p>
 *
 * <p><b>为什么要「翻译」这一层</b>：诊断项是给开发者看的
 * （{@code SPAN_EXCEEDS_BLANKS}、{@code BRIDGE_AVAILABLE}）；
 * 建议卡是给玩家看的（「两个锚点隔了 12 格，但空白格只有 5 个 ——
 * 数学上连不上」）。两者的信息量一样，说法完全不同。</p>
 */
public final class AdviceBuilder {
   /** 最多展示的要素缺口条数。 */
   private static final int MAX_GAPS = 5;
   /** 最多展示的合成路线条数。 */
   private static final int MAX_ROUTES = 4;

   private AdviceBuilder() {
   }

   /**
    * 构建建议包。
    *
    * @param diagnosis 解算诊断（可为 null）
    * @param pre 前置体检（可为 null）
    * @param failure 失败码（可为 null）
    */
   public static SolveAdvicePacket build(
      SolverDiagnostics.Diagnosis diagnosis, PreFlightCheck.Report pre, SolveFailure.Code failure
   ) {
      List<SolveAdvicePacket.Line> lines = new ArrayList<>();

      // ---- 标题：优先用体检结论（更具体），否则用诊断发现 ----
      String headlineKey = "tc4auto.advice.headline.generic";
      String headlineArg = "";

      if (pre != null && pre.blocked()) {
         headlineKey = switch (pre.verdict()) {
            case BLOCKED -> "tc4auto.advice.headline.blocked";
            default -> "tc4auto.advice.headline.generic";
         };
         headlineArg = failure == null ? "" : failure.name();
      }

      // ---- 前置体检的原因 ----
      if (pre != null) {
         for (String reason : pre.reasons()) {
            lines.add(new SolveAdvicePacket.Line(SolveAdvicePacket.Kind.INFO, reason, ""));
         }
      }

      // ---- 诊断发现（跳过 INFO 级别的纯数据行） ----
      if (diagnosis != null) {
         for (SolverDiagnostics.Finding f : diagnosis.displayable()) {
            if (f.code().equals("span_exceeds_blanks") && pre != null && pre.blocked()) {
               // 体检已经用更具体的话说过了，不重复。
               continue;
            }

            lines.add(new SolveAdvicePacket.Line(
               SolveAdvicePacket.Kind.INFO,
               f.langKey(),
               // 只在 lang key 真的有占位符时才带参数 —— 否则传了也是白传。
               f.argCount() > 0 ? f.detail() : ""
            ));
         }
      }

      // ---- 要素缺口 + 合成路线 ----
      if (pre != null && pre.analysis() != null) {
         AspectRouteAdvisor.Analysis analysis = pre.analysis();

         if (!analysis.leafShortfall().isEmpty()) {
            lines.add(new SolveAdvicePacket.Line(
               SolveAdvicePacket.Kind.MISSING,
               "tc4auto.advice.missing_primal",
               analysis.describeShortfall()
            ));
         } else if (!analysis.gaps().isEmpty()) {
            lines.add(new SolveAdvicePacket.Line(
               SolveAdvicePacket.Kind.MISSING,
               "tc4auto.advice.missing_top",
               analysis.describeTopLevel()
            ));
         }

         int shown = 0;

         for (AspectRouteAdvisor.Route route : analysis.routes()) {
            if (shown++ >= MAX_ROUTES) {
               break;
            }

            lines.add(new SolveAdvicePacket.Line(
               SolveAdvicePacket.Kind.ROUTE,
               "tc4auto.advice.route",
               route.describe()
            ));
         }
      }

      // ---- 桥接要素建议 ----
      // 注意：诊断里已经带了一条 BRIDGE_AVAILABLE，这里不再重复添加 ——
      // 否则建议卡上会出现两行一样的「你可以用这些要素当桥」。
      if (diagnosis != null && diagnosis.bridges() != null && !diagnosis.bridges().isEmpty()) {
         boolean alreadyListed = diagnosis.displayable().stream()
            .anyMatch(f -> f.code().equals("bridge_available"));

         if (!alreadyListed) {
            lines.add(new SolveAdvicePacket.Line(
               SolveAdvicePacket.Kind.ROUTE,
               "tc4auto.diag.bridge_available",
               String.join(", ", diagnosis.bridges())
            ));
         }
      }

      if (lines.isEmpty()) {
         return null;
      }

      // ---- 行动建议 ----
      String actionKey = "tc4auto.advice.action.retry";

      if (pre != null && pre.blocked()) {
         actionKey = switch (pre.advice()) {
            case "tc4auto.preflight.advice_anchors" -> "tc4auto.advice.action.anchors";
            case "tc4auto.preflight.advice_already_linked" -> "tc4auto.advice.action.already_linked";
            case "tc4auto.preflight.advice_span" -> "tc4auto.advice.action.span";
            case "tc4auto.preflight.advice_missing_primal" -> "tc4auto.advice.action.missing_primal";
            default -> "tc4auto.advice.action.retry";
         };
      } else if (failure == SolveFailure.Code.TIMEOUT || failure == SolveFailure.Code.EXPANSION_LIMIT) {
         actionKey = "tc4auto.advice.action.higher_tier";
      } else if (failure == SolveFailure.Code.INSUFFICIENT_ASPECTS) {
         actionKey = "tc4auto.advice.action.missing_primal";
      }

      return SolveAdvicePacket.of(headlineKey, headlineArg, actionKey, lines);
   }

   /**
    * 构建「档位推荐」建议（用于解算前提示玩家换档）。
    */
   public static SolveAdvicePacket buildModeAdvice(NoteStats.Board board, ModeRecommender.Recommendation rec) {
      if (board == null || rec == null) {
         return null;
      }

      List<SolveAdvicePacket.Line> lines = new ArrayList<>();
      lines.add(new SolveAdvicePacket.Line(
         SolveAdvicePacket.Kind.INFO,
         "tc4auto.advice.board_stats",
         board.anchors() + "/" + board.blanks() + "/" + board.components()
      ));

      for (String reason : rec.reasons()) {
         lines.add(new SolveAdvicePacket.Line(SolveAdvicePacket.Kind.INFO, reason, ""));
      }

      return SolveAdvicePacket.of("tc4auto.advice.headline.mode", "", "tc4auto.advice.action.mode", lines);
   }
}
