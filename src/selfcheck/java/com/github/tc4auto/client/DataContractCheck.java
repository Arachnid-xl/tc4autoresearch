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
 * 1.0.11：<b>研究数据文件契约自检</b>。
 *
 * <p><b>为什么需要这个自检</b>：上一次玩家崩溃（{@code complexity: 5}）说明
 * 「单元自检全绿 ≠ 进游戏不崩」。而 {@link CatalogCheck} 只覆盖
 * {@code research_catalog} 一个目录 —— 我们还有 {@code research_pages} 和
 * {@code research_changes} 两个目录会被本体加载，却<b>完全没有自检</b>。</p>
 *
 * <p><b>本自检复刻本体三个解析器的读取契约</b>，逐字段核对：</p>
 *
 * <table border="1">
 *   <caption>本体解析契约</caption>
 *   <tr><th>本体类</th><th>读取的字段</th><th>失败后果</th></tr>
 *   <tr><td>{@code BookDefinitionMigration.upgradeMissingIds}</td>
 *       <td>{@code entries[].key}</td>
 *       <td>NPE → {@code IllegalArgumentException: Invalid research file}</td></tr>
 *   <tr><td>{@code ResearchPages.decode}</td>
 *       <td>{@code entries[].key}, {@code pages[].id}, {@code pages[].type}</td>
 *       <td>NPE / {@code IllegalArgumentException}</td></tr>
 *   <tr><td>{@code ResearchAmendments.entries}</td>
 *       <td>{@code id, research, kind, provider, provider_name, text}</td>
 *       <td>{@code IllegalArgumentException: Missing amendment ...}</td></tr>
 *   <tr><td>{@code ResearchCatalog.decodeEntry}</td>
 *       <td>{@code key, category, displayColumn, displayRow, pageCount}</td>
 *       <td>NPE → 资源重载阶段崩溃</td></tr>
 * </table>
 *
 * <p>这些都是<b>纯 Gson + 文件系统</b>检查，<b>不需要 Minecraft 运行时</b>。
 * 它复刻的是本体<b>读字段</b>的行为，不是复刻本体的校验逻辑全文 ——
 * 后者由 {@link CatalogCheck} 覆盖（complexity/warp/aspect 等）。</p>
 */
public final class DataContractCheck {
   /** 本体 {@code ResearchPage.Type} 的合法枚举名。 */
   private static final Set<String> PAGE_TYPES = Set.of(
      "TEXT", "TEXT_CONCEALED", "DIVIDER", "ILLUSTRATION", "ITEM",
      "NORMAL_CRAFTING", "INFUSION", "ENCHANTING", "CRUCIBLE", "ASPECTS",
      "ORE", "NBT", "SEQUENCE", "REFERENCE", "RUNIC_EXAMPLE", "ARCANE", "CUSTOM"
   );

   /** 本体 {@code ResearchAmendments} 认可的 amendment kind。 */
   private static final Set<String> AMENDMENT_KINDS = Set.of("continuation", "integration");

   /** 本体读取的研究数据目录 → 该文件顶层数组所在的字段名。 */
   private static final String[][] FOLDERS = {
      {"research_catalog", "categories"},
      {"research_pages", "entries"},
      {"research_changes", "entries"}
   };

   private DataContractCheck() {
   }

