package com.github.tc4auto.bootstrap;

import com.github.tc4auto.TC4AutoResearch;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraftforge.fml.loading.FMLPaths;
import tc4revival.resources.AddonResourceRequirements;
import tc4revival.resources.AddonResourceRequirements.Requirement;
import tc4revival.resources.AddonResourceRequirements.Scan;

/**
 * 1.0.9：原版资源探测（<b>降级为「可选」</b>）。
 *
 * <p><b>1.0.9 变更</b>：本类原本是一道<b>硬门禁</b> —— 找不到 1.7.10 时代的
 * 旧模组 jar（{@code TCAutoResearchByEmil}）就拒绝解算。</p>
 *
 * <p>调查结论（1.0.9）：</p>
 * <ul>
 *   <li>旧模组是 <b>1.7.10 时代</b>的产物（无 {@code mods.toml}，mixin 引用
 *       {@code cpw.mods.fml.*} / {@code thaumcraft.common.*}）——
 *       这些类在 1.20.1 里<b>根本不存在</b>，旧模组在现代本体上<b>跑不起来</b>。</li>
 *   <li>本体 TC4 <b>完全不引用</b>旧模组（扫过 jar 内全部 class，0 命中）。</li>
 *   <li>我们自己的代码也 <b>0 处</b>引用旧模组的类 —— 算法层全是自己的。</li>
 * </ul>
 *
 * <p>所以这道门禁<b>从来没有存在过的技术必要</b>，只是一道人为的「原版必须在场」
 * 要求。现改为：<b>探测仍然做（用于日志与提示），但绝不再阻断功能</b>。</p>
 */
public final class AddonResearchBootstrap {
   /**
    * 1.0.9：1.7.10 原版模组 {@code TCAutoResearchByEmil} 的已知 SHA-256。
    *
    * <p>仅用于<b>识别</b>（玩家若恰好还装着旧 jar，我们认得出它），
    * <b>不向本体声明</b>资源需求。</p>
    */
   private static final String KNOWN_LEGACY_SHA256 = "a01044c7927225a6932b6623bf23044800f79ed6bb8a3bc72c991d3050a3fe07";
   /** 1.0.9：1.7.10 原版模组的 modId（仅用于识别）。 */
   private static final String KNOWN_LEGACY_MOD_ID = "TCAutoResearchByEmil";
   private static final String CACHE_FILE = "config/tc4auto-gate.json";
   private static final List<String> SEARCH_DIRS = List.of("thaumcraft", "mods");
   private static volatile String declaredSha256;
   private static volatile String legacyModId;
   private static volatile Boolean cached;
   private static volatile Path originalJar;
   private static volatile String originalVersion = "unknown";
   /** 1.0.9：探测是否已经跑过（避免每 tick 重复扫盘）。 */
   private static volatile boolean probed;

   private AddonResearchBootstrap() {
   }

   /**
    * 1.0.9：初始化已知信息（不再读资源声明文件）。
    */
   public static void ensure() {
      if (declaredSha256 == null) {
         loadDeclaration();
      }
   }

   /**
    * 1.0.9：探测原版资源（<b>只做一次</b>，失败不抛异常）。
    *
    * <p><b>不阻断功能</b> —— 找不到旧 jar 只是没有「原版资源」可用，
    * 而我们的算法是自足的，照常工作。</p>
    */
   public static void probeOnce() {
      if (probed) {
         return;
      }

      probed = true;

      try {
         boolean found = compute();
         if (found) {
            TC4AutoResearch.LOGGER.info(
               "[TC4Auto] 找到原版资源（可选，仅用于兼容性参考）: {} (version {})", originalJar, originalVersion
            );
         } else {
            TC4AutoResearch.LOGGER.info(
               "[TC4Auto] 未找到 1.7.10 原版资源 —— 正常现象，1.0.9 起本模组不依赖它，照常工作"
            );
         }
      } catch (RuntimeException e) {
         // 探测失败绝不能影响启动 —— 本模组不依赖原版资源。
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 原版资源探测失败（不影响功能）", e);
      }
   }

