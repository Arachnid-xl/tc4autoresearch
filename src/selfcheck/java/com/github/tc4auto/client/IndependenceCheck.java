package com.github.tc4auto.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 1.0.9：<b>独立性自检</b> —— 验证本模组不再依赖 1.7.10 原版模组。
 *
 * <p><b>为什么需要它</b>：1.0.8 里有一道「原版资源门禁」——
 * 找不到 {@code TCAutoResearchByEmil.jar} 就拒绝解算。1.0.9 把它拆了，
 * 但这类「依赖」很容易被无意加回来（比如有人又写了个
 * {@code original_resources.json}，本体就会在标题界面弹阻断界面）。
 *
 * <p>所以这里把「不依赖原版」变成一条<b>可执行的断言</b>：</p>
 * <ol>
 *   <li>源码里不出现旧模组的包名 / 类名；</li>
 *   <li>不再打包 {@code original_resources.json} 声明
 *       （本体会把它当成「需要外部资源包」，在标题界面弹阻断界面）；</li>
 *   <li>{@code SolveFailure.Code} 里没有「原版缺失」这个码
 *       （它的 lang key 是按枚举名生成的，留着就会有过时提示）；</li>
 *   <li>{@code mods.toml} 的依赖里没有旧模组。</li>
 * </ol>
 *
 * <p>这个检查<b>不需要 Minecraft 运行时</b>，纯文件系统扫描，
 * 所以可以在 CI 里直接跑。</p>
 */
public final class IndependenceCheck {
   /**
    * 旧模组的包名 / 类名前缀 —— 源码<b>代码</b>里出现即视为依赖。
    *
    * <p>这些都是<b>类/包引用</b>，出现即意味着要加载旧模组的代码。</p>
    */
   private static final Pattern[] FORBIDDEN_IN_SOURCE = new Pattern[]{
      Pattern.compile("\\bcom\\.Emil\\b"),
      Pattern.compile("\\bcom/Emil/"),
      Pattern.compile("\\bTC4Helper\\b"),
      Pattern.compile("\\bAutoResearch\\.dll\\b")
   };

   /**
    * 旧模组的 modId —— 允许以<b>字符串字面量</b>形式出现，但仅限「识别用途」。
    *
    * <p>为什么单独放：识别一个旧 jar（玩家还装着时认出它）与<b>依赖</b>它是两回事。
    * {@code AddonResearchBootstrap.KNOWN_LEGACY_MOD_ID} 就是识别用的常量，
    * 它不引用任何旧模组的类 —— 纯字符串比较，不产生 classloader 依赖。</p>
    *
    * <p>所以这里放行「赋值给识别常量的字面量」，但仍然禁止它出现在别处
    * （比如 import、类型引用、方法调用）。</p>
    */
   private static final Pattern LEGACY_MOD_ID_LITERAL = Pattern.compile("\\bTCAutoResearchByEmil\\b");
   /**
    * 允许的「识别用途」形态：{@code XXX_LEGACY_MOD_ID = "TCAutoResearchByEmil"}。
    *
    * <p>匹配到的整段会被排除，剩下的出现位置才算违规。</p>
    */
   private static final Pattern ALLOWED_ID_DECLARATION = Pattern.compile(
      "\\b[A-Z][A-Z0-9_]*LEGACY_MOD_ID\\s*=\\s*\"TCAutoResearchByEmil\""
   );

   /** 源码目录（相对项目根）。 */
   private static final String SRC_DIR = "src/main/java";
   /** 资源目录（相对项目根）。 */
   private static final String RES_DIR = "src/main/resources";

