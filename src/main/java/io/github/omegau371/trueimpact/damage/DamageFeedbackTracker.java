package io.github.omegau371.trueimpact.damage;

import java.util.LinkedHashMap;

public final class DamageFeedbackTracker {
   private record Position(String level, long packed) {}
   private static final LinkedHashMap<Position, Long> lastFeedbackTick = new LinkedHashMap<>();
   private static int tickBudgetUsed;
   private static int lastTickFeedbackCount;
   private static long currentBudgetTick = -1L;

   private DamageFeedbackTracker() {
   }

   public static boolean shouldEmit(int posX, int posY, int posZ, DamageState state, long serverTick) {
      return shouldEmit("", posX, posY, posZ, state, serverTick);
   }

   public static boolean shouldEmit(String level, int posX, int posY, int posZ, DamageState state, long serverTick) {
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK) {
         return false;
      } else if (state != DamageState.CRACKED && state != DamageState.CRITICAL) {
         return false;
      } else {
         if (serverTick != currentBudgetTick) {
            // Ordered by last emission. Reclaim expired positions as the vehicle moves.
            if (serverTick < currentBudgetTick) lastFeedbackTick.clear();
            while (!lastFeedbackTick.isEmpty()
               && serverTick - lastFeedbackTick.firstEntry().getValue() >= ImpactRuntimeConfig.FEEDBACK_COOLDOWN_TICKS) {
               lastFeedbackTick.pollFirstEntry();
            }
            lastTickFeedbackCount = tickBudgetUsed;
            tickBudgetUsed = 0;
            currentBudgetTick = serverTick;
         }

         if (tickBudgetUsed >= ImpactRuntimeConfig.FEEDBACK_BUDGET_PER_TICK) {
            return false;
         } else {
            Position key = new Position(level, packPos(posX, posY, posZ));
            Long last = lastFeedbackTick.get(key);
            if (last != null && serverTick - last < (long)ImpactRuntimeConfig.FEEDBACK_COOLDOWN_TICKS) {
               return false;
            } else {
               lastFeedbackTick.putLast(key, serverTick);
               tickBudgetUsed++;
               return true;
            }
         }
      }
   }

   static int trackedPositions() {
      return lastFeedbackTick.size();
   }

   public static int lastTickFeedbackCount() {
      return lastTickFeedbackCount;
   }

   public static int currentTickFeedbackCount() {
      return tickBudgetUsed;
   }

   public static void clear() {
      lastFeedbackTick.clear();
      tickBudgetUsed = 0;
      lastTickFeedbackCount = 0;
      currentBudgetTick = -1L;
   }

   static long packPos(int x, int y, int z) {
      return (long)x & 67108863L | ((long)z & 67108863L) << 26 | ((long)y & 4095L) << 52;
   }
}
