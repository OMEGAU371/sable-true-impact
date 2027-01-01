package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.random.RandomGenerator;

/** Client-side visual estimate only. A narrow post and a full cube need different debris budgets. */
record FragmentVolume(double fraction, int pixels) {
   static final FragmentVolume FULL = new FragmentVolume(1, 6);

   // Visit all 4³ cells once per pass. The odd stride spreads partial passes across the cube.
   static FragmentMotion cubeSample(int index, int seed, RandomGenerator random) {
      int cell = (seed + 37 * index) & 63;
      return new FragmentMotion(coordinate(cell & 3, random), coordinate((cell >> 2) & 3, random), coordinate(cell >> 4, random));
   }

   private static double coordinate(int cell, RandomGenerator random) {
      return (cell + 0.1 + 0.8 * random.nextDouble()) * 0.25 - 0.5;
   }

   static FragmentVolume voxels(int pixels) {
      return ofFraction(pixels / 4096.0);
   }

   static FragmentVolume ofFraction(double fraction) {
      if (!Double.isFinite(fraction) || fraction >= 1) return FULL;
      double size = Math.max(1.0 / 4096, fraction);
      return new FragmentVolume(size, Math.max(2, (int)Math.ceil(6 * Math.cbrt(size))));
   }

   // Sublinear falloff keeps small items legible. Never increase a distance, quality or per-source allowance.
   int amount(int requested) {
      if (fraction == 1 || requested <= 1) return requested;
      return Math.min(requested, 1 + (int)Math.ceil((requested - 1) * Math.sqrt(fraction)));
   }
}
