package com.github.tc4auto.bootstrap;

import com.github.tc4auto.TC4AutoResearch;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 1.0.5+5: 支持 TC4 0.4.84 新增的「解包后文件夹」资源格式.
 *
 * <p>旧版本只支持 {@code *.jar}, 0.4.84 改用两种候选:
 * <ul>
 *   <li>{@code *.jar} — 旧 zip 格式</li>
 *   <li>{@code 目录/} + 内部 {@code 目录/.original-resources.json} — 新解包格式,
 *       由 {@link com.google.gson} 读 {@code source_sha256} 与本工程资源声明 sha256 比对</li>
 * </ul>
 * </p>
 *
 * <p>对齐 TC4 内部 {@code tc4revival.resources.OriginalResources.candidates()} 的两种判定.</p>
 */
public final class JarInspection {
   private static final String MANIFEST_FILE = ".original-resources.json";

   /** Gson 实例是线程安全且无状态的，重复创建纯属浪费。 */
   private static final Gson GSON = new Gson();

   private JarInspection() {
   }

   public static String signatureEntry(Path base, Path file) {
      long size;
      long mtime;
      try {
         size = Files.size(file);
         mtime = Files.getLastModifiedTime(file).toMillis();
      } catch (IOException e) {
         return null;
      }

      String name = file.getFileName().toString();
      return base.relativize(file).toString().replace('\\', '/') + "|" + size + "|" + mtime + "|" + (Files.isDirectory(file) ? "dir" : "jar");
   }

   public static List<String> directorySignature(Path gameDir, List<String> relativeDirs) {
      List<String> out = new ArrayList<>();

      for (String rel : relativeDirs) {
         collectCandidates(out, gameDir.resolve(rel), gameDir);
      }

      Collections.sort(out);
      return out;
   }

