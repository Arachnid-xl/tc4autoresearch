package com.github.tc4auto.service;

import com.github.tc4auto.TC4AutoResearch;
import java.util.LinkedHashSet;
import java.util.Set;
import tc4revival.aspect.Aspect;
import tc4revival.aspect.AspectCatalog;
import tc4revival.research.PlayerKnowledge;

public final class AspectUtils {
   private AspectUtils() {
   }

   public static Set<String> discover(Iterable<String> tags, AspectCatalog catalog, PlayerKnowledge knowledge) {
      Set<String> newly = new LinkedHashSet<>();

      for (String tag : tags) {
         Aspect a;
         try {
            a = catalog.require(tag);
         } catch (RuntimeException e) {
            TC4AutoResearch.LOGGER.debug("[TC4Auto] 未注册 aspect '{}'，跳过发现", tag);
            continue;
         }

         if (!knowledge.knows(a) && knowledge.discover(a)) {
            newly.add(tag);
         }
      }

      return newly;
   }
}
