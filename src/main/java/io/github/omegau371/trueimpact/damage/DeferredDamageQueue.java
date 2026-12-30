package io.github.omegau371.trueimpact.damage;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class DeferredDamageQueue {
   static final int MAX_PENDING = 64;
   private record Source(String level, int body) {}
   private record Entry(DeferredDamageEvent hit, Source source) {}
   private static final ArrayList<Entry> pending = new ArrayList<>(MAX_PENDING);
   private static final HashMap<Source, Integer> counts = new HashMap<>();
   private static long totalEnqueued;
   private static long totalFlushed;
   private static DeferredDamageEvent lastFlushed;
   private static long totalApplied;
   private static long totalSkipped;
   private static DeferredDamageQueue.ApplyRecord lastApplyRecord;
   private record ContactKey(long tick, String level, int x, int y, int z, String block) {}
   private static final HashSet<ContactKey> seenThisTick = new HashSet<>();
   private DeferredDamageQueue() {}

   public static boolean enqueue(DeferredDamageEvent event) {
      return enqueue(event, -1);
   }

   /** Preserve at least one real terrain hit per striker under a flood of manifold points.
    * Replace only a surplus, never synthesize energy for a dropped point. */
   public static boolean enqueue(DeferredDamageEvent event, int bodyId) {
      if (!Double.isFinite(event.kImpact())) return false;
      ContactKey key = key(event);
      if (seenThisTick.contains(key)) return false;
      Source source = new Source(event.levelKey(), bodyId);
      int used = counts.getOrDefault(source, 0);
      if (pending.size() >= MAX_PENDING) {
         if (bodyId < 0) return false;
         int most = used + 1;
         Source donor = null;
         for (var item : counts.entrySet()) {
            if (item.getValue() > most) {
               most = item.getValue();
               donor = item.getKey();
            }
         }
         if (donor == null) return false;
         for (int i = pending.size() - 1; i >= 0; --i) {
            if (pending.get(i).source.equals(donor)) {
               seenThisTick.remove(key(pending.remove(i).hit));
               counts.put(donor, most - 1);
               break;
            }
         }
      }
      seenThisTick.add(key);
      counts.put(source, used + 1);
      pending.add(new Entry(event, source));
      totalEnqueued++;
      return true;
   }

   private static ContactKey key(DeferredDamageEvent e) {
      return new ContactKey(e.serverTick(), e.levelKey(), e.posX(), e.posY(), e.posZ(), e.victimBlock());
   }

   /**
    * When a point rounds into a hole, match only a measured terrain cell sharing the
    * same edge. This queue still contains the current tick's hits during body damage.
    * A point 0.1 block inside the face excludes the next layer and the opposite face.
    */
   public static DeferredDamageEvent contactAtSeam(DeferredSublevelDamageEvent body) {
      double x = body.visX() + 0.1 * body.impactDirX();
      double y = body.visY() + 0.1 * body.impactDirY();
      double z = body.visZ() + 0.1 * body.impactDirZ();
      DeferredDamageEvent best = null;
      for (Entry entry : pending) {
         var hit = entry.hit();
         if (entry.source().body() != body.sublevelRuntimeId() || hit.serverTick() != body.serverTick()
            || !hit.levelKey().equals(body.levelKey())) continue;
         if (Math.abs(hit.posX() + .5 - x) <= .501 && Math.abs(hit.posY() + .5 - y) <= .501
            && Math.abs(hit.posZ() + .5 - z) <= .501 && (best == null || hit.kImpact() > best.kImpact())) {
            best = hit;
         }
      }
      return best;
   }

   public static int flush() {
      int count = pending.size();
      if (count > 0) {
         lastFlushed = pending.getLast().hit;
         totalFlushed += count;
         pending.clear();
         counts.clear();
         seenThisTick.clear();
      }
      return count;
   }

   public static List<DeferredDamageEvent> drainAll() {
      if (pending.isEmpty()) return List.of();
      List<DeferredDamageEvent> result = new ArrayList<>(pending.size());
      for (Entry entry : pending) result.add(entry.hit);
      flush();
      return result;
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
      counts.clear();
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
