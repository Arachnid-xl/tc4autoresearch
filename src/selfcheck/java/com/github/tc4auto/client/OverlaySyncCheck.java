package com.github.tc4auto.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11c：<b>H / G 两个叠加层「必须同步」的自检</b>。
 *
 * <p><b>这块为什么必须有自检</b>：玩家报过 ——</p>
 * <blockquote>
 * 「你改了 H 之后呢，G 的没有改 —— H 的面板现在和它的棋盘上的六边形显示是正常的，
 * 但是 G 的还是旧版的。」
 * </blockquote>
 *
 * <p>根因：H 和 G 各画各的六边形。H 换成了本体像素贴图，
 * G 还停在矢量多边形 —— <b>没有任何东西阻止它们再次分叉</b>。
 * 这次靠人肉同步，下次改一个忘了另一个还会重演。</p>
 *
 * <p>所以把「不许分叉」变成一条<b>可执行的断言</b>：</p>
 * <ul>
 *   <li><b>H 和 G 都必须走 {@link HexCellRenderer}</b>（唯一画法）；</li>
 *   <li>两边都<b>不许</b>自己实现矢量六边形（那是分叉的源头）；</li>
 *   <li>两个面板的配色常量必须<b>一致</b>（深青底 + 青边 + 白标题）。</li>
 * </ul>
 *
 * <p>渲染本身要 Minecraft 运行时，但<b>「代码结构」是纯文本</b> ——
 * 直接读源码比对即可，不用启动游戏。</p>
 */
public final class OverlaySyncCheck {
   /** 源码目录（相对项目根）。 */
   private static final String SRC_DIR = "src/main/java/com/github/tc4auto/client";

   /** H（轨迹回放）。 */
   private static final Path TRACE = Path.of(SRC_DIR, "SolveTraceReplay.java");
   /** G（预览叠加层）。 */
   private static final Path PREVIEW = Path.of(SRC_DIR, "SolvePreviewOverlay.java");
   /** 建议卡浮窗。 */
   private static final Path ADVICE = Path.of(SRC_DIR, "SolveAdviceOverlay.java");
   /** 共享渲染器。 */
   private static final Path RENDERER = Path.of(SRC_DIR, "HexCellRenderer.java");

   /** 统一后的面板配色（ARGB）—— 三个浮窗必须一致。 */
   private static final String PANEL_BG = "0xE0101A22";
   private static final String PANEL_EDGE = "0x80B8F0FF";
   private static final String TITLE_COLOR = "0xFFFFFFFF";