   /**
    * 1.0.9：原版资源是否在位。
    *
    * <p><b>语义已变</b>：1.0.8 里这个方法返回 false 会<b>拒绝解算</b>；
    * 现在它只用于<b>展示性提示</b>，<b>不阻断</b>任何操作。</p>
    */
   public static boolean isAvailable() {
      Boolean c = cached;
      if (c == null) {
         c = compute();
      }

      return c;
   }

   /**
    * 1.0.9：原版资源是否仍在位（不阻断功能，仅用于提示）。
    *
    * <p>保留这个方法是为了兼容既有调用点 —— 但它的返回值<b>不再</b>被当作
    * 解算的前置条件。</p>
    */
   public static boolean verifyStillPresent() {
      if (cached != null && cached) {
         if (originalJar != null && !Files.exists(originalJar, LinkOption.NOFOLLOW_LINKS)) {
               TC4AutoResearch.LOGGER.info("[TC4Auto] 原版资源已被移走（不影响功能，1.0.9 起不依赖它）: {}", originalJar);
            cached = false;
            originalJar = null;
            deleteCacheQuietly();
         }

         return cached;
      } else {
         return compute();
      }
   }

   public static Path originalJar() {
      return originalJar;
   }

   public static String originalVersion() {
      return originalVersion;
   }

   private static boolean compute() {
      Path gameDir = FMLPaths.GAMEDIR.get();
      List<String> signature = JarInspection.directorySignature(gameDir, SEARCH_DIRS);
      Optional<AddonResearchBootstrap.CacheEntry> cached = readCache();
      if (cached.isPresent() && cached.get().matches(signature)) {
         originalJar = cached.get().jarPath(gameDir);
         originalVersion = cached.get().version;
         AddonResearchBootstrap.cached = true;
         return true;
      }

      boolean ok = authoritativeScan(gameDir);
      if (ok) {
         writeCache(signature);
      } else {
         deleteCacheQuietly();
      }

      return ok;
   }

   private static boolean authoritativeScan(Path gameDir) {
      boolean fallbackNeeded = false;
      if (legacyModId != null) {
         try {
            for (Requirement req : AddonResourceRequirements.installed()) {
               if (legacyModId.equals(req.legacyModId())) {
                  Scan scan = AddonResourceRequirements.scan(gameDir, List.of(req));
                  if (scan.missing().isEmpty()) {
                     Optional<Path> jar = JarInspection.findInDirs(gameDir, SEARCH_DIRS, declaredSha256);
                     if (jar.isPresent()) {
                        recordFoundJar(jar.get(), "本体判定通过");
                        return true;
                     }
                  }

                  fallbackNeeded = true;
                  TC4AutoResearch.LOGGER.debug("[TC4Auto] 本体判定原版资源缺失，转兜底文件检测复核: missing={}, warnings={}", scan.missing(), scan.warnings());
                  break;
               }
            }
         } catch (Throwable t) {
            TC4AutoResearch.LOGGER.debug("[TC4Auto] 本体资源判定不可用，回退到文件检测", t);
         }
      }

      Optional<Path> found = JarInspection.findInDirs(gameDir, SEARCH_DIRS, declaredSha256);
      if (found.isPresent()) {
         recordFoundJar(found.get(), fallbackNeeded ? "兜底复核推翻本体判定" : "纯文件检测命中");
         return true;
      } else {
         cached = false;
         // 1.0.9：找不到原版资源是<b>正常现象</b>（本模组已不依赖它）——
         // 所以降级为 debug 级别，不再每次启动都打一条 warn 吓人。
         TC4AutoResearch.LOGGER.debug(
            "[TC4Auto] 未找到原版资源文件（{}）—— 1.0.9 起不依赖，功能不受影响",
            fallbackNeeded ? "本体判定缺失且兜底未命中" : "本体无此声明且兜底未命中"
         );
         return false;
      }
   }

   private static void recordFoundJar(Path jar, String reason) {
      originalJar = jar;
      originalVersion = JarInspection.probe(jar, declaredSha256).version();
      cached = true;
      TC4AutoResearch.LOGGER.info("[TC4Auto] 原版资源已就位: {} (version {}, {}, {})", jar, originalVersion, Files.isDirectory(jar) ? "目录" : "jar", reason);
   }

