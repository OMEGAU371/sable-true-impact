package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DustProfile.Size;
import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;

/** Visual breakup of one dry block. Never sum neighbouring energies or change the damage ledger. */
final class ImpactPowder {
   private static final double LOG_RANGE = Math.log(32);

   private ImpactPowder() {}

   static double fraction(double joules, float hardness, float resistance, MaterialClass material) {
      if (!(joules > 400) || !Double.isFinite(joules) || !Float.isFinite(hardness)
         || hardness < 0 || !Float.isFinite(resistance)) return 0;
      double work = BlockHardnessProfile.breakThresholdJ(hardness, resistance);
      // Fibres and ductile materials take more work to reduce to fine particles.
      double onset = Math.max(400, work * switch (material) {
         case METAL -> 4;
         case HIGH_STRENGTH -> 6;
         case WOOD -> 1.8;
         default -> 1;
      });
      if (joules <= onset) return 0;
      return Math.min(1, Math.log(joules / onset) / LOG_RANGE);
   }

   record Split(int chips, int dust, int sparks) {}

   static Split split(int total, int baseDust, int sparks, double fraction, int sources) {
      int hot = Math.min(total, sparks);
      int base = Math.min(total - hot, baseDust);
      int chips = total - hot - base;
      int lost = (int)Math.round(chips * fraction);
      int cooled = (int)Math.round(hot * fraction);
      // A long-lived cloud covers many more pixels than a chip. Leave unused slots empty.
      int maxDust = Math.min(total, sources == 1 ? 24 : sources <= 12 ? 12 : 7);
      int added = (int)Math.round(Math.max(0, maxDust - base) * fraction);
      return new Split(chips - lost, base + Math.min(added, lost + cooled), hot - cooled);
   }

   static Size peak(Size original, double fraction) {
      if (fraction >= 0.65) return Size.HEAVY;
      if (fraction >= 0.30 && original.pixels < Size.WIDE.pixels) return Size.WIDE;
      if (fraction >= 0.10 && original.pixels < Size.LARGE.pixels) return Size.LARGE;
      return original;
   }

   // One large core per block. Surround it with smaller native sprites, including fine dust at the rim.
   static Size layer(Size peak, int index) {
      if (index == 0) return peak;
      if (peak == Size.HEAVY && index <= 2) return Size.WIDE;
      if (peak.pixels >= Size.WIDE.pixels && index <= 5) return Size.LARGE;
      return peak != Size.SMALL && (index & 1) != 0 ? Size.MEDIUM : Size.SMALL;
   }
}