   private OverlaySyncCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[OverlaySyncCheck] PASS - H / G overlays are in sync");
      } else {
         System.out.println("[OverlaySyncCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkRendererExists(failures);
      checkBothUseRenderer(failures);
      checkNoLocalVectorDrawing(failures);
      checkPaletteConsistency(failures);
      checkInkContrast(failures);

      return failures;
   }

   // ===== 5. 连线 / 箭头必须是「羊皮纸反色调」=====

   /**
    * 玩家反馈：「箭头的颜色偏浅，有点看不清楚」。
    *
    * <p>根因：箭头 / 连线用的是<b>要素本体色</b>（金 / 蓝 / 绿 / 橙 —— 全是浅色系），
    * 叠在棋盘背景上亮度接近，所以糊在一起。</p>
    *
    * <p><b>★ 关键背景知识（本条自检的判据来源）★</b>：
    * 实测本体的棋盘背景贴图 {@code gui/guiresearchtable2.png} ——
    * 它是<b>深褐色</b> RGB(34,26,21)，不是米色；
    * 普通格 {@code hex1.png} 是<b>纯黑</b>；
    * 当前步格 {@code hex2.png} 是<b>金色边框</b> RGB(254,193,87)。</p>
    *
    * <p>所以「羊皮纸的反色调」= <b>亮色</b>（而不是想当然的深色）。
    * 这一条把「必须用反色调」变成硬断言，
    * 防止以后有人「优化配色」时又改回浅色。</p>
    */
   private static void checkInkContrast(List<String> failures) {
      // 5.1 共享渲染器必须提供反色调的两个方法
      String renderer = readString(RENDERER);

      if (!renderer.isEmpty()) {
         if (!renderer.contains("drawInkLine(")) {
            failures.add("HexCellRenderer 缺少 drawInkLine —— 连线必须走羊皮纸反色调");
         }

         if (!renderer.contains("drawInkArrow(")) {
            failures.add("HexCellRenderer 缺少 drawInkArrow —— 箭头必须走羊皮纸反色调");
         }

         // 反色调主体必须是**亮色**。
         //
         // ★ 这里踩过一个坑：本来以为羊皮纸是米色的，所以「反色调」= 深色。
         //   实测本体贴图 gui/guiresearchtable2.png 才发现
         //   **它是深褐色的** RGB(34,26,21) —— 深色主体叠上去会彻底隐形！
         if (!renderer.contains("INK_COLOR = 0xFFF0F4F8")) {
            failures.add(
               "HexCellRenderer.INK_COLOR 不是 0xFFF0F4F8（近白浅青）"
               + " —— 实测羊皮纸是**深褐色** RGB(34,26,21)，反色调必须是**亮色**"
               + "（玩家反馈过「箭头颜色偏浅、看不清楚」）"
            );
         }

         // 描边必须是**深色**（亮主体压在金色边框 RGB(254,193,87) 上时靠它保轮廓）
         if (!renderer.contains("INK_EDGE_COLOR = 0xC0101418")) {
            failures.add(
               "HexCellRenderer.INK_EDGE_COLOR 不是 0xC0101418（深墨）"
               + " —— 亮主体压在当前步的金色边框上要靠深描边才看得清"
            );
         }
      }

      // 5.2 H 的箭头必须走反色调，不能再用要素本体色
      String trace = stripComments(readString(TRACE));

      if (!trace.isEmpty()) {
         if (!trace.contains("HexCellRenderer.drawInkArrow(")) {
            failures.add("SolveTraceReplay 的箭头没有走 HexCellRenderer.drawInkArrow —— 还是浅色箭头");
         }

         if (!trace.contains("HexCellRenderer.drawInkLine(")) {
            failures.add("SolveTraceReplay 的连线没有走 HexCellRenderer.drawInkLine —— 还是浅色连线");
         }
      }

      // 5.3 G 的连线必须走反色调
      String preview = stripComments(readString(PREVIEW));

      if (!preview.isEmpty() && !preview.contains("HexCellRenderer.drawInkLine(")) {
         failures.add("SolvePreviewOverlay 的连线没有走 HexCellRenderer.drawInkLine —— 还是浅色连线");
      }
   }

   // ===== 1. 共享渲染器必须存在 =====

   private static void checkRendererExists(List<String> failures) {
      if (!Files.isRegularFile(RENDERER)) {
         failures.add("找不到共享渲染器 " + RENDERER + " —— H / G 的格子画法必须只有一份实现");
      }
   }

   // ===== 2. H 和 G 都必须走共享渲染器 =====

   /**
    * 玩家报「G 的还是旧版」的根因就是两边各画各的。
    * 这一条把「必须共用」变成硬断言。
    */
   private static void checkBothUseRenderer(List<String> failures) {
      String trace = readString(TRACE);

      if (!trace.isEmpty() && !trace.contains("HexCellRenderer.drawCell")) {
         failures.add(
            "SolveTraceReplay 没有走 HexCellRenderer.drawCell —— H 和 G 会再次分叉"
            + "（玩家报过「你改了 H 之后呢，G 的没有改」）"
         );
      }

      String preview = readString(PREVIEW);

      if (!preview.isEmpty() && !preview.contains("HexCellRenderer.drawCell")) {
         failures.add(
            "SolvePreviewOverlay 没有走 HexCellRenderer.drawCell —— G 还是旧版画法"
            + "（玩家报过「G 的还是旧版的」）"
         );
      }
   }

   // ===== 3. 两边都不许自己画矢量六边形 =====

   /**
    * 矢量六边形（{@code strokeHexagon} / {@code fillHexagon} 的本地实现）
    * 就是分叉的源头 —— 谁再写一份，谁就可能和另一边对不上。
    *
    * <p>共享渲染器里的实现不算 —— 它就是那<b>唯一一份</b>。</p>
    */
   private static void checkNoLocalVectorDrawing(List<String> failures) {
      checkNoLocalVectorDrawing(failures, TRACE, "SolveTraceReplay");
      checkNoLocalVectorDrawing(failures, PREVIEW, "SolvePreviewOverlay");
   }

   private static void checkNoLocalVectorDrawing(
      List<String> failures, Path file, String label
   ) {
      String code = stripComments(readString(file));

      if (code.isEmpty()) {
         return;
      }

      // 本地 <b>实现</b>才算违规 —— 调用共享的没问题。
      // 判据：方法名后面紧跟「(」且带自己的方法体 —— 这里用「private static void xxx(」
      // 作为本地实现的特征。
      if (code.contains("private static void strokeHexagon(")
         || code.contains("private static void fillHexagon(")) {
         failures.add(
            label + " 自己实现了矢量六边形绘制 —— 六边形画法必须只有 HexCellRenderer 一份实现"
            + "（否则 H 和 G 会再次分叉）"
         );
      }
   }

   // ===== 4. 三个浮窗的配色必须一致 =====

   /**
    * 玩家反馈「不建议用黑色的框」——
    * 深青底 + 青色描边 + 纯白标题是 1.0.11c 之后统一的口径。
    */
   private static void checkPaletteConsistency(List<String> failures) {
      checkPalette(failures, TRACE, "SolveTraceReplay");
      checkPalette(failures, PREVIEW, "SolvePreviewOverlay");
      checkPalette(failures, ADVICE, "SolveAdviceOverlay");
   }

   private static void checkPalette(List<String> failures, Path file, String label) {
      String code = stripComments(readString(file));

      if (code.isEmpty()) {
         return;
      }

      if (!code.contains("PANEL_BG = " + PANEL_BG)) {
         failures.add(label + " 的面板底色不是 " + PANEL_BG + " —— 三个浮窗必须统一（深青底）");
      }

      if (!code.contains("PANEL_EDGE = " + PANEL_EDGE)) {
         failures.add(label + " 的面板描边不是 " + PANEL_EDGE + " —— 三个浮窗必须统一（青色描边）");
      }

      if (!code.contains("TITLE_COLOR = " + TITLE_COLOR)) {
         failures.add(label + " 的标题色不是 " + TITLE_COLOR + " —— 三个浮窗必须统一（纯白标题）");
      }
   }

   // ===== 工具 =====

   private static String readString(Path p) {
      try {
         return Files.readString(p, StandardCharsets.UTF_8);
      } catch (IOException e) {
         return "";
      }
   }

   /**
    * 去掉注释 —— 注释里提到「之前是黑色」是合理的说明文字，
    * 不能算成「还在用黑色」。
    */
   private static String stripComments(String src) {
      StringBuilder sb = new StringBuilder(src.length());
      boolean inBlock = false;
      boolean inLine = false;
      boolean inStr = false;
      boolean inChar = false;

      for (int i = 0; i < src.length(); i++) {
         char c = src.charAt(i);
         char n = i + 1 < src.length() ? src.charAt(i + 1) : '\0';

         if (inBlock) {
            if (c == '*' && n == '/') {
               inBlock = false;
               i++;
            }

            continue;
         }

         if (inLine) {
            if (c == '\n') {
               inLine = false;
               sb.append(c);
            }

            continue;
         }

         if (inStr) {
            if (c == '\\') {
               i++;
               continue;
            }

            if (c == '"') {
               inStr = false;
            }

            sb.append(c);
            continue;
         }

         if (inChar) {
            if (c == '\\') {
               i++;
               continue;
            }

            if (c == '\'') {
               inChar = false;
            }

            sb.append(c);
            continue;
         }

         if (c == '/' && n == '*') {
            inBlock = true;
            i++;
            continue;
         }

         if (c == '/' && n == '/') {
            inLine = true;
            i++;
            continue;
         }

         if (c == '"') {
            inStr = true;
         } else if (c == '\'') {
            inChar = true;
         }

         sb.append(c);
      }

      return sb.toString();
   }
}