   private static void collectCandidates(List<String> out, Path dir, Path base) {
      if (!Files.isDirectory(dir)) {
         return;
      }
      try (Stream<Path> stream = Files.list(dir)) {
         for (Path p : (Iterable<Path>) stream::iterator) {
            String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
            boolean isJar = Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && name.endsWith(".jar");
            boolean isDir = Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)
               && !name.startsWith(".")
               && Files.isRegularFile(p.resolve(MANIFEST_FILE), LinkOption.NOFOLLOW_LINKS);
            if (isJar || isDir) {
               String s = signatureEntry(base, p);
               if (s != null) {
                  out.add(s);
               }
            }
         }
      } catch (IOException ignored) {
      }
   }

   public static JarProbe probe(Path path, String declaredSha256) {
      if (path == null || !Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
         return JarProbe.miss();
      }
      if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
         return probeDirectory(path, declaredSha256);
      }
      if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
          && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
         return probeJar(path, declaredSha256);
      }
      return JarProbe.miss();
   }

   /**
    * 1.0.5+5: 探测「解包后目录」格式 —— 读 {@code 目录/.original-resources.json} 的
    * {@code source_sha256} 与本工程声明 sha256 比对.
    *
    * <p>对齐 TC4 内部 {@code ProcessedOriginalResources.read()} 的判定:
    * manifest.format == 1, modid/minecraft_version 与目标一致, source_sha256 合法 hex64.</p>
    */
   private static JarProbe probeDirectory(Path dir, String declaredSha256) {
      Path manifest = dir.resolve(MANIFEST_FILE);
      if (!Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS)) {
         return JarProbe.miss();
      }
      try (Reader reader = Files.newBufferedReader(manifest, StandardCharsets.UTF_8)) {
         if (Files.size(manifest) > 4L * 1024L * 1024L) {
            return JarProbe.miss();
         }
         JsonElement el = GSON.fromJson(reader, JsonElement.class);
         if (el == null || !el.isJsonObject()) {
            return JarProbe.miss();
         }
         JsonObject obj = el.getAsJsonObject();
         // 不强校验 format/modid/minecraft_version —— 我们的 declaredSha256 已经足够精确,
         // 0.4.84 之后还可能扩展 format. 仅看 source_sha256 一项.
         if (!obj.has("source_sha256")) {
            return JarProbe.miss();
         }
         String sourceHash = obj.get("source_sha256").getAsString();
         if (!sourceHash.matches("[0-9a-f]{64}")) {
            return JarProbe.miss();
         }
         if (declaredSha256 != null && !declaredSha256.equalsIgnoreCase(sourceHash)) {
            return JarProbe.miss();
         }
         // 提取 version (manifest 不一定有, 退化 unknown)
         String version = obj.has("version") ? obj.get("version").getAsString() : "unknown";
         if (version == null || version.isEmpty()) {
            version = "unknown";
         }
         return JarProbe.hit(version);
      } catch (IOException | JsonSyntaxException | IllegalStateException ex) {
         return JarProbe.miss();
      }
   }

   private static JarProbe probeJar(Path jar, String declaredSha256) {
      try (ZipFile zip = new ZipFile(jar.toFile())) {
         if (zip.getEntry("META-INF/mods.toml") != null) {
            return JarProbe.miss();
         }
         String version = "unknown";
         ZipEntry info = zip.getEntry("mcmod.info");
         if (info != null) {
            try (InputStream in = zip.getInputStream(info)) {
               String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
               McmodInfo parsed = parseMcmodInfo(json);
               if (parsed.matchesName()) {
                  return JarProbe.hit(parsed.version());
               }
               version = parsed.version();
            }
         }
         Enumeration<? extends ZipEntry> en = zip.entries();
         while (en.hasMoreElements()) {
            if (en.nextElement().getName().toLowerCase(Locale.ROOT).contains("autoresearch")) {
               return JarProbe.hit(version);
            }
         }
         return declaredSha256 != null && declaredSha256.equalsIgnoreCase(sha256(jar)) ? JarProbe.hit(version) : JarProbe.miss();
      } catch (IOException ex) {
         return JarProbe.miss();
      }
   }

   private static McmodInfo parseMcmodInfo(String json) {
      String lower = json.toLowerCase(Locale.ROOT);
      try {
         JsonElement el = GSON.fromJson(json, JsonElement.class);
         if (el != null && el.isJsonArray()) {
            for (JsonElement child : el.getAsJsonArray()) {
               if (child.isJsonObject()) {
                  JsonObject obj = child.getAsJsonObject();
                  String name = stringOf(obj, "name");
                  String modid = stringOf(obj, "modid");
                  String version = stringOf(obj, "version");
                  if (name != null && name.toLowerCase(Locale.ROOT).contains("autoresearch") || modid != null && modid.toLowerCase(Locale.ROOT).contains("autoresearch")) {
                     return new McmodInfo(true, version == null ? "unknown" : version);
                  }
               }
            }
         } else if (el != null && el.isJsonObject()) {
            JsonObject obj = el.getAsJsonObject();
            String name = stringOf(obj, "name");
            if (name != null && name.toLowerCase(Locale.ROOT).contains("autoresearch")) {
               return new McmodInfo(true, Objects.requireNonNullElse(stringOf(obj, "version"), "unknown"));
            }
         }
      } catch (JsonSyntaxException ignored) {
      }
      return !lower.contains("autoresearch") && !lower.contains("auto research")
         ? McmodInfo.UNKNOWN
         : new McmodInfo(true, scanVersionFallback(json));
   }

   private static String stringOf(JsonObject obj, String key) {
      JsonElement v = obj.get(key);
      return v != null && !v.isJsonNull() ? v.getAsString() : null;
   }

   private static String scanVersionFallback(String json) {
      int i = json.indexOf("\"version\"");
      if (i < 0) return "unknown";
      int colon = json.indexOf(':', i + 9);
      if (colon < 0) return "unknown";
      int q1 = json.indexOf('"', colon + 1);
      if (q1 < 0) return "unknown";
      int q2 = json.indexOf('"', q1 + 1);
      return q2 < 0 ? "unknown" : json.substring(q1 + 1, q2);
   }

   public static String sha256(Path p) {
      try (InputStream in = Files.newInputStream(p)) {
         MessageDigest md = MessageDigest.getInstance("SHA-256");
         byte[] buf = new byte[1048576];
         int n;
         while ((n = in.read(buf)) > 0) {
            md.update(buf, 0, n);
         }
         return HexFormat.of().formatHex(md.digest());
      } catch (IOException | NoSuchAlgorithmException e) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] sha256 of {} failed", p, e);
         return "";
      }
   }

   /**
    * 1.0.5+5: 找 thaumcraft/ 与 mods/ 下的 TC4 资源候选 (jar 或带 .original-resources.json 的目录).
    */
   public static Optional<Path> findInDirs(Path gameDir, List<String> relativeDirs, String declaredSha256) {
      for (String rel : relativeDirs) {
         Path dir = gameDir.resolve(rel);
         if (!Files.isDirectory(dir)) {
            continue;
         }
         try (Stream<Path> stream = Files.list(dir)) {
            for (Path p : (Iterable<Path>) stream::iterator) {
               String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
               boolean isJar = Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && name.endsWith(".jar");
               boolean isDir = Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)
                  && !name.startsWith(".")
                  && Files.isRegularFile(p.resolve(MANIFEST_FILE), LinkOption.NOFOLLOW_LINKS);
               if (!isJar && !isDir) {
                  continue;
               }
               if (probe(p, declaredSha256).matched()) {
                  return Optional.of(p);
               }
            }
         } catch (IOException ignored) {
         }
      }
      return Optional.empty();
   }

   public record JarProbe(boolean matched, String version) {
      private static final JarProbe MISS = new JarProbe(false, "unknown");
      public static JarProbe hit(String version) {
         return new JarProbe(true, version);
      }
      public static JarProbe miss() {
         return MISS;
      }
   }

   private record McmodInfo(boolean matchesName, String version) {
      static final McmodInfo UNKNOWN = new McmodInfo(false, "unknown");
   }
}