   public static void main(String[] args) {
      List<String> failures = run();

      if (failures.isEmpty()) {
         System.out.println("[DataContractCheck] PASS - all checks green");
      } else {
         System.out.println("[DataContractCheck] FAIL - " + failures.size() + " problem(s):");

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
         failures.add("DataContractCheck: 找不到项目根目录（无法定位 src/main/resources）");
         return failures;
      }

      Path dataRoot = root.resolve("src/main/resources/data/tc4auto");

      // 本体把【所有命名空间】的同名目录合并进同一个数组，
      // 所以每个文件都要能独立通过本体的单文件解析路径。
      Set<String> catalogKeys = new HashSet<>();
      Set<String> pageKeys = new HashSet<>();
      int changeCount = 0;

      for (String[] folder : FOLDERS) {
         Path dir = dataRoot.resolve(folder[0]);

         if (!Files.isDirectory(dir)) {
            continue;
         }

         for (Path file : listJson(dir)) {
            String where = folder[0] + "/" + file.getFileName();

            JsonObject root2;

            try {
               root2 = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
               failures.add("DataContractCheck: " + where + " JSON 解析失败: " + e);
               continue;
            }

            // ---- 本体 read()：每个文件顶层必须有 "format": 1 ----
            if (!root2.has("format") || root2.get("format").isJsonNull()
               || root2.get("format").getAsInt() != 1) {
               failures.add("DataContractCheck: " + where + " 缺少 \"format\": 1（本体会抛 Unsupported research format）");
               continue;
            }

            if (!root2.has(folder[1]) || !root2.get(folder[1]).isJsonArray()) {
               failures.add("DataContractCheck: " + where + " 缺少 \"" + folder[1] + "\" 数组（本体按此字段名读取）");
               continue;
            }

            JsonArray array = root2.getAsJsonArray(folder[1]);

            switch (folder[0]) {
               case "research_catalog" -> checkCatalog(array, where, catalogKeys, failures);
               case "research_pages" -> checkPages(array, where, pageKeys, failures);
               case "research_changes" -> changeCount += checkChanges(array, where, failures);
               default -> {
               }
            }
         }
      }

      // ---- 跨文件一致性：catalog 的 key 必须在 pages 里有对应条目 ----
      // 本体 ResearchPages.validate 会 catalog.require(key)；
      // 反过来，pages 里的 key 也必须能在 catalog 里找到（catalog.require）。
      for (String pageKey : pageKeys) {
         if (!catalogKeys.contains(pageKey)) {
            failures.add("DataContractCheck: research_pages 里的 key \"" + pageKey + "\" 在 research_catalog 里不存在（本体 catalog.require 会抛异常）");
         }
      }

      // ---- 跨文件一致性：变更条目必须指向已存在的研究 ----
      // checkChanges 已逐字段验证过 id/research/kind/provider/provider_name/text，
      // 这里只需要交叉核对 research 指向的研究确实在 catalog 里。
      for (String research : changeTargets) {
         if (!catalogKeys.contains(research)) {
            failures.add("DataContractCheck: research_changes 里的 research \"" + research + "\" 在 research_catalog 里不存在");
         }
      }

      // ---- 页数一致性 ----
      // 本体 ResearchPages.validate：pages.size() 必须等于 catalog 的 pageCount。
      //
      // 关键：本体 ResearchAmendments.materialize 会【重写】catalog 的 pageCount
      //   counts.put(research, pages.size());          // 原页数 + 变更追加的页数
      //   entry.addProperty("pageCount", count);
      // 然后才执行 pages.validate(catalog)。
      // 所以 catalog 里【声明的】pageCount 必须等于 research_pages 的原始页数
      // （变更追加之前的基准），否则本体重写后的值与实际页数对不上 →
      // IllegalArgumentException: Research page count mismatch。
      java.util.Map<String, Integer> perResearch = countChangesPerResearch(dataRoot.resolve("research_changes"));

      for (String catalogKey : catalogKeys) {
         int declared = declaredPageCount(dataRoot, catalogKey);

         if (declared >= 0) {
            int authored = pageCounts.getOrDefault(catalogKey, 0);

            if (declared != authored) {
               failures.add(
                  "DataContractCheck: 研究 \"" + catalogKey + "\" 的 pageCount = " + declared
                     + "，但 research_pages 只声明了 " + authored
                     + " 页 —— 本体 materialize 会把 pageCount 重写成 " + (authored + perResearch.getOrDefault(catalogKey, 0))
                     + "，而 validate 期望 " + (authored + perResearch.getOrDefault(catalogKey, 0))
                     + "，基准值对不上会抛 Research page count mismatch"
               );
            }
         }
      }

      return failures;
   }

   /** 每个研究 key 在 research_pages 里声明的页数。 */
   private static final java.util.Map<String, Integer> pageCounts = new java.util.HashMap<>();

   /** research_changes 指向的研究 key（用于交叉核对 catalog）。 */
   private static final Set<String> changeTargets = new HashSet<>();

