package io.github.omegau371.trueimpact.client;

/** Local emission only. Never modifies world light or the impact budget. */
final class SparkCooling {
   private SparkCooling() {}

   static float heat(float age, int coolingTicks) {
      float t = Math.clamp(age / coolingTicks, 0, 1);
      return 1 - t * t * (3 - 2 * t);
   }

   static int light(float heat, int ambient) {
      return Math.max(ambient, Math.round(heat * 15));
   }

   /** At most a tick of history and roughly three vanilla pixels at high speed. */
   static float spacing(double speed) {
      return speed < 0.035 ? 0 : (float)Math.min(1.0 / 3, 0.0625 / speed);
   }

   static float afterglow(float heat, int index) {
      return heat * switch (index) {
         case 1 -> 0.64F;
         case 2 -> 0.38F;
         case 3 -> 0.17F;
         default -> 0;
      };
   }
}
