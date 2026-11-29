package com.github.tc4auto.network;

import com.github.tc4auto.solver.SolveFailure;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * 消息构造器。
 * <p>所有本地化消息都经由 {@link #translatable(String, Object...)}，
 * 参数统一转成 {@code String}（避免非 String 参数触发 {@code %s} 之外的格式问题）。</p>
 */
public final class Msg {
   public static final String PREFIX = "tc4auto.msg.";

   private Msg() {
   }

   // ===== 解算流程 =====

   public static Component solveStarted(String modeShortName, String noteKey) {
      return translatable("tc4auto.msg.solve.started", modeShortName, noteKey);
   }

   public static Component solveInProgress() {
      return translatable("tc4auto.msg.solve.in_progress");
   }

   public static Component solveReused(String modeShortName) {
      return translatable("tc4auto.msg.solve.reused", modeShortName);
   }

   public static Component solveSucceeded(String elapsedMs, int placeCount, int combineCount, int total) {
      return translatable("tc4auto.msg.solve.succeeded", elapsedMs, placeCount, combineCount, total);
   }

   // ===== 成本展示 =====

   public static Component costSummary(int kinds, int total, int combineSteps) {
      return translatable("tc4auto.cost.summary", kinds, total, combineSteps);
   }

   public static Component costFree() {
      return translatable("tc4auto.cost.free");
   }

   public static Component costItem(String tag, int fromStock, int synthesized, int fromPrimal) {
      return translatable(
         "tc4auto.cost.item",
         tag,
         translatable("tc4auto.cost.from_stock", fromStock).getString(),
         translatable("tc4auto.cost.synthesized", synthesized).getString(),
         translatable("tc4auto.cost.from_primal", fromPrimal).getString()
      );
   }

   public static Component costInsufficient(String tagList) {
      return translatable("tc4auto.cost.insufficient", tagList);
   }

   // ===== 失败 =====

   public static String failureKey(SolveFailure.Code code) {
      return "tc4auto.msg.fail." + code.name().toLowerCase(Locale.ROOT);
   }

   public static Component failedText(SolveFailure f) {
      if (f == null) {
         return translatable("tc4auto.msg.fail.internal_error");
      }
      return f.hasDetail() ? translatable(failureKey(f.code()), f.detail()) : translatable(failureKey(f.code()));
   }

   public static Component solveFailed(SolveFailure f) {
      if (f == null) {
         return translatable(failureKey(SolveFailure.Code.INTERNAL_ERROR));
      }
      return f.hasDetail() ? translatable(failureKey(f.code()), f.detail()) : translatable(failureKey(f.code()));
   }

   public static Component discoveredAspects(int count, String tagList) {
      return translatable("tc4auto.msg.discover.done", count, tagList);
   }

   // ===== 执行 =====

   public static Component noteComplete(boolean legacy) {
      return legacy ? translatable("tc4auto.msg.note.complete_legacy") : translatable("tc4auto.msg.note.complete");
   }

   public static Component tableClosed() {
      return translatable("tc4auto.msg.exec.table_closed");
   }

   public static Component noteRemoved() {
      return translatable("tc4auto.msg.exec.note_removed");
   }

   public static Component stepFailed(int remaining) {
      return translatable("tc4auto.msg.exec.step_failed", remaining);
   }

   public static Component gateRejected(SolveFailure.Code code) {
      return translatable("tc4auto.msg.gate." + code.name().toLowerCase(Locale.ROOT));
   }

   /**
    * 1.0.11：研究门禁未通过的提示。
    *
    * <p>把「还差哪条研究」直接写进消息里，玩家不用去翻手册目录猜。</p>
    */
   public static Component researchGateLocked(String missingNames) {
      return translatable("tc4auto.msg.gate.research_not_unlocked_named", missingNames);
   }

   // ===== 命令 =====

   public static Component playerOnly() {
      return translatable("tc4auto.msg.cmd.player_only");
   }

   public static Component modeChanged(String id, String description) {
      return translatable("tc4auto.msg.mode.changed", id, description);
   }

   // ===== 1.0.11：目标 / 统计 / 一键研究 =====

   /** 1.0.11：切换解算目标的提示。 */
   public static Component goalChanged(String id, String description) {
      return translatable("tc4auto.msg.goal.changed", id, description);
   }

   // ===== Toast =====

   public static Msg.Text toastSuccess(String elapsedMs, int total) {
      return Msg.Text.of("tc4auto.msg.toast.solved", elapsedMs, total);
   }

   public static Msg.Text toastFailure(SolveFailure f) {
      if (f == null) {
         return Msg.Text.of("tc4auto.msg.toast.failed_generic");
      }
      return f.hasDetail()
         ? Msg.Text.of("tc4auto.msg.toast.failed", f.langKey(), f.detail())
         : Msg.Text.of("tc4auto.msg.toast.failed", f.langKey());
   }

   public static Msg.Text toastProgress(String modeShortName, long elapsedSec) {
      return Msg.Text.of("tc4auto.msg.toast.progress", modeShortName, elapsedSec);
   }

   public static Msg.Text toastNoteComplete(boolean legacy) {
      return legacy
         ? Msg.Text.of("tc4auto.msg.toast.note_complete_legacy")
         : Msg.Text.of("tc4auto.msg.toast.note_complete");
   }

   // ===== 基础构造 =====

   public static Component translatable(String key) {
      return Component.translatable(key);
   }

   /**
    * 带参数的可翻译组件。
    * <p>参数统一 {@code String.valueOf} 化 —— Minecraft 1.20.1 的翻译占位符是
    * {@code %s} / {@code %1$s}（见 {@code TranslatableContents} 的解析正则
    * {@code %(?:(\d+)\$)?([A-Za-z%]|$)}），lang 文件必须用该形式。</p>
    */
   public static Component translatable(String key, Object... args) {
      if (args == null || args.length == 0) {
         return Component.translatable(key);
      }
      Object[] cooked = new Object[args.length];
      for (int i = 0; i < args.length; i++) {
         cooked[i] = String.valueOf(args[i]);
      }
      return Component.translatable(key, cooked);
   }

   public static Supplier<Component> lazy(String key, Object... args) {
      return () -> translatable(key, args);
   }

   public static Component literal(String raw) {
      return Component.literal(raw == null ? "" : raw);
   }

   /**
    * 延迟解析的文本（key + 参数），在真正需要显示时才做本地化。
    * <p>用于 toast —— toast 数据要跨网络传输，不能提前解析成死字符串。</p>
    */
   public record Text(String key, Object[] args) {
      public Text {
         args = args == null ? new Object[0] : args;
      }

      public static Msg.Text of(String key, Object... args) {
         return new Msg.Text(key, args);
      }

      public Component resolve() {
         return this.args.length == 0
            ? Msg.translatable(this.key)
            : Msg.translatable(this.key, this.args);
      }

      @Override
      public String toString() {
         return this.key;
      }
   }
}
