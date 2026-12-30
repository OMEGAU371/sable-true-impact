package io.github.omegau371.trueimpact.damage;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class DeferredContraptionDamageQueue {
   private static final Queue<DeferredContraptionDamageEvent> QUEUE = new ConcurrentLinkedQueue<>();

   private DeferredContraptionDamageQueue() {
   }

   public static void enqueue(DeferredContraptionDamageEvent event) {
      QUEUE.add(event);
   }

   public static List<DeferredContraptionDamageEvent> drainAll() {
      if (QUEUE.isEmpty()) return List.of();
      List<DeferredContraptionDamageEvent> result = new ArrayList<>();

      DeferredContraptionDamageEvent e;
      while ((e = QUEUE.poll()) != null) {
         result.add(e);
      }

      return result;
   }

   public static void clear() {
      QUEUE.clear();
   }
}
