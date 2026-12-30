package io.github.omegau371.trueimpact.client;

/** Client-side visual estimate only. A narrow post and a full cube need different debris budgets. */
record FragmentVolume(double fraction, int pixels) {
   static final FragmentVolume FULL = new FragmentVolume(1, 6);

   static FragmentVolume candles(int count) {
      return voxels(switch (count) {
         case 2 -> 44;
         case 3 -> 56;
         case 4 -> 76;
         default -> 24;
      });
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
