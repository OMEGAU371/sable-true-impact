package io.github.omegau371.trueimpact.damage;

import java.util.HashMap;
import java.util.Map;

public final class SublevelDamageAccumulator {
   private static final int SUBLEVEL_BREAKER_BASE = Integer.MIN_VALUE;
   private static final Map<SublevelDamageAccumulator.AccKey, SublevelDamageAccumulator.Entry> entries = new HashMap<>();

   private SublevelDamageAccumulator() {
   }

   public static int monotonicProgress(SublevelDamageAccumulator.AccKey key, int progress) {
      SublevelDamageAccumulator.Entry e = entries.get(key);
      if (e == null) {
         return progress;
      } else {
         if (progress > e.maxProgressShown) {
            e.maxProgressShown = progress;
         }

         return e.maxProgressShown;
      }
   }

   public static SublevelDamageAccumulator.Snapshot accumulate(
      int runtimeId, int localX, int localY, int localZ, MaterialThresholdProfile.MaterialClass mc, double kImpact, double breakThresholdJ
   ) {
      double effectiveJ = Math.min(kImpact, breakThresholdJ);
      SublevelDamageAccumulator.AccKey key = new SublevelDamageAccumulator.AccKey(runtimeId, localX, localY, localZ, mc);
      SublevelDamageAccumulator.Entry e = entries.get(key);
      if (e == null) {
         e = new SublevelDamageAccumulator.Entry(mc, breakThresholdJ, effectiveJ, mc.name());
         entries.put(key, e);
      } else {
         e.addHit(effectiveJ);
      }

      return e.toSnapshot(key);
   }

   public static SublevelDamageAccumulator.Snapshot accumulate(
      int runtimeId,
      int localX,
      int localY,
      int localZ,
      MaterialThresholdProfile.MaterialClass mc,
      double kImpact,
      double breakThresholdJ,
      long serverTick,
      String blockId
   ) {
      SublevelDamageAccumulator.AccKey key = new SublevelDamageAccumulator.AccKey(runtimeId, localX, localY, localZ, mc);
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) {
         entries.remove(key);
         double effectiveJ = Math.min(kImpact, breakThresholdJ);
         return new SublevelDamageAccumulator.Snapshot(key, mc, effectiveJ, breakThresholdJ, 1, DamageState.of(effectiveJ / breakThresholdJ));
      } else {
         SublevelDamageAccumulator.Entry e = entries.get(key);
         if (e != null && !e.blockId.equals(blockId)) {
            entries.remove(key);
            e = null;
         }

         if (e != null) {
            e.decayTo(serverTick, ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS);
         }

         double elasticFloorJ = ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR * breakThresholdJ;
         if (kImpact < elasticFloorJ) {
            return e != null ? e.toSnapshot(key) : new SublevelDamageAccumulator.Snapshot(key, mc, 0.0, breakThresholdJ, 0, DamageState.INTACT);
         } else {
            double effectiveJ = Math.min(kImpact, breakThresholdJ);
            if (e == null) {
               e = new SublevelDamageAccumulator.Entry(mc, breakThresholdJ, effectiveJ, blockId);
               entries.put(key, e);
            } else {
               e.addHit(effectiveJ);
            }

            e.lastHitTick = serverTick;
            return e.toSnapshot(key);
         }
      }
   }

   public static SublevelDamageAccumulator.Snapshot accumulate(
      int runtimeId, int localX, int localY, int localZ, MaterialThresholdProfile.MaterialClass mc, double kImpact, double breakThresholdJ, long serverTick
   ) {
      return accumulate(runtimeId, localX, localY, localZ, mc, kImpact, breakThresholdJ, serverTick, mc.name());
   }

   public static SublevelDamageAccumulator.Snapshot accumulate(
      int runtimeId, int localX, int localY, int localZ, MaterialThresholdProfile.MaterialClass mc, double kImpact
   ) {
      double breakThresholdJ = MaterialThresholdProfile.threshold(mc) * MaterialThresholdProfile.breakMultiplier(mc);
      return accumulate(runtimeId, localX, localY, localZ, mc, kImpact, breakThresholdJ);
   }

   public static int fakeBreakerIdFor(SublevelDamageAccumulator.AccKey key) {
      return Integer.MIN_VALUE + (key.hashCode() & 536870911);
   }

   public static SublevelDamageAccumulator.Snapshot getSnapshot(int runtimeId, int localX, int localY, int localZ, MaterialThresholdProfile.MaterialClass mc) {
      SublevelDamageAccumulator.AccKey key = new SublevelDamageAccumulator.AccKey(runtimeId, localX, localY, localZ, mc);
      SublevelDamageAccumulator.Entry e = entries.get(key);
      return e != null ? e.toSnapshot(key) : null;
   }

   public static void removeEntry(SublevelDamageAccumulator.AccKey key) {
      entries.remove(key);
   }

   public static void clearForRuntimeId(int runtimeId) {
      entries.keySet().removeIf(k -> k.runtimeId() == runtimeId);
   }

   public static void clear() {
      entries.clear();
   }

   public static record AccKey(int runtimeId, int localX, int localY, int localZ, MaterialThresholdProfile.MaterialClass materialClass) {
   }

   private static final class Entry {
      final MaterialThresholdProfile.MaterialClass materialClass;
      final double breakThresholdJ;
      final String blockId;
      double accumulatedJ;
      int hitCount;
      DamageState damageState;
      long lastHitTick;
      int maxProgressShown = -1;

      Entry(MaterialThresholdProfile.MaterialClass mc, double breakThresholdJ, double firstEffective, String blockId) {
         this.materialClass = mc;
         this.breakThresholdJ = breakThresholdJ;
         this.blockId = blockId;
         this.accumulatedJ = firstEffective;
         this.hitCount = 1;
         this.damageState = DamageState.of(firstEffective / breakThresholdJ);
         this.lastHitTick = Long.MIN_VALUE;
      }

      void addHit(double effectiveJ) {
         this.accumulatedJ += effectiveJ;
         this.hitCount++;
         this.damageState = DamageState.of(this.accumulatedJ / this.breakThresholdJ);
      }

      void decayTo(long nowTick, int halfLifeTicks) {
         if (halfLifeTicks > 0 && this.lastHitTick != Long.MIN_VALUE && nowTick > this.lastHitTick) {
            this.accumulatedJ = this.accumulatedJ * Math.pow(0.5, (double)(nowTick - this.lastHitTick) / (double)halfLifeTicks);
            this.damageState = DamageState.of(this.accumulatedJ / this.breakThresholdJ);
         }
      }

      SublevelDamageAccumulator.Snapshot toSnapshot(SublevelDamageAccumulator.AccKey key) {
         return new SublevelDamageAccumulator.Snapshot(key, this.materialClass, this.accumulatedJ, this.breakThresholdJ, this.hitCount, this.damageState);
      }
   }

   public static record Snapshot(
      SublevelDamageAccumulator.AccKey key,
      MaterialThresholdProfile.MaterialClass materialClass,
      double accumulatedJ,
      double breakThresholdJ,
      int hitCount,
      DamageState damageState
   ) {
      public double ratio() {
         return this.breakThresholdJ > 0.0 ? this.accumulatedJ / this.breakThresholdJ : Double.NaN;
      }
   }
}
