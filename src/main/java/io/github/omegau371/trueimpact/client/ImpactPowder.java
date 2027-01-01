package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.client.DustProfile.Size;
import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.random.RandomGenerator;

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

   record Split(int chips, int grit, int dust, int sparks) {}

   static Split split(int total, int baseDust, int sparks, double fraction, int sources) {
      int hot = Math.min(total, sparks);
      int base = Math.min(total - hot, baseDust);
      int chips = total - hot - base;
      // Reserve the previous dust and spark shares first. Coarse pieces disappear
      // faster than solids as a whole, leaving room for a front of single texels.
      int broken = (int)Math.round(chips * fraction);
      int cooled = (int)Math.round(hot * fraction);
      int maxDust = Math.min(total, sources == 1 ? 24 : sources <= 12 ? 12 : 7);
      int added = Math.min(broken + cooled, (int)Math.round(Math.max(0, maxDust - base) * fraction));
      int coarse = (int)Math.round(chips * (1 - fraction) * (1 - fraction));
      int room = chips - coarse + cooled - added;
      // Keep most of the spray through midrange hits, then let the cloud take over.
      double squared = fraction * fraction;
      int grit = (int)Math.round(room * (1 - squared * squared));
      return new Split(coarse, grit, base + added, hot - cooled);
   }

   static FragmentMotion launchGrit(FragmentMotion source, FragmentMotion.Spray face, FragmentMotion normal,
                                    double fraction, ParticleSettings options, RandomGenerator random) {
      // World-space blocks/tick. Limit the local impulse even with both sliders at 3x.
      // Never scale or clip the breaking point's own translation or rotation here.
      double speed = 0.38 + 0.62 * fraction;
      var spray = face.sample(FragmentMotion.STILL, speed * 0.84, speed, random);
      var kick = options.launch(FragmentMotion.STILL, spray, normal);
      double square = kick.lengthSquared();
      if (square > 2.25) kick = kick.scaled(1.5 / Math.sqrt(square));
      return new FragmentMotion(source.x() + kick.x(), source.y() + kick.y(), source.z() + kick.z());
   }

   static double gritDrag(double speedSquared) {
      // A high area-to-mass ratio slows the initial jet quickly. Keep gravity and surface response.
      return 0.94 - Math.min(0.15, speedSquared * 0.48);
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
