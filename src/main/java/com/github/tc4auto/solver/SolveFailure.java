package com.github.tc4auto.solver;

import java.util.Locale;

public final class SolveFailure {
   private static final SolveFailure NONE = new SolveFailure(SolveFailure.Code.INVALID_CONTEXT, "");
   private final SolveFailure.Code code;
   private final String detail;

   private SolveFailure(SolveFailure.Code code, String detail) {
      this.code = code;
      this.detail = detail == null ? "" : detail;
   }

   public static SolveFailure of(SolveFailure.Code code) {
      return new SolveFailure(code, "");
   }

   public static SolveFailure of(SolveFailure.Code code, String detail) {
      return new SolveFailure(code, detail);
   }

   public static SolveFailure none() {
      return NONE;
   }

   public SolveFailure.Code code() {
      return this.code;
   }

   public String detail() {
      return this.detail;
   }

   public boolean hasDetail() {
      return !this.detail.isEmpty();
   }

   public String langKey() {
      return this.code.langKey();
   }

   public Object[] langArgs() {
      return this.detail.isEmpty() ? new Object[0] : new Object[]{this.detail};
   }

   public String describe() {
      return this.detail.isEmpty() ? this.code.name() : this.code.name() + ": " + this.detail;
   }

   @Override
   public String toString() {
      return this.describe();
   }

   @Override
   public boolean equals(Object o) {
      if (this == o) {
         return true;
      } else {
         return !(o instanceof SolveFailure f) ? false : this.code == f.code && this.detail.equals(f.detail);
      }
   }

   @Override
   public int hashCode() {
      return this.code.hashCode() * 31 + this.detail.hashCode();
   }

   public enum Code {
      NOTE_EMPTY,
      ANCHORS_INSUFFICIENT,
      ALREADY_CONNECTED,
      ANCHOR_ASPECT_UNKNOWN,
      TIMEOUT,
      EXPANSION_LIMIT,
      NO_TARGET_COMPONENT,
      NO_PATH,
      MAX_TOO_MANY_ANCHORS,
      MAX_STATE_SPACE_TOO_LARGE,
      MAX_STATE_EXPLOSION,
      MAX_NOT_CONNECTABLE,
      ALL_STRATEGIES_FAILED,
      NO_FEASIBLE_PLAN,
      CANCELLED,
      INSUFFICIENT_ASPECTS,
      INTERNAL_ERROR,
      KNOWLEDGE_UNAVAILABLE,
      INVALID_CONTEXT,
      // 1.0.9：ORIGINAL_MOD_MISSING 已移除 —— 本模组不再依赖 1.7.10 原版模组。
      // 该码原先只由「原版资源门禁」产生；门禁移除后它永远不会被触发。
      // 保留它反而会让玩家看到「缺少原版模组」这种已经过时的提示。
      NO_RESEARCH_TABLE_OPEN,
      NO_NOTE_IN_TABLE,
      NOTE_ALREADY_COMPLETE,
      SOLVE_IN_PROGRESS,
      TABLE_CLOSED,
      NOTE_REMOVED,
      STEP_EXECUTION_FAILED,
      // 1.0.11：玩家还没在魔导手册里研究完门禁条目 —— 本模组的所有功能都不可用。
      // 这个码与其它「解不出来」的码要分开：它不是算法失败，是前置条件没满足。
      RESEARCH_NOT_UNLOCKED;

      /**
       * 该失败码对应的本地化 key。
       * <p>注意：必须与 lang 文件里的实际 key 前缀一致 —— 早期版本这里是
       * {@code tc4auto.fail.*}，但 lang 里一直都是 {@code tc4auto.msg.fail.*}，
       * 导致 toast 把原始 key 字符串直接显示给玩家。</p>
       */
      public String langKey() {
         return "tc4auto.msg.fail." + this.name().toLowerCase(Locale.ROOT);
      }
   }
}
