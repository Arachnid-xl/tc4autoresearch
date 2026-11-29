package com.github.tc4auto.solver;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.CatalogView;
import com.github.tc4auto.solver.domain.HexCoord;
import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class SolverDiagnostics {
   public static final List<String> ALL_FINDING_CODES = List.of(
      SolverDiagnostics.FindingCode.NOTE_EMPTY.id(),
      SolverDiagnostics.FindingCode.ONE_ANCHOR.id(),
      SolverDiagnostics.FindingCode.ALREADY_CONNECTED.id(),
      SolverDiagnostics.FindingCode.CONTEXT_INVALID.id(),
      SolverDiagnostics.FindingCode.BOARD_SIZE.id(),
      SolverDiagnostics.FindingCode.SPAN.id(),
      SolverDiagnostics.FindingCode.SPAN_EXCEEDS_BLANKS.id(),
      SolverDiagnostics.FindingCode.BRIDGE_AVAILABLE.id(),
      SolverDiagnostics.FindingCode.NO_BRIDGE.id(),
      SolverDiagnostics.FindingCode.TRY_HIGHER_TIER.id(),
      SolverDiagnostics.FindingCode.MISSING_ASPECTS.id()
   );

   private SolverDiagnostics() {
   }

   public static SolverDiagnostics.Diagnosis diagnose(SolverContext ctx, SolveFailure failure) {
      List<SolverDiagnostics.Finding> findings = new ArrayList<>();
      SolveFailure.Code code = failure == null ? SolveFailure.Code.INVALID_CONTEXT : failure.code();
      if (ctx != null && ctx.valid()) {
         NoteGeometry g = ctx.geometry();
         AspectCosts costs = ctx.costs();
         CatalogView catalog = costs.catalog();
         KnowledgeView knowledge = costs.knowledge();
         int anchors = g.anchors().size();
         int blanks = g.blanks().size();
         int components = g.anchorComponentCount();
         findings.add(SolverDiagnostics.Finding.info(SolverDiagnostics.FindingCode.BOARD_SIZE, anchors + "/" + blanks + "/" + components));
         int span = maxSpanBetweenAnchorComponents(g);
         if (span > 0) {
            if (span > blanks + 1) {
               findings.add(SolverDiagnostics.Finding.actionable(SolverDiagnostics.FindingCode.SPAN_EXCEEDS_BLANKS, span + " > " + blanks));
            } else {
               findings.add(SolverDiagnostics.Finding.info(SolverDiagnostics.FindingCode.SPAN, String.valueOf(span)));
            }
         }

         List<String> bridges = findBridgeAspects(g, costs, knowledge, catalog);
         if (!bridges.isEmpty()) {
            findings.add(SolverDiagnostics.Finding.actionable(SolverDiagnostics.FindingCode.BRIDGE_AVAILABLE, String.join(", ", bridges)));
         } else if (code == SolveFailure.Code.NO_PATH) {
            findings.add(SolverDiagnostics.Finding.actionable(SolverDiagnostics.FindingCode.NO_BRIDGE, ""));
         }

         switch (code) {
            case TIMEOUT:
               findings.add(SolverDiagnostics.Finding.actionable(SolverDiagnostics.FindingCode.TRY_HIGHER_TIER, ""));
               break;
            case EXPANSION_LIMIT:
               findings.add(SolverDiagnostics.Finding.actionable(SolverDiagnostics.FindingCode.TRY_HIGHER_TIER, ""));
               break;
            case INSUFFICIENT_ASPECTS:
               findings.add(SolverDiagnostics.Finding.actionable(SolverDiagnostics.FindingCode.MISSING_ASPECTS, failure == null ? "" : failure.detail()));
            case MAX_NOT_CONNECTABLE:
            case NO_PATH:
         }

         return new SolverDiagnostics.Diagnosis(code, List.copyOf(findings), span, bridges);
      } else {
         findings.add(switch (code) {
            case NOTE_EMPTY -> SolverDiagnostics.Finding.broken(SolverDiagnostics.FindingCode.NOTE_EMPTY, "");
            case ANCHORS_INSUFFICIENT -> SolverDiagnostics.Finding.info(SolverDiagnostics.FindingCode.ONE_ANCHOR, "");
            case ALREADY_CONNECTED -> SolverDiagnostics.Finding.info(SolverDiagnostics.FindingCode.ALREADY_CONNECTED, "");
            default -> SolverDiagnostics.Finding.broken(SolverDiagnostics.FindingCode.CONTEXT_INVALID, String.valueOf(code));
         });
         return new SolverDiagnostics.Diagnosis(code, List.copyOf(findings), -1, List.of());
      }
   }

   public static int maxSpanBetweenAnchorComponents(NoteGeometry g) {
      List<Set<HexCoord>> anchorComps = new ArrayList<>();

      for (Set<HexCoord> c : g.components()) {
         if (g.isAnchorComponent(c)) {
            anchorComps.add(c);
         }
      }

      if (anchorComps.size() < 2) {
         return -1;
      }

      int max = 0;

      for (int i = 0; i < anchorComps.size(); i++) {
         for (int j = i + 1; j < anchorComps.size(); j++) {
            max = Math.max(max, HexDistance.setToSet(anchorComps.get(i), anchorComps.get(j)));
         }
      }

      return max;
   }

   public static List<String> findBridgeAspects(NoteGeometry g, AspectCosts costs, KnowledgeView knowledge, CatalogView catalog) {
      List<Set<HexCoord>> anchorComps = new ArrayList<>();

      for (Set<HexCoord> c : g.components()) {
         if (g.isAnchorComponent(c)) {
            anchorComps.add(c);
         }
      }

      if (anchorComps.size() < 2) {
         return List.of();
      }

      Set<HexCoord> a = anchorComps.get(0);
      Set<HexCoord> b = anchorComps.get(1);
      int best = -1;

      for (int i = 0; i < anchorComps.size(); i++) {
         for (int j = i + 1; j < anchorComps.size(); j++) {
            int d = HexDistance.setToSet(anchorComps.get(i), anchorComps.get(j));
            if (d > best) {
               best = d;
               a = anchorComps.get(i);
               b = anchorComps.get(j);
            }
         }
      }

      Set<String> aspectsA = new LinkedHashSet<>();
      Set<String> aspectsB = new LinkedHashSet<>();

      for (HexCoord h : a) {
         String t = g.fixedAspect().get(h);
         if (t != null) {
            aspectsA.add(t);
         }
      }

      for (HexCoord h : b) {
         String t = g.fixedAspect().get(h);
         if (t != null) {
            aspectsB.add(t);
         }
      }

      if (!aspectsA.isEmpty() && !aspectsB.isEmpty()) {
         List<String> bridges = new ArrayList<>();

         for (Aspect asp : costs.aspects()) {
            String tag = asp.tag();
            if (!aspectsA.contains(tag) && !aspectsB.contains(tag) && linksAny(catalog, tag, aspectsA) && linksAny(catalog, tag, aspectsB)) {
               int pool = safePool(knowledge, asp);
               if (pool > 0 || asp.canSynthesize()) {
                  bridges.add(tag);
               }

               if (bridges.size() >= 5) {
                  break;
               }
            }
         }

         return List.copyOf(bridges);
      } else {
         return List.of();
      }
   }

   private static boolean linksAny(CatalogView catalog, String tag, Set<String> others) {
      for (String o : others) {
         try {
            if (catalog.areRelatedByTag(tag, o)) {
               return true;
            }
         } catch (RuntimeException var6) {
         }
      }

      return false;
   }

   private static int safePool(KnowledgeView knowledge, Aspect asp) {
      try {
         return knowledge.pool(asp);
      } catch (RuntimeException e) {
         return 0;
      }
   }

   public record Diagnosis(SolveFailure.Code code, List<SolverDiagnostics.Finding> findings, int span, List<String> bridges) {
      static SolverDiagnostics.Diagnosis empty() {
         return new SolverDiagnostics.Diagnosis(null, List.of(), -1, List.of());
      }

      public boolean hasActionable() {
         return this.findings.stream().anyMatch(f -> f.severity() != SolverDiagnostics.Severity.INFO);
      }

      public List<SolverDiagnostics.Finding> displayable() {
         return this.findings.stream().filter(f -> f.severity() != SolverDiagnostics.Severity.INFO).toList();
      }

      public String summary() {
         StringBuilder sb = new StringBuilder();

         for (SolverDiagnostics.Finding f : this.displayable()) {
            if (sb.length() > 0) {
               sb.append("; ");
            }

            sb.append(f.code());
            if (f.detail() != null && !f.detail().isEmpty()) {
               sb.append('(').append(f.detail()).append(')');
            }
         }

         return sb.toString();
      }
   }

   public record Finding(SolverDiagnostics.Severity severity, String code, String detail) {
      public static SolverDiagnostics.Finding info(SolverDiagnostics.FindingCode code, String detail) {
         return new SolverDiagnostics.Finding(SolverDiagnostics.Severity.INFO, code.id(), detail);
      }

      public static SolverDiagnostics.Finding actionable(SolverDiagnostics.FindingCode code, String detail) {
         return new SolverDiagnostics.Finding(SolverDiagnostics.Severity.ACTIONABLE, code.id(), detail);
      }

      public static SolverDiagnostics.Finding broken(SolverDiagnostics.FindingCode code, String detail) {
         return new SolverDiagnostics.Finding(SolverDiagnostics.Severity.BROKEN, code.id(), detail);
      }

      public String langKey() {
         return "tc4auto.diag." + this.code;
      }

      public int argCount() {
         return this.detail != null && !this.detail.isEmpty() ? 1 : 0;
      }
   }

   public enum FindingCode {
      NOTE_EMPTY("note_empty"),
      ONE_ANCHOR("one_anchor"),
      ALREADY_CONNECTED("already_connected"),
      CONTEXT_INVALID("context_invalid"),
      BOARD_SIZE("board_size"),
      SPAN("span"),
      SPAN_EXCEEDS_BLANKS("span_exceeds_blanks"),
      BRIDGE_AVAILABLE("bridge_available"),
      NO_BRIDGE("no_bridge"),
      TRY_HIGHER_TIER("try_higher_tier"),
      MISSING_ASPECTS("missing_aspects");

      private final String id;

      FindingCode(String id) {
         this.id = id;
      }

      public String id() {
         return this.id;
      }

      public String langKey() {
         return "tc4auto.diag." + this.id;
      }
   }

   public enum Severity {
      INFO,
      ACTIONABLE,
      BROKEN;
   }
}
