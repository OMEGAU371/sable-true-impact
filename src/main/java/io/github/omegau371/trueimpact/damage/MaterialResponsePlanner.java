package io.github.omegau371.trueimpact.damage;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class MaterialResponsePlanner {
   private static final Set<BlockDamageAccumulator.AccKey> debrisDroppedKeys = new HashSet<>();
   private static final Set<BlockDamageAccumulator.AccKey> breakScheduledKeys = new HashSet<>();
   private static long totalResponsesPlanned;
   private static long totalDebrisDropped;
   private static long totalFutureBreakEligible;
   private static long totalBlocksBroken;
   private static MaterialResponseType lastResponseType = MaterialResponseType.NONE;

   private MaterialResponsePlanner() {
   }

   public static boolean markBreakScheduled(BlockDamageAccumulator.AccKey key) {
      boolean first = breakScheduledKeys.add(key);
      if (first) {
         totalBlocksBroken++;
      }

      return first;
   }

   /** A replacement block or cover at this position starts a new damage cycle. */
   public static void forget(BlockDamageAccumulator.AccKey key) {
      breakScheduledKeys.remove(key);
      debrisDroppedKeys.remove(key);
   }

   public static boolean hasBreakScheduled(BlockDamageAccumulator.AccKey key) {
      return breakScheduledKeys.contains(key);
   }

   public static boolean markDebrisDropped(BlockDamageAccumulator.AccKey key) {
      boolean first = debrisDroppedKeys.add(key);
      if (first) {
         totalDebrisDropped++;
      }

      return first;
   }

   public static boolean hasDroppedDebris(BlockDamageAccumulator.AccKey key) {
      return debrisDroppedKeys.contains(key);
   }

   public static void recordExecuted(MaterialResponsePlan plan) {
      if (plan.responseType() != MaterialResponseType.NONE) {
         totalResponsesPlanned++;
      }

      lastResponseType = plan.responseType();
      if (plan.futureBreakEligible()) {
         totalFutureBreakEligible++;
      }
   }

   public static MaterialResponsePlanner.PlannerStats stats() {
      return new MaterialResponsePlanner.PlannerStats(
         totalResponsesPlanned,
         totalDebrisDropped,
         totalFutureBreakEligible,
         totalBlocksBroken,
         lastResponseType,
         debrisDroppedKeys.size(),
         breakScheduledKeys.size()
      );
   }

   public static void clear() {
      debrisDroppedKeys.clear();
      breakScheduledKeys.clear();
      totalResponsesPlanned = 0L;
      totalDebrisDropped = 0L;
      totalFutureBreakEligible = 0L;
      totalBlocksBroken = 0L;
      lastResponseType = MaterialResponseType.NONE;
   }

   public static MaterialResponsePlan plan(BlockDamageAccumulator.Snapshot snap) {
      DamageState state = snap.damageState();
      MaterialThresholdProfile.MaterialClass mc = snap.materialClass();
      double ratio = snap.ratio();
      boolean shouldDropDebris = false;
      boolean futureBreakEligible = false;
      MaterialResponseType responseType;
      String note;
      if (state == DamageState.INTACT || state == DamageState.BRUISED) {
         responseType = MaterialResponseType.NONE;
         note = "below crack threshold (ratio=" + fmt(ratio) + ")";
      } else if (state == DamageState.CRACKED) {
         responseType = MaterialResponseType.COSMETIC_CRACK;
         note = "cosmetic crack (ratio=" + fmt(ratio) + ")";
      } else {
         switch (mc) {
            case SOFT_SOIL:
               responseType = MaterialResponseType.COMPACT_SOFT_SOIL;
               futureBreakEligible = true;
               note = "soil compaction or break at CRITICAL (SOFT_SOIL)";
               break;
            case BRITTLE:
            case STONE:
            case GENERIC:
               responseType = MaterialResponseType.DROP_DEBRIS;
               shouldDropDebris = true;
               futureBreakEligible = true;
               note = "debris + break eligible (" + mc + ")";
               break;
            case WOOD:
            case METAL:
            case HIGH_STRENGTH:
               responseType = MaterialResponseType.FUTURE_BREAK_ELIGIBLE;
               futureBreakEligible = true;
               note = "break eligible (" + mc + ")";
               break;
            default:
               responseType = MaterialResponseType.NONE;
               note = "unhandled material class " + mc;
         }
      }

      return new MaterialResponsePlan(
         responseType, mc, state, snap.lastRawImpactJ(), snap.lastEffectiveDamageJ(), snap.thresholdJ(), ratio, shouldDropDebris, futureBreakEligible, note
      );
   }

   private static String fmt(double v) {
      return !Double.isFinite(v) ? String.valueOf(v) : String.format(Locale.ROOT, "%.3f", v);
   }

   public static record PlannerStats(
      long totalResponsesPlanned,
      long totalDebrisDropped,
      long totalFutureBreakEligible,
      long totalBlocksBroken,
      MaterialResponseType lastResponseType,
      int debrisDroppedKeyCount,
      int breakScheduledKeyCount
   ) {
   }
}
