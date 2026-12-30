package io.github.omegau371.trueimpact.client;

/** Tick times for non-dust fragments. The airborne timeout and burial are separate terminal paths. */
final class FragmentFlight {
   static final int TIMEOUT = 30 * 20;
   static final int SHRINK = 24;
   static final int REST = 12;
   static final int SINK = 18;
   static final int MAX_AGE = TIMEOUT + SHRINK;

   private FragmentFlight() {}

   static float scale(float age) {
      return 1 - smooth((age - TIMEOUT) / SHRINK);
   }

   /** Displacement from the landing point. Cover even the diagonal of a rotated sprite. */
   static double depth(int elapsed, float radius) {
      return 1.5 * radius * smooth(elapsed / (float)SINK);
   }

   private static float smooth(float progress) {
      float x = Math.clamp(progress, 0, 1);
      return x * x * (3 - 2 * x);
   }
}