   private IndependenceCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[IndependenceCheck] PASS — mod no longer depends on the 1.7.10 legacy mod");
      } else {
         System.out.println("[IndependenceCheck] FAIL — " + failures.size() + " problem(s):");
         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      checkSource(failures);
      checkResources(failures);
      checkFailureCodes(failures);
      checkModsToml(failures);

      return failures;
   }

   // ===== 1. 源码不含旧模组引用 =====

   private static void checkSource(List<String> failures) {
      Path src = Path.of(SRC_DIR);
      if (!Files.isDirectory(src)) {
         failures.add("找不到源码目录 " + SRC_DIR + "（应从项目根运行）");
         return;
      }

      try (var stream = Files.walk(src)) {
         for (Path p : stream.filter(Files::isRegularFile).toList()) {
            if (!p.toString().endsWith(".java")) {
               continue;
            }

            // 检查器<b>自己</b>必然含有旧模组名（就在它的匹配模式里）——
            // 所以跳过自己这个文件。这不是漏洞：检查器的模式字符串不会被执行。
            if (p.endsWith(Path.of("client", "IndependenceCheck.java"))) {
               continue;
            }

            // 1.0.9：<b>只看代码，不看注释</b>。
            // 注释里提到旧模组名是合理的（说明「我们曾经依赖它、现在不依赖了」），
            // 真正要禁止的是<b>代码里引用</b>它的类/包。
            String code = stripComments(readString(p));

            for (Pattern pat : FORBIDDEN_IN_SOURCE) {
               if (pat.matcher(code).find()) {
                  failures.add(
                     "源码仍引用旧模组: " + src.relativize(p) + " 命中模式 " + pat.pattern()
                     + " —— 1.0.9 起不应再有任何旧模组依赖"
                  );
               }
            }

            // modId 字面量：放行「识别用途」的常量声明，其余位置算违规。
            String codeWithoutAllowed = ALLOWED_ID_DECLARATION.matcher(code).replaceAll("");
            if (LEGACY_MOD_ID_LITERAL.matcher(codeWithoutAllowed).find()) {
               failures.add(
                  "源码在非「识别常量」的位置出现了旧模组 modId: " + src.relativize(p)
                  + " —— 只允许出现在 XXX_LEGACY_MOD_ID = \"...\" 这种纯字符串识别常量里"
               );
            }
         }
      } catch (IOException e) {
         failures.add("扫描源码目录失败: " + e.getMessage());
      }
   }

   /**
    * 去掉 Java 注释（块注释 + 行注释），只留代码。
    *
    * <p>字符串字面量里的 {@code //} 不做特殊处理 —— 我们的代码里没有
    * 这种情况，而且误伤的后果只是多报一条失败，不会漏报。</p>
    */
   private static String stripComments(String text) {
      StringBuilder out = new StringBuilder(text.length());
      boolean inBlock = false;
      boolean inLine = false;
      boolean inStr = false;
      boolean inChar = false;

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         char next = (i + 1 < text.length()) ? text.charAt(i + 1) : '\0';

         if (inBlock) {
            if (c == '*' && next == '/') {
               inBlock = false;
               i++;
            }

            continue;
         }

         if (inLine) {
            if (c == '\n') {
               inLine = false;
               out.append(c);
            }

            continue;
         }

         if (inStr) {
            out.append(c);
            if (c == '\\') {
               if (next != '\0') {
                  out.append(next);
                  i++;
               }
            } else if (c == '"') {
               inStr = false;
            }

            continue;
         }

         if (inChar) {
            out.append(c);
            if (c == '\\') {
               if (next != '\0') {
                  out.append(next);
                  i++;
               }
            } else if (c == '\'') {
               inChar = false;
            }

            continue;
         }

         if (c == '/' && next == '*') {
            inBlock = true;
            i++;
            continue;
         }

         if (c == '/' && next == '/') {
            inLine = true;
            i++;
            continue;
         }

         if (c == '"') {
            inStr = true;
            out.append(c);
            continue;
         }

         if (c == '\'') {
            inChar = true;
            out.append(c);
            continue;
         }

         out.append(c);
      }

      return out.toString();
   }

   // ===== 2. 不再打包 original_resources.json 声明 =====

   private static void checkResources(List<String> failures) {
      Path decl = Path.of(RES_DIR, "data", "tc4auto", "thaumcraft", "original_resources.json");

      if (Files.exists(decl)) {
         failures.add(
            "仍然打包 " + RES_DIR + "/data/tc4auto/thaumcraft/original_resources.json"
            + " —— 本体 TC4 会把它当成「需要外部资源包」，"
            + "并在标题界面弹出阻断性的「资源缺失」界面（OriginalResourceScreen）。"
            + "1.0.9 已不依赖原版资源，必须删除该声明。"
         );
      }
   }

   // ===== 3. 失败码里没有「原版缺失」 =====

   private static void checkFailureCodes(List<String> failures) {
      Path failure = Path.of(SRC_DIR, "com", "github", "tc4auto", "solver", "SolveFailure.java");

      if (!Files.isRegularFile(failure)) {
         failures.add("找不到 SolveFailure.java");
         return;
      }

      String text = readString(failure);
      // 只看枚举常量声明区（避免匹配到注释里我们对移除动作的说明）。
      int enumStart = text.indexOf("public enum Code");
      int enumEnd = text.indexOf("public String langKey()", enumStart);
      String enumBody = (enumStart >= 0 && enumEnd > enumStart)
         ? text.substring(enumStart, enumEnd)
         : text;

      // 同样要去掉注释 —— 我们在注释里解释了「为什么移除这个码」，
      // 那段说明里会出现枚举名，不能算成「没删干净」。
      String enumCode = stripComments(enumBody);

      if (enumCode.contains("ORIGINAL_MOD_MISSING")) {
         failures.add(
            "SolveFailure.Code 里仍有 ORIGINAL_MOD_MISSING"
            + " —— 它的 lang key 按枚举名生成，留着会出现「缺少原版模组」这种过时提示"
         );
      }
   }

   // ===== 4. mods.toml 依赖里没有旧模组 =====

   private static void checkModsToml(List<String> failures) {
      Path toml = Path.of(RES_DIR, "META-INF", "mods.toml");

      if (!Files.isRegularFile(toml)) {
         failures.add("找不到 mods.toml");
         return;
      }

      String text = readString(toml);

      // 只看依赖段（[[dependencies.*]]），避免匹配到更新日志里的说明文字。
      int depStart = text.indexOf("[[dependencies.");
      String deps = depStart >= 0 ? text.substring(depStart) : "";

      for (String legacy : new String[]{"TCAutoResearchByEmil", "TCAutoResearch", "tcaautoresearch"}) {
         if (deps.toLowerCase().contains(legacy.toLowerCase())) {
            failures.add(
               "mods.toml 的依赖段里仍声明了旧模组 " + legacy
               + " —— 1.0.9 起只应依赖 thaumcraft / forge / minecraft"
            );
         }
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
}
