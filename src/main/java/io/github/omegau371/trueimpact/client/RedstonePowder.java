package io.github.omegau371.trueimpact.client;

/** Visual charge only. Detached grains never power neighbouring blocks. */
final class RedstonePowder {
   private RedstonePowder() {}

   // Even a high-energy hit on a single line has little loose material to throw into the air.
   static double area(int sources, double energy) {
      return Math.clamp(Math.min((sources - 1) / 4.0, energy / 5400.0), 0, 1);
   }

   static int wireLimit(double energy) {
      return energy < 300 ? 3 : 5;
   }

   static int amount(int granted, double fraction) {
      if (granted <= 1) return 0;
      return Math.clamp((int)Math.round(granted * fraction), 1, granted - 1);
   }

   // The denser core retains the signal. Dimmer lobes surround it even in small bursts.
   static int charge(int signal, int index) {
      return switch (index & 3) {
         case 1 -> signal * 2 / 3;
         case 3 -> signal / 3;
         default -> signal;
      };
   }

   static int cloudCharge(int initial, int age, int lifetime) {
      if (initial <= 0) return 0;
      // Give the shaded silhouette time to open before its light dies away.
      int hold = lifetime / 3;
      int end = lifetime * 4 / 5;
      if (age <= hold) return initial;
      return age >= end ? 0 : initial * (end - age) / (end - hold);
   }

   static int remaining(int initial, int age) {
      if (initial <= 0 || age >= 13) return 0;
      if (age <= 3) return initial;
      return initial * (13 - age) / 10;
   }
}
