package io.github.omegau371.trueimpact.client;

/** Sculk devices also have a state-specific redstone fragment cycle. Keep that first. */
final class SculkBloom {
   static final int MAX_MOTES = 96;

   private SculkBloom() {}

   static boolean matches(String namespace, String path) {
      return namespace.equals("minecraft") && switch (path) {
         case "sculk", "sculk_vein", "sculk_sensor", "calibrated_sculk_sensor",
              "sculk_shrieker", "sculk_catalyst" -> true;
         default -> false;
      };
   }

   static int motes(int available, int used, boolean device) {
      // Reserve the first four slots for tendrils, crystal and state-dependent echoes.
      int spare = available - (device ? 4 : 2);
      if (spare <= 0 || used >= MAX_MOTES) return 0;
      return Math.min(MAX_MOTES - used, Math.min(spare, Math.min(28, (available * 2 + 2) / 5)));
   }

   /** Keep the cloud visibly darker than the emissive spores, even on the bone-coloured catalyst. */
   static int mist(int rgb) {
      int r = Math.min(36, 10 + (rgb >> 16 & 255) / 4);
      int g = Math.min(94, 54 + (rgb >> 8 & 255) / 3);
      int b = Math.min(110, 66 + (rgb & 255) / 3);
      return r << 16 | g << 8 | b;
   }
}