   /**
    * 1.0.9：加载「原版资源」的已知信息。
    *
    * <p><b>为什么改成硬编码常量</b>：1.0.8 时这些信息来自
    * {@code data/tc4auto/thaumcraft/original_resources.json}。但那个文件
    * <b>不能留</b> —— 本体 TC4 的 {@code AddonResourceRequirements.installed()}
    * 会遍历所有已加载模组、读各自的 {@code data/<modid>/thaumcraft/original_resources.json}，
    * 把我们声明的 {@code legacy_modid + sha256} 当成「需要一个外部资源包」，
    * 然后在<b>标题界面</b>弹出阻断性的「资源缺失」界面（{@code OriginalResourceScreen}）。
    *
    * <p>既然 1.0.9 已经不依赖原版资源了，这个声明文件必须删除 ——
    * 留着它反而会让游戏启动时被本体拦下来。</p>
    *
    * <p>所以这里把已知信息内联成本常量：<b>仍然能识别</b>旧 jar（用于兼容提示），
    * 但<b>不再向本体声明</b>任何资源需求。</p>
    */
   private static void loadDeclaration() {
      declaredSha256 = KNOWN_LEGACY_SHA256;
      legacyModId = KNOWN_LEGACY_MOD_ID;
   }

   private static Optional<AddonResearchBootstrap.CacheEntry> readCache() {
      Path f = FMLPaths.GAMEDIR.get().resolve("config/tc4auto-gate.json");
      if (!Files.isRegularFile(f)) {
         return Optional.empty();
      }

      try {
         List<String> lines = Files.readAllLines(f, StandardCharsets.UTF_8);
         if (lines.isEmpty()) {
            return Optional.empty();
         }

         if (!lines.get(0).startsWith("sha256=")) {
            return Optional.empty();
         }

         if (declaredSha256 != null && !lines.get(0).substring("sha256=".length()).equals(declaredSha256)) {
            return Optional.empty();
         }

         List<String> sig = new ArrayList<>();
         String jar = null;
         String ver = "unknown";

         for (int i = 1; i < lines.size(); i++) {
            String l = lines.get(i);
            if (l.startsWith("jar=")) {
               jar = l.substring(4);
            } else if (l.startsWith("version=")) {
               ver = l.substring(8);
            } else if (l.startsWith("file=")) {
               sig.add(l.substring(5));
            }
         }

         return Optional.of(new AddonResearchBootstrap.CacheEntry(sig, jar, ver));
      } catch (IOException e) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 读入门禁缓存失败", e);
         return Optional.empty();
      }
   }

   private static void writeCache(List<String> signature) {
      Path f = FMLPaths.GAMEDIR.get().resolve("config/tc4auto-gate.json");

      try {
         Files.createDirectories(f.getParent());
         StringBuilder sb = new StringBuilder();
         sb.append("sha256=").append(declaredSha256 == null ? "" : declaredSha256).append('\n');
         sb.append("jar=").append(originalJar == null ? "" : FMLPaths.GAMEDIR.get().relativize(originalJar).toString().replace('\\', '/')).append('\n');
         sb.append("version=").append(originalVersion).append('\n');

         for (String s : signature) {
            sb.append("file=").append(s).append('\n');
         }

         Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
         Files.write(tmp, sb.toString().getBytes(StandardCharsets.UTF_8));

         try {
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (IOException e) {
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException e) {
         TC4AutoResearch.LOGGER.warn("[TC4Auto] 写入门禁缓存失败（不影响功能，仅损失加速）", e);
      }
   }

   private static void deleteCacheQuietly() {
      try {
         Files.deleteIfExists(FMLPaths.GAMEDIR.get().resolve("config/tc4auto-gate.json"));
      } catch (IOException var1) {
      }
   }

   private record CacheEntry(List<String> signature, String jarRel, String version) {
      boolean matches(List<String> sig) {
         return this.signature.equals(sig);
      }

      Path jarPath(Path gameDir) {
         return this.jarRel != null && !this.jarRel.isEmpty() ? gameDir.resolve(this.jarRel) : null;
      }
   }
}
