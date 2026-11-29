package com.github.tc4auto.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.11：<b>文本自动换行</b>工具。
 *
 * <p><b>为什么不用 {@code Font.split}</b>：那个 API 走 {@code StringSplitter}，
 * 对英文按空格断词，对中文只能按字符硬断且不处理标点避头尾；
 * 而本模组的 UI 文案<b>以中文为主</b>，需要的是"按显示宽度断行"。</p>
 *
 * <p><b>断行规则</b>：</p>
 * <ol>
 *   <li>逐字符累加显示宽度，超出上限就换行；</li>
 *   <li>行首不出现收尾标点（{@code ，。、；：！？）】》」』}）——
 *       中文排版的避头尾规则；</li>
 *   <li>行尾不出现开头标点（{@code （【《「『}）——
 *       否则标点会被甩到下一行开头；</li>
 *   <li>连续空白折叠为一个空格；行首行尾的空白丢掉。</li>
 * </ol>
 */
public final class TextWrap {
   /** 不能出现在行首的标点（避头）。 */
   private static final String NO_LINE_START = "，。、；：！？）】》」』%…·";
   /** 不能出现在行尾的标点（避尾）。 */
   private static final String NO_LINE_END = "（【《「『";

   private TextWrap() {
   }

   /**
    * 把一段文本按显示宽度切成若干行。
    *
    * @param text 原文
    * @param maxWidth 每行最大显示宽度（像素）
    * @param widthOf 宽度计算函数
    * @return 切好的行（不会包含空行）
    */
   public static List<String> wrap(String text, int maxWidth, java.util.function.ToIntFunction<String> widthOf) {
      List<String> out = new ArrayList<>();

      if (text == null || text.isEmpty() || maxWidth <= 0) {
         return out;
      }

      StringBuilder line = new StringBuilder();
      int lineWidth = 0;

      int i = 0;

      while (i < text.length()) {
         int cp = text.codePointAt(i);
         int charCount = Character.charCount(cp);
         String ch = text.substring(i, i + charCount);
         i += charCount;

         // 空白折叠
         if (ch.isBlank()) {
            if (lineWidth > 0) {
               line.append(' ');
               lineWidth += widthOf.applyAsInt(" ");
            }

            continue;
         }

         int chWidth = widthOf.applyAsInt(ch);

         // 放不下 → 换行
         if (lineWidth > 0 && lineWidth + chWidth > maxWidth) {
            String current = trimTrailingSpace(line.toString());
            out.add(current);

            // 避尾：行尾不能是开头标点，把它推到下一行
            if (!current.isEmpty() && NO_LINE_END.indexOf(current.charAt(current.length() - 1)) >= 0) {
               out.set(out.size() - 1, current.substring(0, current.length() - 1));
               line.append(current.charAt(current.length() - 1));
               lineWidth = widthOf.applyAsInt(current.substring(current.length() - 1));
            } else {
               line.setLength(0);
               lineWidth = 0;
            }
         }

         line.append(ch);
         lineWidth += chWidth;
      }

      if (lineWidth > 0) {
         String last = trimTrailingSpace(line.toString());

         if (!last.isEmpty()) {
            out.add(last);
         }
      }

      return out;
   }

   /** 去掉行尾空格。 */
   private static String trimTrailingSpace(String s) {
      int end = s.length();

      while (end > 0 && s.charAt(end - 1) == ' ') {
         end--;
      }

      return s.substring(0, end);
   }

   /**
    * 避头处理：如果一行的<b>第一个字符</b>是收尾标点，
    * 把它挪到上一行末尾（上一行还有空间的话）。
    *
    * <p>调用方在画完所有行之后统一做一次。</p>
    */
   public static void fixLineStarts(List<String> lines) {
      for (int i = 1; i < lines.size(); i++) {
         String cur = lines.get(i);

         if (cur.isEmpty()) {
            continue;
         }

         int cp = cur.codePointAt(0);

         if (NO_LINE_START.indexOf(cur.charAt(0)) < 0) {
            continue;
         }

         String prev = lines.get(i - 1);

         if (prev.isEmpty()) {
            continue;
         }

         // 挪过去（不检查上一行是否超宽 —— 宁可略微超宽，也别让标点单独一行）
         lines.set(i, cur.substring(1));
         lines.set(i - 1, prev + cur.charAt(0));
      }
   }
}
