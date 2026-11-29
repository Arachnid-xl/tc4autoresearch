package com.github.tc4auto.service;

import com.github.tc4auto.solver.domain.Aspect;
import com.github.tc4auto.solver.domain.KnowledgeView;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class KnowledgeFingerprint {
   private KnowledgeFingerprint() {
   }

   public static long of(Map<String, Integer> heldAspects) {
      long h = -3750763034362895579L;
      h ^= heldAspects.size();
      h *= 1099511628211L;

      for (String tag : new TreeSet<>(heldAspects.keySet())) {
         for (int i = 0; i < tag.length(); i++) {
            h ^= tag.charAt(i);
            h *= 1099511628211L;
         }

         int qty = heldAspects.getOrDefault(tag, 0);
         h ^= qty;
         h *= 1099511628211L;
      }

      return h;
   }

   public static long ofSet(Set<String> tags) {
      long h = -3750763034362895579L;
      h ^= tags.size();
      h *= 1099511628211L;

      for (String tag : new TreeSet<>(tags)) {
         for (int i = 0; i < tag.length(); i++) {
            h ^= tag.charAt(i);
            h *= 1099511628211L;
         }
      }

      return h;
   }

   public static Set<String> heldTags(KnowledgeView knowledge, List<Aspect> allAspects) {
      Set<String> out = new LinkedHashSet<>();
      if (knowledge != null && allAspects != null) {
         for (Aspect a : allAspects) {
            int qty;
            try {
               qty = knowledge.pool(a);
            } catch (RuntimeException e) {
               continue;
            }

            if (qty > 0) {
               out.add(a.tag());
            }
         }

         return out;
      } else {
         return out;
      }
   }
}
