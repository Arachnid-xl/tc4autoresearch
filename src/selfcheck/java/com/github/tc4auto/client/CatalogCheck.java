package com.github.tc4auto.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 1.0.11：<b>研究目录 JSON 合法性自检</b>。
 *
 * <p><b>为什么必须有这个自检</b>：1.0.11 发布后玩家进游戏必崩 ——
 * 崩溃点是本体 {@code ResearchDefinition} 构造器抛
 * {@code IllegalArgumentException: Invalid research values}。</p>
 *
 * <p><b>根因</b>：本体在构造器里<b>硬性校验</b>（反编译
 * {@code ResearchDefinition.java:132} 得到的字节码）：</p>
 *
 * <pre>
 *   166: iload 8            // complexity
 *   168: iflt  182          // complexity &lt; 0   → 抛异常
 *   171: iload 8
 *   173: iconst_3
 *   174: if_icmpgt 182      // complexity &gt; 3   → 抛异常
 *   177: iload 9            // warp
 *   179: ifge 192           // warp &lt; 0        → 抛异常
 *   182: throw new IllegalArgumentException("Invalid research values")
 * </pre>
 *
 * <p>也就是说：<b>complexity 只能是 0..3</b>。
 * 之前我们设了 {@code complexity: 5}（想表达「特别特别难」），
 * 结果每次进游戏都在资源重载阶段崩掉。</p>
 *
 * <p><b>本自检复刻本体构造器的全部校验</b>，把「JSON 写错」变成
 * 「构建失败」而不是「玩家崩溃」。它只需要 Gson + 文件系统，
 * <b>不需要 Minecraft 运行时</b>。</p>
 */
public final class CatalogCheck {
   /** 本体允许的 complexity 上限（= 笔记上挖的洞数 / 2）。 */
   private static final int MAX_COMPLEXITY = 3;

