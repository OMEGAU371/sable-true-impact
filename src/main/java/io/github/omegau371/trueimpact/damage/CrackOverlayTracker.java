package io.github.omegau371.trueimpact.damage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public final class CrackOverlayTracker {
   public static int PER_BLOCK_UPDATE_COOLDOWN_TICKS = 10;
   private static final int FAKE_BREAKER_BASE = -1073741824;
   private static final Map<BlockDamageAccumulator.AccKey, CrackOverlayTracker.CrackEntry> states = new HashMap<>();
   private static long totalCrackOverlayUpdates;
   private static int lastCrackProgress = -1;

   private CrackOverlayTracker() {
   }

   public static int ratioToProgress(DamageState state, double ratio) {
      if (state == DamageState.INTACT) {
         return -1;
      } else if (state == DamageState.CRITICAL) {
         return 9;
      } else if (ratio < 0.1) {
         return -1;
      } else if (ratio < 0.2) {
         return 0;
      } else if (ratio < 0.3) {
         return 1;
      } else if (ratio < 0.4) {
         return 2;
      } else if (ratio < 0.5) {
         return 3;
      } else if (ratio < 0.6) {
         return 4;
      } else if (ratio < 0.7) {
         return 5;
      } else if (ratio < 0.8) {
         return 6;
      } else if (ratio < 0.9) {
         return 7;
      } else {
         return ratio < 1.0 ? 8 : 9;
      }
   }

   public static int fakeBreakerIdFor(BlockDamageAccumulator.AccKey key) {
      return FAKE_BREAKER_BASE + (key.hashCode() & 1073741823);
   }

   public static int tryUpdate(BlockDamageAccumulator.AccKey key, DamageState state, double ratio, long serverTick) {
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) {
         return -1;
      } else {
         int newProgress = ratioToProgress(state, ratio);
         if (newProgress < 0) {
            return -1;
         } else {
            CrackOverlayTracker.CrackEntry entry = states.get(key);
            if (entry != null) {
               if (newProgress < entry.lastProgress) {
                  return -1;
               }

               if (entry.lastProgress == newProgress && serverTick - entry.lastTick < (long)PER_BLOCK_UPDATE_COOLDOWN_TICKS) {
                  return -1;
               }

               entry.lastProgress = newProgress;
               entry.lastTick = serverTick;
            } else {
               states.put(key, new CrackOverlayTracker.CrackEntry(newProgress, serverTick, fakeBreakerIdFor(key)));
            }

            totalCrackOverlayUpdates++;
            lastCrackProgress = newProgress;
            return newProgress;
         }
      }
   }

   public static int activeCrackOverlays() {
      return states.size();
   }

   public static long totalCrackOverlayUpdates() {
      return totalCrackOverlayUpdates;
   }

   public static int lastCrackProgress() {
      return lastCrackProgress;
   }

   public static int removeEntry(BlockDamageAccumulator.AccKey key) {
      CrackOverlayTracker.CrackEntry entry = states.remove(key);
      return entry != null ? entry.fakeBreakerId : Integer.MIN_VALUE;
   }

   public static List<CrackOverlayTracker.WorldClearAction> drainForClear() {
      List<CrackOverlayTracker.WorldClearAction> actions = new ArrayList<>(states.size());

      for (Entry<BlockDamageAccumulator.AccKey, CrackOverlayTracker.CrackEntry> e : states.entrySet()) {
         actions.add(new CrackOverlayTracker.WorldClearAction(e.getKey(), e.getValue().fakeBreakerId));
      }

      clear();
      return actions;
   }

   public static void clear() {
      states.clear();
      totalCrackOverlayUpdates = 0L;
      lastCrackProgress = -1;
   }

   private static final class CrackEntry {
      int lastProgress;
      long lastTick;
      final int fakeBreakerId;

      CrackEntry(int progress, long tick, int fakeBreakerId) {
         this.lastProgress = progress;
         this.lastTick = tick;
         this.fakeBreakerId = fakeBreakerId;
      }
   }

   public static record WorldClearAction(BlockDamageAccumulator.AccKey key, int fakeBreakerId) {
   }
}
