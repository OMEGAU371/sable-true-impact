package io.github.omegau371.trueimpact.damage;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

public final class BlockDamageAccumulator {
   private static final Map<BlockDamageAccumulator.AccKey, BlockDamageAccumulator.Entry> entries = new LinkedHashMap<>();
   private static BlockDamageAccumulator.Snapshot lastUpdatedSnapshot;

   private BlockDamageAccumulator() {
   }

   public static BlockDamageAccumulator.Snapshot accumulate(DeferredDamageEvent event) {
      return accumulate(event, event.victimBlock(), key -> {});
   }

   /** A cover can change material while the block ID and position stay the same. */
   public static Snapshot accumulate(DeferredDamageEvent event, String materialId, Consumer<AccKey> onMaterialChange) {
      return accumulate(event, materialId, onMaterialChange, event.serverTick());
   }

   public static Snapshot accumulate(DeferredDamageEvent event, String materialId, Consumer<AccKey> onMaterialChange, long gameTick) {
      double rawImpact = event.kImpact();
      double effectiveJ = Math.min(rawImpact, event.threshold());
      BlockDamageAccumulator.AccKey key = new BlockDamageAccumulator.AccKey(event.levelKey(), event.posX(), event.posY(), event.posZ(), event.victimBlock());
      Entry entry = entries.get(key);
      if (entry != null && !java.util.Objects.equals(entry.materialId, materialId)) {
         removeEntry(key);
         onMaterialChange.accept(key);
         entry = null;
      }
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) {
         removeEntry(key);
         BlockDamageAccumulator.Snapshot oneShot = new BlockDamageAccumulator.Snapshot(
            key,
            event.materialClass(),
            effectiveJ,
            event.threshold(),
            rawImpact,
            effectiveJ,
            gameTick,
            1,
            DamageState.of(effectiveJ / event.threshold())
         );
         lastUpdatedSnapshot = oneShot;
         return oneShot;
      } else if (effectiveJ < ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR * event.threshold()) {
         return entry != null ? entry.toSnapshot(key) : null;
      } else {
         if (entry == null) {
            entry = new BlockDamageAccumulator.Entry(materialId, event.materialClass(), event.threshold(), rawImpact, effectiveJ, gameTick);
            entries.put(key, entry);
         } else {
            entry.decayTo(gameTick, ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS);
            entry.addImpact(rawImpact, effectiveJ, gameTick);
         }

         lastUpdatedSnapshot = entry.toSnapshot(key);
         if (DamageChanges.Hook.listener != null) DamageChanges.Hook.listener.world(lastUpdatedSnapshot, materialId);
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
      if (DamageChanges.Hook.listener != null) DamageChanges.Hook.listener.removeWorld(key);
      detach(key);
   }

   /** The section owns this record while the chunk is unloaded. */
   public static void detach(AccKey key) {
      entries.remove(key);
      if (lastUpdatedSnapshot != null && lastUpdatedSnapshot.key().equals(key)) {
         lastUpdatedSnapshot = null;
      }
   }

   public static void restore(AccKey key, String material, MaterialThresholdProfile.MaterialClass type,
                              double energy, double threshold, double raw, double effective, long now, int hits) {
      Entry e = new Entry(material, type, threshold, raw, effective, now);
      e.accumulatedEffectiveDamageJ = energy;
      e.damageState = DamageState.of(energy / threshold);
      e.hitCount = hits;
      entries.put(key, e);
   }

   public static void clear() {
      if (DamageChanges.Hook.listener != null) DamageChanges.Hook.listener.clear(false);
      entries.clear();
      lastUpdatedSnapshot = null;
   }

   public static record AccKey(String levelKey, int posX, int posY, int posZ, String victimBlock) {
   }

   private static final class Entry {
      final String materialId;
      final MaterialThresholdProfile.MaterialClass materialClass;
      final double thresholdJ;
      double accumulatedEffectiveDamageJ;
      double lastRawImpactJ;
      double lastEffectiveDamageJ;
      long lastUpdatedTick;
      int hitCount;
      DamageState damageState;

      Entry(String materialId, MaterialThresholdProfile.MaterialClass mc, double threshold, double rawImpact, double effectiveDamage, long tick) {
         this.materialId = materialId;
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
