package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11b：<b>文本换行</b>的纯逻辑自检。
 *
 * <p>换行是 bug 3 的根因修复：原来描述文字用单行 {@code drawString} 绘制，
 * 长文案直接溢出卡片边界、和下一段文字撞在一起。
 * 换行写错的后果：文字被切碎、标点跑到行首、或者<b>永远换不了行</b>
 * （退化成原来的 bug）。</p>
 *
 * <p>这里用固定的"宽度函数"（中文 1 格 = 10px，ASCII 1 字符 = 6px）
 * 模拟字体度量，不需要 Minecraft 运行时。</p>
 */
public final class TextWrapCheck {
   private TextWrapCheck() {
   }

   /** 模拟字体宽度：ASCII 半角 6px，CJK 全角 10px。 */
   private static int width(String s) {
      int w = 0;

      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         w += (c >= 0x2E80 && c <= 0x9FFF) ? 10 : 6;
      }

      return w;
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[TextWrapCheck] PASS - all checks green");
      } else {
         System.out.println("[TextWrapCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkShortTextStaysOneLine(failures);
      checkLongTextWraps(failures);
      checkNoLineExceedsWidth(failures);
      checkNoEmptyLines(failures);
      checkAllContentPreserved(failures);
      checkNoLeadingSpace(failures);
      checkAvoidsOrphanPunctuation(failures);
      checkEmptyInput(failures);
      checkZeroWidth(failures);

      return failures;
   }

   private static void checkShortTextStaysOneLine(List<String> failures) {
      List<String> lines = TextWrap.wrap("很短的一句话", 200, TextWrapCheck::width);

      if (lines.size() != 1) {
         failures.add("短文本应保持单行，实际切成了 " + lines.size() + " 行: " + lines);
      }
   }

   private static void checkLongTextWraps(List<String> failures) {
      String text = "极限：在 (格子, 已连锚点, 要素) 状态空间上跑 Dijkstra 求精确最小解。";
      List<String> lines = TextWrap.wrap(text, 100, TextWrapCheck::width);

      if (lines.size() < 2) {
         failures.add("长文本在 100px 宽度下应被切成多行，实际只有 " + lines.size() + " 行: " + lines);
      }
   }

   /**
    * 核心不变式：<b>每一行都不能超过给定宽度</b>（最多允许 1 个字符的溢出，
    * 因为避尾逻辑会把开括号推到下一行）。
    */
   private static void checkNoLineExceedsWidth(List<String> failures) {
      int max = 100;
      String text = "极奢（最强）：自适应四阶段策略链 —— 双向 A* 连通 → 多轮重启搏成功率 → 位掩码 DP 抠要素 → 精确搜索取最优。锚点少时优先求数学最优，锚点多时优先保成功率。";
      List<String> lines = TextWrap.wrap(text, max, TextWrapCheck::width);

      for (String line : lines) {
         int w = width(line);

         if (w > max + 10) {
            failures.add("行宽超限：" + w + " > " + max + " —— 「" + line + "」");
         }
      }
   }

   private static void checkNoEmptyLines(List<String> failures) {
      String text = "第一段文字。第二段文字。第三段文字。第四段文字。";
      List<String> lines = TextWrap.wrap(text, 60, TextWrapCheck::width);

      for (String line : lines) {
         if (line.trim().isEmpty()) {
            failures.add("出现了空行: " + lines);
         }
      }
   }

   /**
    * 换行不能丢字：把所有行的内容拼起来，应该等于原文（去掉空白差异）。
    */
   private static void checkAllContentPreserved(List<String> failures) {
      String text = "连通与省料兼顾，优先要素更省的连通解。只要能连通即可，要素消耗不参与取舍。";
      List<String> lines = TextWrap.wrap(text, 80, TextWrapCheck::width);
      StringBuilder sb = new StringBuilder();

      for (String line : lines) {
         sb.append(line);
      }

      String joined = sb.toString();
      String expected = text.replace(" ", "");

      if (!joined.replace(" ", "").equals(expected)) {
         failures.add("换行后内容丢失：\n  期望=" + expected + "\n  实际=" + joined.replace(" ", ""));
      }
   }

   private static void checkNoLeadingSpace(List<String> failures) {
      String text = "some english words mixed with 中文 content here";
      List<String> lines = TextWrap.wrap(text, 70, TextWrapCheck::width);

      for (String line : lines) {
         if (line.startsWith(" ")) {
            failures.add("行首有多余空格: 「" + line + "」");
         }
      }
   }

   /**
    * 避头：行首不应该是收尾标点（，。、；：！？）。
    */
   private static void checkAvoidsOrphanPunctuation(List<String> failures) {
      String text = "这是一个测试句子，用来检查标点符号会不会跑到行首，看看避头逻辑有没有生效，继续写长一点让它换行。";
      List<String> lines = TextWrap.wrap(text, 80, TextWrapCheck::width);
      TextWrap.fixLineStarts(lines);

      for (int i = 0; i < lines.size(); i++) {
         String line = lines.get(i);

         if (line.isEmpty()) {
            continue;
         }

         char first = line.charAt(0);

         if ("，。、；：！？）】》」』".indexOf(first) >= 0) {
            failures.add("第 " + (i + 1) + " 行以标点「" + first + "」开头: 「" + line + "」");
         }
      }
   }

   private static void checkEmptyInput(List<String> failures) {
      if (!TextWrap.wrap("", 100, TextWrapCheck::width).isEmpty()) {
         failures.add("空字符串应返回空列表");
      }

      if (!TextWrap.wrap(null, 100, TextWrapCheck::width).isEmpty()) {
         failures.add("null 应返回空列表");
      }
   }

   private static void checkZeroWidth(List<String> failures) {
      if (!TextWrap.wrap("测试文本", 0, TextWrapCheck::width).isEmpty()) {
         failures.add("宽度为 0 时应返回空列表（不能死循环）");
      }

      if (!TextWrap.wrap("测试文本", -5, TextWrapCheck::width).isEmpty()) {
         failures.add("负宽度时应返回空列表");
      }
   }
}