   /**
    * 复刻本体 {@code ResearchCatalog.decodeEntry} 的字段读取。
    */
   private static void checkCatalog(JsonArray array, String where, Set<String> keys, List<String> failures) {
      for (JsonElement e : array) {
         if (!e.isJsonObject()) {
            failures.add("DataContractCheck: " + where + " 分类不是对象");
            continue;
         }

         JsonObject cat = e.getAsJsonObject();

         // 本体 decodeCategory：string(category, "key"/"icon"/"background") —— 缺任一即 NPE
         requireString(cat, "key", where + " 分类", failures);
         requireString(cat, "icon", where + " 分类", failures);
         requireString(cat, "background", where + " 分类", failures);

         if (!cat.has("research") || !cat.get("research").isJsonArray()) {
            failures.add("DataContractCheck: " + where + " 分类缺少 \"research\" 数组");
            continue;
         }

         for (JsonElement r : cat.getAsJsonArray("research")) {
            if (!r.isJsonObject()) {
               failures.add("DataContractCheck: " + where + " 研究条目不是对象");
               continue;
            }

            JsonObject entry = r.getAsJsonObject();
            String key = requireString(entry, "key", where + " 研究条目", failures);

            // 本体 decodeEntry：这些字段缺失会直接 NPE
            requireString(entry, "category", where + " 研究条目", failures);
            requireInt(entry, "displayColumn", where + " 研究条目", failures);
            requireInt(entry, "displayRow", where + " 研究条目", failures);
            requireInt(entry, "pageCount", where + " 研究条目", failures);

            if (key != null && !keys.add(key)) {
               failures.add("DataContractCheck: " + where + " 研究 key 重复: " + key + "（本体会抛 Duplicate research pages / 覆盖）");
            }
         }
      }
   }

   /**
    * 复刻本体 {@code BookDefinitionMigration.upgradeMissingIds} +
    * {@code ResearchPages.decode} + {@code ResearchPage.decode} 的字段读取。
    */
   private static void checkPages(JsonArray array, String where, Set<String> keys, List<String> failures) {
      for (JsonElement e : array) {
         if (!e.isJsonObject()) {
            failures.add("DataContractCheck: " + where + " 条目不是对象");
            continue;
         }

         JsonObject entry = e.getAsJsonObject();

         // 本体 upgradeMissingIds 第一行就是 entry.get("key").getAsString()
         String key = requireString(entry, "key", where + " 条目", failures);

         if (key != null) {
            keys.add(key);
         }

         if (!entry.has("pages") || !entry.get("pages").isJsonArray()) {
            failures.add("DataContractCheck: " + where + " 条目缺少 \"pages\" 数组（本体 decode 直接 getAsJsonArray）");
            continue;
         }

         int count = 0;

         for (JsonElement p : entry.getAsJsonArray("pages")) {
            if (!p.isJsonObject()) {
               failures.add("DataContractCheck: " + where + " 页面不是对象");
               continue;
            }

            JsonObject page = p.getAsJsonObject();
            count++;

            // 本体 ResearchPage.decode：id 必填且不能为空白
            String id = requireString(page, "id", where + " 页面", failures);

            if (id != null && id.isBlank()) {
               failures.add("DataContractCheck: " + where + " 页面 id 为空白（本体抛 Book component requires an id）");
            }

            // 本体 decode：type 必填且必须是合法枚举名
            String type = requireString(page, "type", where + " 页面", failures);

            if (type != null && !type.contains(":") && !PAGE_TYPES.contains(type)) {
               failures.add("DataContractCheck: " + where + " 页面 type \"" + type + "\" 不是本体的合法枚举值");
            }
         }

         if (key != null) {
            pageCounts.put(key, count);
         }
      }
   }

   /**
    * 复刻本体 {@code ResearchAmendments.entries} 的字段读取与取值校验。
    *
    * @return 本文件里的变更条目数
    */
   private static int checkChanges(JsonArray array, String where, List<String> failures) {
      int count = 0;
      Set<String> ids = new HashSet<>();

      for (JsonElement e : array) {
         if (!e.isJsonObject()) {
            failures.add("DataContractCheck: " + where + " 条目不是对象");
            continue;
         }

         JsonObject entry = e.getAsJsonObject();
         count++;

         // 本体：for (String required : List.of("id","research","kind","provider","provider_name"))
         for (String required : List.of("id", "research", "kind", "provider", "provider_name")) {
            if (!entry.has(required) || entry.get(required).isJsonNull()) {
               failures.add("DataContractCheck: " + where + " 缺少 \"" + required + "\"（本体抛 Missing amendment " + required + "）");
            }
         }

         String id = entry.has("id") && !entry.get("id").isJsonNull() ? entry.get("id").getAsString() : null;

         if (id != null) {
            if (id.isBlank()) {
               failures.add("DataContractCheck: " + where + " id 为空白（本体抛 Duplicate/empty amendment id）");
            } else if (!ids.add(id)) {
               failures.add("DataContractCheck: " + where + " id 重复: " + id + "（本体抛 Duplicate/empty amendment id）");
            }
         }

         // 本体：Set.of("continuation","integration").contains(kind)
         if (entry.has("kind") && !entry.get("kind").isJsonNull()) {
            String kind = entry.get("kind").getAsString();

            if (!AMENDMENT_KINDS.contains(kind)) {
               failures.add("DataContractCheck: " + where + " kind \"" + kind + "\" 不是本体的合法取值（continuation / integration）");
            }
         }

         // 本体：changes 目录的条目必须有 text
         if (!entry.has("text") || entry.get("text").isJsonNull()) {
            failures.add("DataContractCheck: " + where + " 缺少 \"text\"（本体抛 Missing amendment text）");
         }

         if (entry.has("research") && !entry.get("research").isJsonNull()) {
            changeTargets.add(entry.get("research").getAsString());
         }
      }

      return count;
   }

