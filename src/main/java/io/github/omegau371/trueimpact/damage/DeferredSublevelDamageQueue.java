package io.github.omegau371.trueimpact.damage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class DeferredSublevelDamageQueue {
   public static final int MAX_PENDING = 64;
   private record BodyKey(String levelKey, int runtimeId) {}

   private static final LinkedHashMap<BodyKey, DeferredSublevelDamageEvent> pending = new LinkedHashMap<>();
   private static final Map<String, Long> lastTickByLevel = new HashMap<>();
   private static long totalEnqueued;
   private static long totalFlushed;

   private DeferredSublevelDamageQueue() {
   }

   public static boolean enqueue(DeferredSublevelDamageEvent event) {
      if (!Double.isFinite(event.kImpact())) return false;

      // Sublevel IDs and game times are level-local. One level advancing must not
      // discard another level's contacts before the server-wide post-tick drain.
      String level = event.levelKey();
      Long previousTick = lastTickByLevel.get(level);
      if (previousTick != null && previousTick != event.serverTick()) {
         pending.keySet().removeIf(key -> Objects.equals(key.levelKey(), level));
      }

      BodyKey key = new BodyKey(level, event.sublevelRuntimeId());
      DeferredSublevelDamageEvent existing = pending.get(key);
      if (existing != null) {
         if (event.kImpact() > existing.kImpact()) pending.put(key, event);
         return false;
      }
      if (pending.size() >= MAX_PENDING) return false;

      pending.put(key, event);
      lastTickByLevel.put(level, event.serverTick());
      totalEnqueued++;
      return true;
   }

   public static List<DeferredSublevelDamageEvent> drainAll() {
      if (pending.isEmpty()) return List.of();
      List<DeferredSublevelDamageEvent> result = new ArrayList<>(pending.values());
      totalFlushed += result.size();
      pending.clear();
      lastTickByLevel.clear();
      return result;
   }

   public static void clear() {
      pending.clear();
      lastTickByLevel.clear();
      totalEnqueued = 0L;
      totalFlushed = 0L;
   }

   public static long totalEnqueued() {
      return totalEnqueued;
   }

   public static long totalFlushed() {
      return totalFlushed;
   }

   public static int pendingCount() {
      return pending.size();
   }
}
