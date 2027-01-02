package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;

/** A brief trace of the impact, followed by an upward curl. Units are blocks per tick. */
record SoulFlight(FragmentMotion kick, double phase) {
   /** Spend one debris slot per broken substrate, keeping ordinary sediment and its dust. */
   static boolean fromSoil(String namespace, String path, boolean broken, int debris, int used) {
      return broken && debris >= 2 && used < 2 && namespace.equals("minecraft")
         && (path.equals("soul_sand") || path.equals("soul_soil"));
   }

   static SoulFlight launch(FragmentMotion velocity, double phase) {
      double horizontal = Math.hypot(velocity.x(), velocity.z());
      double scale = horizontal > 0.24 ? 0.06 / horizontal : 0.25;
      return new SoulFlight(new FragmentMotion(velocity.x() * scale,
         Math.clamp(velocity.y() * 0.25, 0, 0.045), velocity.z() * scale), phase);
   }

   FragmentMotion step(int tick) {
      double carry = Math.pow(0.78, tick);
      double angle = phase + tick * 0.19;
      return new FragmentMotion(kick.x() * carry + Math.cos(angle) * 0.014,
         kick.y() * carry + 0.046 + Math.sin(angle) * 0.008,
         kick.z() * carry + Math.sin(angle) * 0.014);
   }

   static float opacity(float progress) {
      float t = Math.clamp((1 - progress) / 0.6F, 0, 1);
      return t * t * (3 - 2 * t);
   }
}
