package io.github.omegau371.trueimpact.damage;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class DeferredWorldContactQueue {
   private static final Queue<DeferredWorldContactEvent> QUEUE = new ConcurrentLinkedQueue<>();

   private DeferredWorldContactQueue() {
   }

   public static void enqueue(DeferredWorldContactEvent event) {
      QUEUE.add(event);
   }

   public static List<DeferredWorldContactEvent> drainAll() {
      if (QUEUE.isEmpty()) return List.of();
      List<DeferredWorldContactEvent> result = new ArrayList<>();

      DeferredWorldContactEvent e;
      while ((e = QUEUE.poll()) != null) {
         result.add(e);
      }

      return result;
   }

   public static void clear() {
      QUEUE.clear();
   }
}