   private CatalogCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[CatalogCheck] PASS - all checks green");
      } else {
         System.out.println("[CatalogCheck] FAIL - " + failures.size() + " problem(s):");

         for (String f : failures) {
            System.out.println("  - " + f);
         }

         System.exit(1);
      }
   }

   public static List<String> run() {
      List<String> failures = new ArrayList<>();

      Path root = projectRoot();

      if (root == null) {
         failures.add("CatalogCheck: 找不到项目根目录（无法定位 src/main/resources）");
         return failures;
      }

      Path catalog = root.resolve("src/main/resources/data/tc4auto/research_catalog/tc4auto.json");

      if (!Files.isRegularFile(catalog)) {
         failures.add("CatalogCheck: 研究目录文件不存在: " + catalog);
         return failures;
      }

      JsonObject root2;

      try {
         String txt = Files.readString(catalog, StandardCharsets.UTF_8);
         root2 = JsonParser.parseString(txt).getAsJsonObject();
      } catch (IOException | RuntimeException e) {
         failures.add("CatalogCheck: 研究目录 JSON 解析失败: " + e);
         return failures;
      }

      // ---- 顶层结构 ----
      if (!root2.has("format") || root2.get("format").getAsInt() != 1) {
         failures.add("CatalogCheck: format 字段应为 1");
      }

      JsonArray categories = root2.getAsJsonArray("categories");

      if (categories == null || categories.size() == 0) {
         failures.add("CatalogCheck: categories 不能为空");
         return failures;
      }

      // ---- 分类 ----
      Set<String> categoryKeys = new HashSet<>();

      for (JsonElement c : categories) {
         if (!c.isJsonObject()) {
            failures.add("CatalogCheck: category 必须是对象");
            continue;
         }

         JsonObject cat = c.getAsJsonObject();
         String key = optString(cat, "key");

         if (key == null || key.isBlank()) {
            failures.add("CatalogCheck: category 缺少 key");
         } else if (!categoryKeys.add(key)) {
            failures.add("CatalogCheck: category key 重复: " + key);
         }
      }

      // ---- 研究条目 ----
      Set<String> researchKeys = new HashSet<>();

      for (JsonElement c : categories) {
         if (!c.isJsonObject()) {
            continue;
         }

         JsonObject cat = c.getAsJsonObject();
         String catKey = optString(cat, "key");
         JsonArray research = cat.getAsJsonArray("research");

         if (research == null) {
            continue;
         }

         for (JsonElement r : research) {
            if (!r.isJsonObject()) {
               failures.add("CatalogCheck: research 必须是对象");
               continue;
            }

            checkEntry(r.getAsJsonObject(), catKey, researchKeys, failures);
         }
      }

      // ---- 纹理资源必须真的存在 ----
      Path resRoot = root.resolve("src/main/resources");

      for (JsonElement c : categories) {
         if (!c.isJsonObject()) {
            continue;
         }

         JsonArray research = c.getAsJsonObject().getAsJsonArray("research");

         if (research == null) {
            continue;
         }

         for (JsonElement r : research) {
            if (!r.isJsonObject()) {
               continue;
            }

            JsonObject e = r.getAsJsonObject();
            String icon = optString(e, "icon_resource");

            if (icon == null) {
               continue;
            }

            // "tc4auto:textures/misc/xxx.png" → "assets/tc4auto/textures/misc/xxx.png"
            int colon = icon.indexOf(':');
            String ns = colon >= 0 ? icon.substring(0, colon) : "minecraft";
            String path = colon >= 0 ? icon.substring(colon + 1) : icon;

            if (!"tc4auto".equals(ns)) {
               continue;
            }

            Path png = resRoot.resolve("assets").resolve("tc4auto").resolve(path);

            if (!Files.isRegularFile(png)) {
               failures.add("CatalogCheck: 图标资源不存在: " + icon + "（期望 " + png + "）");
            }
         }
      }

      return failures;
   }

   /**
    * 校验单条研究 —— 复刻本体 {@code ResearchDefinition} 构造器的检查项。
    */
   private static void checkEntry(JsonObject e, String catKey, Set<String> keys, List<String> failures) {
      String key = optString(e, "key");

      if (key == null || key.isBlank()) {
         failures.add("CatalogCheck: 研究条目缺少 key");
         return;
      }

      if (!keys.add(key)) {
         failures.add("CatalogCheck: 研究 key 重复: " + key);
      }

      // 本体校验：key 不能为空（Invalid research identity）
      String cat = optString(e, "category");

      if (cat == null || cat.isBlank()) {
         failures.add("CatalogCheck: " + key + " 缺少 category");
      } else if (catKey != null && !cat.equals(catKey)) {
         failures.add("CatalogCheck: " + key + " 的 category (" + cat + ") 与所在分类 (" + catKey + ") 不一致");
      }

      // ---- complexity：本体的硬性上限 3（Invalid research values）----
      if (!e.has("complexity")) {
         failures.add("CatalogCheck: " + key + " 缺少 complexity");
      } else {
         int cx = e.get("complexity").getAsInt();

         if (cx < 0 || cx > MAX_COMPLEXITY) {
            failures.add(
               "CatalogCheck: " + key + " 的 complexity = " + cx + " 超出本体允许的 0.." + MAX_COMPLEXITY
                  + "（本体构造器会抛 Invalid research values，**进游戏必崩**）"
            );
         }
      }

      // ---- warp：必须 >= 0 ----
      if (e.has("warp")) {
         int warp = e.get("warp").getAsInt();

         if (warp < 0) {
            failures.add("CatalogCheck: " + key + " 的 warp = " + warp + " 必须 >= 0（本体构造器会抛 Invalid research values）");
         }
      }

      // ---- aspects：不能有重复（本体报 "Duplicate research aspect"）----
      JsonArray aspects = e.getAsJsonArray("aspects");

      if (aspects == null || aspects.size() == 0) {
         failures.add("CatalogCheck: " + key + " 缺少 aspects");
      } else {
         Set<String> seen = new HashSet<>();
         int total = 0;

         for (JsonElement a : aspects) {
            if (!a.isJsonObject()) {
               failures.add("CatalogCheck: " + key + " 的 aspect 条目必须是对象");
               continue;
            }

            JsonObject ao = a.getAsJsonObject();
            String aspect = optString(ao, "aspect");

            if (aspect == null || aspect.isBlank()) {
               failures.add("CatalogCheck: " + key + " 的 aspect 缺少 aspect 名");
               continue;
            }

            if (!seen.add(aspect)) {
               failures.add("CatalogCheck: " + key + " 的 aspect 重复: " + aspect + "（本体会报 Duplicate research aspect）");
            }

            int amount = ao.has("amount") ? ao.get("amount").getAsInt() : 1;

            if (amount <= 0) {
               failures.add("CatalogCheck: " + key + " 的 aspect " + aspect + " 的 amount = " + amount + " 必须 > 0");
            }

            total += amount;
         }

         // 难度下限：一条 0 要素的研究没有门槛意义。
         if (total < 30) {
            failures.add(
               "CatalogCheck: " + key + " 的要素总量只有 " + total + "，低于门槛研究应有的下限 30"
            );
         }
      }

      // ---- pageCount 必须 >= 1 ----
      if (e.has("pageCount")) {
         int pc = e.get("pageCount").getAsInt();

         if (pc < 1) {
            failures.add("CatalogCheck: " + key + " 的 pageCount = " + pc + " 必须 >= 1");
         }
      }

      // ---- 坐标 ----
      if (!e.has("displayColumn") || !e.has("displayRow")) {
         failures.add("CatalogCheck: " + key + " 缺少 displayColumn / displayRow");
      }

      // ---- 前置 ----
      JsonArray parents = e.getAsJsonArray("parents");

      if (parents == null || parents.size() == 0) {
         failures.add("CatalogCheck: " + key + " 缺少 parents（门槛研究必须有前置）");
      }
   }

   private static String optString(JsonObject o, String field) {
      if (!o.has(field) || o.get(field).isJsonNull()) {
         return null;
      }

      try {
         return o.get(field).getAsString();
      } catch (RuntimeException e) {
         return null;
      }
   }

   /**
    * 定位项目根目录。
    *
    * <p>Gradle 的 JavaExec 默认工作目录是工程目录，但自检也可能在别处被调用，
    * 所以向上找 {@code src/main/resources} 标记。</p>
    */
   private static Path projectRoot() {
      Path cur = Path.of("").toAbsolutePath();

      for (int i = 0; i < 6 && cur != null; i++) {
         if (Files.isDirectory(cur.resolve("src/main/resources"))) {
            return cur;
         }

         cur = cur.getParent();
      }

      return null;
   }
}
