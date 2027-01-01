package io.github.omegau371.trueimpact.damage;

import java.util.LinkedHashMap;

public final class DamageFeedbackTracker {
   private record Position(String level, long packed) {}
   private static final LinkedHashMap<Position, Long> lastFeedbackTick = new LinkedHashMap<>();
   // Light contact dust observes both cooldowns but must never suppress an actual crack.
   private static final LinkedHashMap<Position, Long> lastDustTick = new LinkedHashMap<>();
   private static int tickBudgetUsed;
   private static int lastTickFeedbackCount;
   private static long currentBudgetTick = -1L;

   private DamageFeedbackTracker() {
   }

   public static boolean shouldEmit(int posX, int posY, int posZ, DamageState state, long serverTick) {
      return shouldEmit("", posX, posY, posZ, state, serverTick);
   }

   public static boolean shouldEmit(String level, int posX, int posY, int posZ, DamageState state, long serverTick) {
      return (state == DamageState.CRACKED || state == DamageState.CRITICAL)
         && reserve(level, posX, posY, posZ, serverTick, false);
   }

   /** Called only after all regular feedback has been offered for the tick. */
   public static boolean shouldEmitDust(DeferredDamageEvent hit, long serverTick) {
      float energy = (float)hit.kImpact();
      return energy > 0 && Float.isFinite(energy)
         && reserve(hit.levelKey(), hit.posX(), hit.posY(), hit.posZ(), serverTick, true);
   }

   public static int remainingBudget(long tick) {
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK) return 0;
      return Math.max(0, ImpactRuntimeConfig.FEEDBACK_BUDGET_PER_TICK - (currentBudgetTick == tick ? tickBudgetUsed : 0));
   }

   private static boolean reserve(String level, int x, int y, int z, long tick, boolean dust) {
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK) return false;
      if (tick != currentBudgetTick) {
         expire(lastFeedbackTick, tick);
         expire(lastDustTick, tick);
         lastTickFeedbackCount = tickBudgetUsed;
         tickBudgetUsed = 0;
         currentBudgetTick = tick;
      }
      if (tickBudgetUsed >= ImpactRuntimeConfig.FEEDBACK_BUDGET_PER_TICK) return false;
      Position key = new Position(level, packPos(x, y, z));
      Long last = lastFeedbackTick.get(key);
      if (last != null && tick - last < ImpactRuntimeConfig.FEEDBACK_COOLDOWN_TICKS) return false;
      if (dust) {
         Long previous = lastDustTick.get(key);
         if (previous != null && tick - previous < ImpactRuntimeConfig.FEEDBACK_COOLDOWN_TICKS) return false;
         lastDustTick.putLast(key, tick);
      } else {
         lastDustTick.remove(key);
         lastFeedbackTick.putLast(key, tick);
      }
      tickBudgetUsed++;
      return true;
   }

   private static void expire(LinkedHashMap<Position, Long> positions, long tick) {
      if (tick < currentBudgetTick) positions.clear();
      while (!positions.isEmpty() && tick - positions.firstEntry().getValue() >= ImpactRuntimeConfig.FEEDBACK_COOLDOWN_TICKS) {
         positions.pollFirstEntry();
      }
   }

   static int trackedPositions() {
      return lastFeedbackTick.size() + lastDustTick.size();
   }

   public static int lastTickFeedbackCount() {
      return lastTickFeedbackCount;
   }

   public static int currentTickFeedbackCount() {
      return tickBudgetUsed;
   }

   public static void clear() {
      lastFeedbackTick.clear();
      lastDustTick.clear();
      tickBudgetUsed = 0;
      lastTickFeedbackCount = 0;
      currentBudgetTick = -1L;
   }

   static long packPos(int x, int y, int z) {
      return (long)x & 67108863L | ((long)z & 67108863L) << 26 | ((long)y & 4095L) << 52;
   }
}
