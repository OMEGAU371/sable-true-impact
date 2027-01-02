package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import io.github.omegau371.trueimpact.client.DustProfile.Size;
import io.github.omegau371.trueimpact.damage.MaterialPropertiesProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;

/** Client-side dust yield. These are visual ratios, not changes to break thresholds.
 * Fracturing solid rock makes fines. Loose grains already exist and only need lifting. */
record FractureDust(DustProfile.Size size, double fraction) {
   // A fast pane often reports only the small amount of work spent breaking it.
   // Let speed/area reveal the fines without inflating that work or the pulverisation fraction.
   static FractureDust glass(boolean fast, double energy, double area) {
      boolean spray = fast || energy >= 180 || area >= 0.1;
      return new FractureDust(spray ? Size.MEDIUM : Size.SMALL, spray ? 0.12 : 0);
   }

   static FractureDust plan(DustProfile profile, Family family, String path, MaterialClass material,
                            float hardness, float resistance, double energy, double area) {
      if (profile == DustProfile.WOOD) return new FractureDust(profile.size(energy, 0), 0.095);
      if (profile == DustProfile.FINES) return new FractureDust(Size.SMALL, 0);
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
      if (energy * fines < 28) return null;
      double impact = Math.min(1, Math.sqrt(energy / 1800));
      double spread = fines * (0.15 + 0.85 * impact + 0.45 * area);
      var size = spread >= 0.96 ? DustProfile.Size.WIDE : spread >= 0.50 ? DustProfile.Size.LARGE
         : spread >= 0.28 ? DustProfile.Size.MEDIUM : DustProfile.Size.SMALL;
      return new FractureDust(size, Math.min(0.38, fines * (0.080 + 0.180 * impact + 0.07 * area)));
   }

   // Only part of a full cube's extra detail feeds the dust calculation. The rest stays solid.
   int amount(DustProfile profile, Budget fines, boolean broken, boolean gentle, int count, int extra,
              int secondary, double scale, boolean collapse, int sources) {
      int grant = count + Math.min(12, extra / 6);
      if (profile == DustProfile.FINES) {
         if (!broken) return 1;
         if (fraction == 0) return grant >= 3 ? 1 : 0;
         // If 48 glass cells share 48 slots, always reserving one shard per cell leaves
         // the entire wall without dust. Spend a few of those slots across the batch.
         if (grant <= 2 && sources > 1) return fines.take(grant, fraction, 1);
         if (grant < 2) return 0;
         return Math.clamp((int)Math.round(grant * fraction), 1, 2);
      }
      if (profile == DustProfile.WOOD) {
         if (!broken || grant < 3) return 0;
         // Carry fractional puffs across a group of small grants without spending the rock remainder.
         int puffs = sources == 1 ? Math.max(1, (int)Math.round(grant * fraction)) : fines.take(grant, fraction);
         return Math.min(puffs, size == Size.SMALL ? 1 : 3);
      }
      if (profile == DustProfile.ROCK) return fines.take(grant, fraction);
      if (profile == DustProfile.REDSTONE) return RedstonePowder.amount(grant, fraction);
      if (gentle) return gentleAmount(broken, grant, secondary);
      int shared = collapse ? Math.min(count, sources > 24 ? 4 : 9) : Math.min(grant, secondary + (grant - count));
      int loose = profile.looseAmount(shared, scale);
      // Increase the ground plume without losing the last solid fragment in a small allocation.
      return Math.min(Math.max(1, grant - 1), (int)Math.round(loose * fraction * 1.25));
   }

   static int gentleAmount(boolean broken, int count, int budget) {
      if (!broken || count <= 2) return 0;
      return Math.min(Math.min(6, (count + 1) / 3), Math.min(budget, count - 2));
   }

   static boolean gentle(DustProfile profile, boolean broken, boolean fast, double energy) {
      return (profile == DustProfile.SAND || profile == DustProfile.POWDER || profile == DustProfile.SNOW
         || profile == DustProfile.GRAVEL || profile == DustProfile.DIRT) && !(broken && fast && energy >= 2000);
   }

   static double friability(double brittleness, double toughness, double ductility) {
      return brittleness * (1 - toughness) * (1 - 0.5 * ductility);
   }

   /** One bounded cursor per profile and peak size, shared by packets in the same client level.
    * Choose the artwork after allocating particles. Each smaller sprite keeps its native pixel grid and lifetime. */
   static final class Layers {
      private static final int TIERS = Size.values().length;
      private static final int GROUPS = TIERS * DustProfile.values().length;
      private static final Size[] LARGE_RIM = {Size.MEDIUM, Size.SMALL, Size.MEDIUM};
      private static final Size[] WIDE_RIM = {Size.LARGE, Size.MEDIUM, Size.LARGE, Size.SMALL};
      private static final Size[] HEAVY_RIM = {Size.WIDE, Size.LARGE, Size.MEDIUM, Size.WIDE, Size.LARGE, Size.SMALL};
      private static final Size[] CHARGED_RIM = {Size.MEDIUM, Size.LARGE, Size.MEDIUM};
      private final long[] last = new long[GROUPS];
      private final int[] single = new int[GROUPS];
      private final int[] rim = new int[GROUPS];

      Size next(DustProfile profile, Size peak, int layer, int amount, long tick) {
         // Keep the old 8/16px dust distribution, including small stone puffs and individual wires.
         if (peak == Size.SMALL || peak == Size.MEDIUM) {
            return (profile == DustProfile.ROCK || profile == DustProfile.WOOD) && (layer & 1) != 0 ? Size.SMALL : peak;
         }
         int key = profile.ordinal() * TIERS + peak.ordinal();
         if (tick < last[key] || tick - last[key] > 4) {
            single[key] = 0;
            rim[key] = 0;
         }
         last[key] = tick;
         // Multiple one-slot breaks may belong to one collapse. Keep a large core on alternate hits.
         // Multi-slot bursts always retain their peak. Charged cores coincide with the signal cycle.
         if (amount == 1) {
            single[key] ^= 1;
            if (single[key] != 0) return peak;
         } else if (layer % (profile == DustProfile.REDSTONE ? 4 : 3) == 0) {
            return peak;
         }
         Size[] choices = switch (peak) {
            case HEAVY -> HEAVY_RIM;
            case WIDE -> profile == DustProfile.REDSTONE ? CHARGED_RIM : WIDE_RIM;
            default -> LARGE_RIM;
         };
         if (profile == DustProfile.REDSTONE && peak == Size.LARGE) return Size.MEDIUM;
         int i = rim[key];
         rim[key] = (i + 1) % choices.length;
         return choices[i];
      }
   }

   static final class Budget {
      private double remainder = 0.5;

      int take(int granted, double fraction) {
         if (granted < 2) return 0;
         return take(granted, fraction, granted / 2);
      }

      private int take(int granted, double fraction, int limit) {
         double exact = remainder + granted * fraction;
         int count = (int)exact;
         remainder = exact - count;
         return Math.min(count, limit);
      }
   }
}
