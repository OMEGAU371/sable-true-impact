package io.github.omegau371.trueimpact.damage;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntConsumer;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;

public final class SublevelDamageAccumulator {
   // Existing callers without a level key refer to overworld structures only.
   private static final String OVERWORLD = "minecraft:overworld";
   private static final MaterialClass[] MATERIALS = MaterialClass.values();
   private static final Map<AccKey, Entry> entries = new HashMap<>();

   private SublevelDamageAccumulator() {
   }

   public static int monotonicProgress(AccKey key, int progress) {
      Entry e = entries.get(key);
      if (e == null) {
         return progress;
      } else {
         if (progress > e.maxProgressShown) {
            e.maxProgressShown = progress;
         }

         return e.maxProgressShown;
      }
   }

   public static Snapshot accumulate(int id, int x, int y, int z, MaterialClass mc, double kImpact, double breakThresholdJ) {
      return accumulate(OVERWORLD, id, x, y, z, mc, kImpact, breakThresholdJ);
   }

   public static Snapshot accumulate(String levelKey, int id, int x, int y, int z, MaterialClass mc, double kImpact, double breakThresholdJ) {
      double effectiveJ = Math.min(kImpact, breakThresholdJ);
      AccKey key = new AccKey(levelKey, id, x, y, z, mc);
      Entry e = entries.get(key);
      if (e == null) {
         e = new Entry(mc, breakThresholdJ, effectiveJ, mc.name());
         entries.put(key, e);
      } else {
         e.addHit(effectiveJ);
      }
      return e.toSnapshot(key);
   }

   public static Snapshot accumulate(
      int id, int x, int y, int z, MaterialClass mc, double kImpact, double breakThresholdJ, long serverTick, String blockId
   ) {
      return accumulate(OVERWORLD, id, x, y, z, mc, kImpact, breakThresholdJ, serverTick, blockId);
   }

   public static Snapshot accumulate(
      String levelKey, int id, int x, int y, int z, MaterialClass mc, double kImpact, double breakThresholdJ, long serverTick, String blockId
   ) {
      AccKey key = new AccKey(levelKey, id, x, y, z, mc);
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) {
         entries.remove(key);
         double effectiveJ = Math.min(kImpact, breakThresholdJ);
         return new Snapshot(key, mc, effectiveJ, breakThresholdJ, 1, DamageState.of(effectiveJ / breakThresholdJ));
      } else {
         Entry e = entries.get(key);
         if (e != null && !Objects.equals(e.blockId, blockId)) {
            entries.remove(key);
            e = null;
         }

         if (e != null) {
            e.decayTo(serverTick, ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS);
         }

         double elasticFloorJ = ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR * breakThresholdJ;
         if (kImpact < elasticFloorJ) {
            return e != null ? e.toSnapshot(key) : new Snapshot(key, mc, 0.0, breakThresholdJ, 0, DamageState.INTACT);
         } else {
            double effectiveJ = Math.min(kImpact, breakThresholdJ);
            if (e == null) {
               e = new Entry(mc, breakThresholdJ, effectiveJ, blockId);
               entries.put(key, e);
            } else {
               e.addHit(effectiveJ);
            }

            e.lastHitTick = serverTick;
            return e.toSnapshot(key);
         }
      }
   }

   public static Snapshot accumulate(int id, int x, int y, int z, MaterialClass mc, double kImpact, double breakThresholdJ, long serverTick) {
      return accumulate(OVERWORLD, id, x, y, z, mc, kImpact, breakThresholdJ, serverTick);
   }

   public static Snapshot accumulate(
      String levelKey, int id, int x, int y, int z, MaterialClass mc, double kImpact, double breakThresholdJ, long serverTick
   ) {
      return accumulate(levelKey, id, x, y, z, mc, kImpact, breakThresholdJ, serverTick, mc.name());
   }

   public static Snapshot accumulate(int id, int x, int y, int z, MaterialClass mc, double kImpact) {
      return accumulate(OVERWORLD, id, x, y, z, mc, kImpact);
   }

   public static Snapshot accumulate(String levelKey, int id, int x, int y, int z, MaterialClass mc, double kImpact) {
      double breakThresholdJ = MaterialThresholdProfile.threshold(mc) * MaterialThresholdProfile.breakMultiplier(mc);
      return accumulate(levelKey, id, x, y, z, mc, kImpact, breakThresholdJ);
   }

   public static int fakeBreakerIdFor(AccKey key) {
      return Integer.MIN_VALUE + (key.hashCode() & 536870911);
   }

   public static Snapshot getSnapshot(int id, int x, int y, int z, MaterialClass mc) {
      return getSnapshot(OVERWORLD, id, x, y, z, mc);
   }

   public static Snapshot getSnapshot(String levelKey, int id, int x, int y, int z, MaterialClass mc) {
      AccKey key = new AccKey(levelKey, id, x, y, z, mc);
      Entry e = entries.get(key);
      return e != null ? e.toSnapshot(key) : null;
   }

   public static void resetChangedCover(int id, int x, int y, int z, String identity, IntConsumer clearOverlay) {
      resetChangedCover(OVERWORLD, id, x, y, z, identity, clearOverlay);
   }

   /** A changed cover may have a different material class. Null means the block was removed. */
   public static void resetChangedCover(String levelKey, int id, int x, int y, int z, String identity, IntConsumer clearOverlay) {
      if (entries.isEmpty()) return;
      for (MaterialClass material : MATERIALS) {
         AccKey key = new AccKey(levelKey, id, x, y, z, material);
         Entry previous = entries.get(key);
         if (previous != null && (identity == null || !identity.equals(previous.blockId))) {
            entries.remove(key);
            clearOverlay.accept(fakeBreakerIdFor(key));
         }
      }
   }

   public static void removeEntry(AccKey key) {
      entries.remove(key);
   }

   public static void clearForRuntimeId(int runtimeId) {
      clearForRuntimeId(OVERWORLD, runtimeId);
   }

   public static void clearForRuntimeId(String levelKey, int runtimeId) {
      entries.keySet().removeIf(k -> k.runtimeId() == runtimeId && k.levelKey().equals(levelKey));
   }

   public static void clear() {
      entries.clear();
   }

   public record AccKey(String levelKey, int runtimeId, int localX, int localY, int localZ, MaterialClass materialClass) {
      public AccKey {
         Objects.requireNonNull(levelKey, "levelKey");
      }

      public AccKey(int runtimeId, int localX, int localY, int localZ, MaterialClass materialClass) {
         this(OVERWORLD, runtimeId, localX, localY, localZ, materialClass);
      }
   }

   private static final class Entry {
      final MaterialClass materialClass;
      final double breakThresholdJ;
      final String blockId;
      double accumulatedJ;
      int hitCount;
      DamageState damageState;
      long lastHitTick;
      int maxProgressShown = -1;

      Entry(MaterialClass mc, double breakThresholdJ, double firstEffective, String blockId) {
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

      Snapshot toSnapshot(AccKey key) {
         return new Snapshot(key, this.materialClass, this.accumulatedJ, this.breakThresholdJ, this.hitCount, this.damageState);
      }
   }

   public static record Snapshot(
      AccKey key,
      MaterialClass materialClass,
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
