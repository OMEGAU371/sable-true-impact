package io.github.omegau371.trueimpact.damage;

import java.util.LinkedHashMap;
import java.util.Map;

public final class BlockDamageAccumulator {
   private static final Map<BlockDamageAccumulator.AccKey, BlockDamageAccumulator.Entry> entries = new LinkedHashMap<>();
   private static BlockDamageAccumulator.Snapshot lastUpdatedSnapshot;

   private BlockDamageAccumulator() {
   }

   public static BlockDamageAccumulator.Snapshot accumulate(DeferredDamageEvent event) {
      double rawImpact = event.kImpact();
      double effectiveJ = Math.min(rawImpact, event.threshold());
      BlockDamageAccumulator.AccKey key = new BlockDamageAccumulator.AccKey(event.levelKey(), event.posX(), event.posY(), event.posZ(), event.victimBlock());
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) {
         entries.remove(key);
         BlockDamageAccumulator.Snapshot oneShot = new BlockDamageAccumulator.Snapshot(
            key,
            event.materialClass(),
            effectiveJ,
            event.threshold(),
            rawImpact,
            effectiveJ,
            event.serverTick(),
            1,
            DamageState.of(effectiveJ / event.threshold())
         );
         lastUpdatedSnapshot = oneShot;
         return oneShot;
      } else if (effectiveJ < ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR * event.threshold()) {
         BlockDamageAccumulator.Entry existing = entries.get(key);
         return existing != null ? existing.toSnapshot(key) : null;
      } else {
         BlockDamageAccumulator.Entry entry = entries.get(key);
         if (entry == null) {
            entry = new BlockDamageAccumulator.Entry(event.materialClass(), event.threshold(), rawImpact, effectiveJ, event.serverTick());
            entries.put(key, entry);
         } else {
            entry.decayTo(event.serverTick(), ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS);
            entry.addImpact(rawImpact, effectiveJ, event.serverTick());
         }

         lastUpdatedSnapshot = entry.toSnapshot(key);
         return lastUpdatedSnapshot;
      }
   }

   public static BlockDamageAccumulator.Snapshot getSnapshot(String levelKey, int x, int y, int z, String victimBlock) {
      BlockDamageAccumulator.AccKey key = new BlockDamageAccumulator.AccKey(levelKey, x, y, z, victimBlock);
      BlockDamageAccumulator.Entry entry = entries.get(key);
      return entry != null ? entry.toSnapshot(key) : null;
   }

   public static BlockDamageAccumulator.Snapshot lastUpdatedSnapshot() {
      return lastUpdatedSnapshot;
   }

   public static int entryCount() {
      return entries.size();
   }

   public static void removeEntry(BlockDamageAccumulator.AccKey key) {
      entries.remove(key);
      if (lastUpdatedSnapshot != null && lastUpdatedSnapshot.key().equals(key)) {
         lastUpdatedSnapshot = null;
      }
   }

   public static void clear() {
      entries.clear();
      lastUpdatedSnapshot = null;
   }

   public static record AccKey(String levelKey, int posX, int posY, int posZ, String victimBlock) {
   }

   private static final class Entry {
      final MaterialThresholdProfile.MaterialClass materialClass;
      final double thresholdJ;
      double accumulatedEffectiveDamageJ;
      double lastRawImpactJ;
      double lastEffectiveDamageJ;
      long lastUpdatedTick;
      int hitCount;
      DamageState damageState;

      Entry(MaterialThresholdProfile.MaterialClass mc, double threshold, double rawImpact, double effectiveDamage, long tick) {
         this.materialClass = mc;
         this.thresholdJ = threshold;
         this.accumulatedEffectiveDamageJ = effectiveDamage;
         this.lastRawImpactJ = rawImpact;
         this.lastEffectiveDamageJ = effectiveDamage;
         this.lastUpdatedTick = tick;
         this.hitCount = 1;
         this.damageState = DamageState.of(effectiveDamage / threshold);
      }

      void addImpact(double rawImpact, double effectiveDamage, long tick) {
         this.accumulatedEffectiveDamageJ += effectiveDamage;
         this.lastRawImpactJ = rawImpact;
         this.lastEffectiveDamageJ = effectiveDamage;
         this.lastUpdatedTick = tick;
         this.hitCount++;
         this.damageState = DamageState.of(this.accumulatedEffectiveDamageJ / this.thresholdJ);
      }

      void decayTo(long nowTick, int halfLifeTicks) {
         if (halfLifeTicks > 0) {
            long dt = nowTick - this.lastUpdatedTick;
            if (dt > 0L) {
               this.accumulatedEffectiveDamageJ = this.accumulatedEffectiveDamageJ * Math.pow(0.5, (double)dt / (double)halfLifeTicks);
               this.damageState = DamageState.of(this.accumulatedEffectiveDamageJ / this.thresholdJ);
            }
         }
      }

      BlockDamageAccumulator.Snapshot toSnapshot(BlockDamageAccumulator.AccKey key) {
         return new BlockDamageAccumulator.Snapshot(
            key,
            this.materialClass,
            this.accumulatedEffectiveDamageJ,
            this.thresholdJ,
            this.lastRawImpactJ,
            this.lastEffectiveDamageJ,
            this.lastUpdatedTick,
            this.hitCount,
            this.damageState
         );
      }
   }

   public static record Snapshot(
      BlockDamageAccumulator.AccKey key,
      MaterialThresholdProfile.MaterialClass materialClass,
      double accumulatedEffectiveDamageJ,
      double thresholdJ,
      double lastRawImpactJ,
      double lastEffectiveDamageJ,
      long lastUpdatedTick,
      int hitCount,
      DamageState damageState
   ) {
      public double ratio() {
         return this.thresholdJ > 0.0 ? this.accumulatedEffectiveDamageJ / this.thresholdJ : Double.NaN;
      }
   }
}
