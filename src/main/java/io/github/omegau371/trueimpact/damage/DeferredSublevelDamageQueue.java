package io.github.omegau371.trueimpact.damage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public final class DeferredSublevelDamageQueue {
   static final int MAX_PENDING = 32;
   private static final LinkedHashMap<Integer, DeferredSublevelDamageEvent> pendingByRuntimeId = new LinkedHashMap<>();
   private static long lastEnqueueTick = -1L;
   private static long totalEnqueued;
   private static long totalFlushed;

   private DeferredSublevelDamageQueue() {
   }

   public static boolean enqueue(DeferredSublevelDamageEvent event) {
      if (!Double.isFinite(event.kImpact())) {
         return false;
      } else {
         if (event.serverTick() != lastEnqueueTick) {
            pendingByRuntimeId.clear();
            lastEnqueueTick = event.serverTick();
         }

         int id = event.sublevelRuntimeId();
         DeferredSublevelDamageEvent existing = pendingByRuntimeId.get(id);
         if (existing != null) {
            if (event.kImpact() > existing.kImpact()) {
               pendingByRuntimeId.put(Integer.valueOf(id), event);
            }

            return false;
         } else if (pendingByRuntimeId.size() >= 32) {
            return false;
         } else {
            pendingByRuntimeId.put(Integer.valueOf(id), event);
            totalEnqueued++;
            return true;
         }
      }
   }

   public static List<DeferredSublevelDamageEvent> drainAll() {
      if (pendingByRuntimeId.isEmpty()) {
         return List.of();
      } else {
         List<DeferredSublevelDamageEvent> result = new ArrayList<>(pendingByRuntimeId.values());
         totalFlushed = totalFlushed + (long)result.size();
         pendingByRuntimeId.clear();
         return result;
      }
   }

   public static void clear() {
      pendingByRuntimeId.clear();
      lastEnqueueTick = -1L;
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
      return pendingByRuntimeId.size();
   }
}
