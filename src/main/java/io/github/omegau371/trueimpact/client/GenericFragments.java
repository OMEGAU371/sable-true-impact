package io.github.omegau371.trueimpact.client;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Small neutral masks for unrecognised materials. Keep original terrain texels in every third slot. */
final class GenericFragments {
   private static final DebrisKind[] CYCLE = {
      GENERIC_1, GENERIC_2, null, GENERIC_3, GENERIC_4, null,
      GENERIC_5, GENERIC_6, null, GENERIC_7, GENERIC_8, null
   };

   private GenericFragments() {}

   static DebrisKind piece(int index) {
      return CYCLE[index % CYCLE.length];
   }

   static boolean isGeneric(DebrisKind kind) {
      if (kind == null) return false;
      return switch (kind) {
         case GENERIC_1, GENERIC_2, GENERIC_3, GENERIC_4, GENERIC_5, GENERIC_6, GENERIC_7, GENERIC_8 -> true;
         default -> false;
      };
   }

   static int tint(int base, int biome) {
      int rgb = biome == -1 ? base : DebrisKind.foliageColor(base, biome);
      int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
      // Compensate for the masks' shaded pixels with a single gain so saturated hues never clip.
      int peak = Math.max(r, Math.max(g, b));
      int gain = 500 + Math.min(50, 255 - peak);
      return (r * gain / 500 << 16) | (g * gain / 500 << 8) | b * gain / 500;
   }
}
