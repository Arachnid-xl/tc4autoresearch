package com.github.tc4auto;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public final class ModVersion {
   private static final String RESOURCE = "/tc4auto-version.properties";
   private static final String UNKNOWN = "unknown";
   private static final String VERSION;
   private static final String TAGLINE;

   private ModVersion() {
   }

   public static String version() {
      return VERSION;
   }

   public static String tagline() {
      return TAGLINE;
   }

   public static String display() {
      return TAGLINE.isEmpty() ? VERSION : VERSION + " " + TAGLINE;
   }

   static {
      String v = "unknown";
      String t = "";

      try (InputStream in = ModVersion.class.getResourceAsStream("/tc4auto-version.properties")) {
         if (in != null) {
            Properties p = new Properties();
            p.load(in);
            String loaded = p.getProperty("version");
            if (loaded != null && !loaded.isBlank()) {
               v = loaded.trim();
            }

            String loadedTag = p.getProperty("tagline");
            if (loadedTag != null) {
               t = loadedTag.trim();
            }
         }
      } catch (IOException var8) {
      }

      VERSION = v;
      TAGLINE = t;
   }
}
