package io.github.omegau371.trueimpact.command;

import io.github.omegau371.trueimpact.damage.BlockDamageAccumulator;
import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.MaterialResponsePlan;
import java.util.Locale;

public final class DamageInspectFormatter {
   private DamageInspectFormatter() {
   }

   public static String formatNoEntry(String levelKey, int x, int y, int z, String currentBlockId) {
      return "[TI damage] no damage recorded level=" + levelKey + " pos=(" + x + "," + y + "," + z + ") block=" + currentBlockId;
   }

   public static String formatEntry(BlockDamageAccumulator.Snapshot snap) {
      return "[TI damage inspect] block="
         + snap.key().victimBlock()
         + " pos=("
         + snap.key().posX()
         + ","
         + snap.key().posY()
         + ","
         + snap.key().posZ()
         + ") class="
         + snap.materialClass()
         + " threshold="
         + fmt(snap.thresholdJ())
         + "J accumEff="
         + fmt(snap.accumulatedEffectiveDamageJ())
         + "J rawLast="
         + fmt(snap.lastRawImpactJ())
         + "J effLast="
         + fmt(snap.lastEffectiveDamageJ())
         + "J ratio="
         + (Double.isFinite(snap.ratio()) ? fmt(snap.ratio()) : "NaN")
         + " state="
         + snap.damageState()
         + " hits="
         + snap.hitCount()
         + " lastTick="
         + snap.lastUpdatedTick();
   }

   public static String formatPlan(MaterialResponsePlan plan, boolean debrisDropped) {
      int crackProgress = CrackOverlayTracker.ratioToProgress(plan.damageState(), plan.ratio());
      return "[TI damage plan] response="
         + plan.responseType()
         + " fbe="
         + plan.futureBreakEligible()
         + " debris="
         + debrisDropped
         + " crack="
         + crackProgress
         + " note="
         + plan.diagnosticNote();
   }

   private static String fmt(double v) {
      return !Double.isFinite(v) ? String.valueOf(v) : String.format(Locale.ROOT, "%.3f", v);
   }
}