   /** 统计每个研究被变更条目追加的页数（本体 materialize 会把这些页追加进去）。 */
   private static java.util.Map<String, Integer> countChangesPerResearch(Path changesDir) {
      java.util.Map<String, Integer> result = new java.util.HashMap<>();

      if (!Files.isDirectory(changesDir)) {
         return result;
      }

      for (Path file : listJson(changesDir)) {
         try {
            JsonObject root2 = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();

            if (!root2.has("entries")) {
               continue;
            }

            for (JsonElement e : root2.getAsJsonArray("entries")) {
               JsonObject entry = e.getAsJsonObject();

               if (!entry.has("research") || entry.get("research").isJsonNull()) {
                  continue;
               }

               result.merge(entry.get("research").getAsString(), 1, Integer::sum);
            }
         } catch (IOException | RuntimeException e) {
            // 已在 checkChanges 里报过，这里不重复
         }
      }

      return result;
   }

   /** 读出 catalog 里某研究声明的 pageCount；读不到返回 -1。 */
   private static int declaredPageCount(Path dataRoot, String researchKey) {
      Path dir = dataRoot.resolve("research_catalog");

      if (!Files.isDirectory(dir)) {
         return -1;
      }

      for (Path file : listJson(dir)) {
         try {
            JsonObject root2 = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();

            if (!root2.has("categories")) {
               continue;
            }

            for (JsonElement c : root2.getAsJsonArray("categories")) {
               JsonObject cat = c.getAsJsonObject();

               if (!cat.has("research")) {
                  continue;
               }

               for (JsonElement r : cat.getAsJsonArray("research")) {
                  JsonObject entry = r.getAsJsonObject();

                  if (researchKey.equals(entry.has("key") ? entry.get("key").getAsString() : null)
                     && entry.has("pageCount")) {
                     return entry.get("pageCount").getAsInt();
                  }
               }
            }
         } catch (IOException | RuntimeException e) {
            // 已在别处报过
         }
      }

      return -1;
   }

   private static String requireString(JsonObject o, String field, String where, List<String> failures) {
      if (!o.has(field) || o.get(field).isJsonNull()) {
         failures.add("DataContractCheck: " + where + " 缺少 \"" + field + "\"（本体会抛 NullPointerException）");
         return null;
      }

      try {
         return o.get(field).getAsString();
      } catch (RuntimeException e) {
         failures.add("DataContractCheck: " + where + " 的 \"" + field + "\" 不是字符串");
         return null;
      }
   }

   private static void requireInt(JsonObject o, String field, String where, List<String> failures) {
      if (!o.has(field) || o.get(field).isJsonNull()) {
         failures.add("DataContractCheck: " + where + " 缺少 \"" + field + "\"（本体会抛 NullPointerException）");
         return;
      }

      try {
         o.get(field).getAsInt();
      } catch (RuntimeException e) {
         failures.add("DataContractCheck: " + where + " 的 \"" + field + "\" 不是数字");
      }
   }

   /** 列出目录下的所有 .json 文件（排序，保证结果可复现）。 */
   private static List<Path> listJson(Path dir) {
      List<Path> result = new ArrayList<>();

      try (var stream = Files.list(dir)) {
         stream.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().forEach(result::add);
      } catch (IOException e) {
         // 目录不可读时当作没有文件
      }

      return result;
   }

   /**
    * 定位项目根目录。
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
