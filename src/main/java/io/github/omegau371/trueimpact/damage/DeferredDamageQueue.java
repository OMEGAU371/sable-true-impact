package io.github.omegau371.trueimpact.damage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class DeferredDamageQueue {
   static final int MAX_PENDING = 64;
   private static final ArrayDeque<DeferredDamageEvent> pending = new ArrayDeque<>();
   private static long totalEnqueued;
   private static long totalFlushed;
   private static DeferredDamageEvent lastFlushed;
   private static long totalApplied;
   private static long totalSkipped;
   private static DeferredDamageQueue.ApplyRecord lastApplyRecord;
   private static final HashSet<String> seenThisTick = new HashSet<>();
   private static long lastEnqueueTick = -1L;

   private DeferredDamageQueue() {
   }

   public static boolean enqueue(DeferredDamageEvent event) {
      if (!Double.isFinite(event.kImpact())) {
         return false;
      } else {
         if (event.serverTick() != lastEnqueueTick) {
            seenThisTick.clear();
            lastEnqueueTick = event.serverTick();
         }

         String key = event.posX() + "," + event.posY() + "," + event.posZ() + "," + event.victimBlock();
         if (!seenThisTick.add(key)) {
            return false;
         } else if (pending.size() >= 64) {
            return false;
         } else {
            pending.add(event);
            totalEnqueued++;
            return true;
         }
      }
   }

   public static int flush() {
      int count = pending.size();
      if (count == 0) {
         return 0;
      } else {
         while (!pending.isEmpty()) {
            lastFlushed = pending.poll();
            totalFlushed++;
         }

         return count;
      }
   }

   public static List<DeferredDamageEvent> drainAll() {
      if (pending.isEmpty()) {
         return List.of();
      } else {
         List<DeferredDamageEvent> result = new ArrayList<>(pending);

         for (DeferredDamageEvent e : result) {
            lastFlushed = e;
            totalFlushed++;
         }

         pending.clear();
         return result;
      }
   }

   public static void recordApplyResult(DeferredDamageEvent event, ApplyOutcome outcome) {
      lastApplyRecord = new DeferredDamageQueue.ApplyRecord(event, outcome);
      if (outcome.wasApplied()) {
         totalApplied++;
      } else {
         totalSkipped++;
      }
   }

   public static DeferredDamageQueue.QueueStats stats() {
      return new DeferredDamageQueue.QueueStats(pending.size(), totalEnqueued, totalFlushed, totalApplied, totalSkipped, lastFlushed, lastApplyRecord);
   }

   public static void clear() {
      pending.clear();
      seenThisTick.clear();
      lastEnqueueTick = -1L;
      totalEnqueued = 0L;
      totalFlushed = 0L;
      lastFlushed = null;
      totalApplied = 0L;
      totalSkipped = 0L;
      lastApplyRecord = null;
   }

   public static record ApplyRecord(DeferredDamageEvent event, ApplyOutcome outcome) {
   }

   public static record QueueStats(
      int pending,
      long totalEnqueued,
      long totalFlushed,
      long totalApplied,
      long totalSkipped,
      DeferredDamageEvent lastFlushed,
      DeferredDamageQueue.ApplyRecord lastApplyRecord
   ) {
   }
}
