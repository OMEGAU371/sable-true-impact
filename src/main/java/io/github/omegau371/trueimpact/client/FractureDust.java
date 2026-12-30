package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import io.github.omegau371.trueimpact.damage.MaterialPropertiesProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;

/** Client-side dust yield. These are visual ratios, not changes to break thresholds.
 * Fracturing solid rock makes fines. Loose grains already exist and only need lifting. */
record FractureDust(DustProfile.Size size, double fraction) {
   static FractureDust plan(DustProfile profile, Family family, String path, MaterialClass material,
                            float hardness, float resistance, double energy, double area) {
      if (profile == DustProfile.REDSTONE) {
         return new FractureDust(profile.size(energy, area), path.equals("redstone_wire") ? 0.40 : 0.08);
      }
      if (!Float.isFinite(hardness)) hardness = 1.5F;
      if (!Float.isFinite(resistance)) resistance = 6;
      boolean rock = profile == DustProfile.ROCK;
      if (rock && material == MaterialClass.GENERIC) material = MaterialClass.STONE;
      var properties = MaterialPropertiesProfile.of(hardness, resistance, material);
      double yield = friability(properties.brittleness(), properties.toughness(), properties.ductility());
      if (!rock) {
         double mobility = Math.clamp(0.95 + 0.32 * yield - 0.12 * hardness, 0.75, 1.25);
         return new FractureDust(profile.size(energy * mobility, area * mobility), mobility);
      }
      if (hardness < 0 || path.startsWith("raw_") || path.equals("ancient_debris")) return null;
      // Normalise to ordinary stone. Mortar joints and loose aggregates release more fines.
      double grain = path.contains("sandstone") || path.equals("calcite") || path.equals("tuff") ? 1.40
         : path.contains("deepslate") || path.contains("basalt") ? 0.80
         : switch (family) {
            case COBBLE, BRICKWORK -> 1.26;
            case ORE, CRUSHER, MILL -> 0.88;
            default -> 1;
         };
      double fines = Math.clamp(yield / 0.51 * grain * Math.sqrt(2.5 / (1 + hardness)), 0, 1.7);
      if (energy * fines < 35) return null;
      double impact = Math.min(1, Math.sqrt(energy / 1800));
      double spread = fines * (0.15 + 0.85 * impact + 0.45 * area);
      var size = spread >= 1.30 ? DustProfile.Size.WIDE : spread >= 0.82 ? DustProfile.Size.LARGE
         : spread >= 0.36 ? DustProfile.Size.MEDIUM : DustProfile.Size.SMALL;
      return new FractureDust(size, Math.min(0.29, fines * (0.055 + 0.124 * impact + 0.05 * area)));
   }

   static double friability(double brittleness, double toughness, double ductility) {
      return brittleness * (1 - toughness) * (1 - 0.5 * ductility);
   }

   // Mix native resolutions. Shrinking a high-resolution cloud would also shrink its pixels.
   DustProfile.Size layer(int index) {
      if ((index & 1) == 0) return size;
      return switch (size) {
         case WIDE -> DustProfile.Size.LARGE;
         case LARGE -> DustProfile.Size.MEDIUM;
         default -> DustProfile.Size.SMALL;
      };
   }

   static final class Budget {
      private double remainder = 0.5;

      int take(int granted, double fraction) {
         if (granted < 2) return 0;
         double exact = remainder + granted * fraction;
         int count = (int)exact;
         remainder = exact - count;
         return Math.min(count, granted / 2);
      }
   }
}
