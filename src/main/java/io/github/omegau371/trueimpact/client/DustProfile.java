package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;

/** Visual behaviour only. In particular, powder and solid concrete still share the same damage rules. */
enum DustProfile {
   //                 extra spread lift  drag  weight
   DIRT("dirt",          2, 1.06, 0.68, 0.84, 0.09),
   SAND("sand",          3, 1.53, 0.43, 0.88, 0.04),
   GRAVEL("gravel",      0, 1.09, 0.75, 0.83, 0.13),
   POWDER("powder",      5, 0.96, 0.96, 0.88, 0.02),
   SNOW("powder",        5, 1.08, 0.56, 0.86, 0.018),
   // Use the powder cloud's shaded billows at their native resolutions, with a separate charge ramp.
   REDSTONE("powder",    2, 0.97, 0.79, 0.87, 0.025),
   // Fine sawdust uses the neutral 8/16 px masks, with less weight and more lift than stone.
   WOOD("rock",          1, 0.82, 0.44, 0.85, 0.045),
   FINES("powder",       2, 1.05, 0.58, 0.85, 0.055),
   ROCK("rock",          0, 0.54, 0.23, 0.76, 0.15);

   static final int FRAMES = 12;
   private final String name;
   private final int extraTicks;
   private final double spread;
   private final double lift;
   final double drag;
   final double weight;

   DustProfile(String name, int extraTicks, double spread, double lift, double drag, double weight) {
      this.name = name;
      this.extraTicks = extraTicks;
      this.spread = spread;
      this.lift = lift;
      this.drag = drag;
      this.weight = weight;
   }

   enum Size {
      SMALL(8, 12), MEDIUM(16, 20), LARGE(24, 29), WIDE(32, 40), HEAVY(48, 55);

      final int pixels;
      private final int baseTicks;

      Size(int pixels, int baseTicks) {
         this.pixels = pixels;
         this.baseTicks = baseTicks;
      }

      static Size choose(double energy, double scale) {
         if (scale >= 0.8) return HEAVY;
         if (scale >= 0.4) return WIDE;
         if (scale >= 0.2 || energy >= 1000) return LARGE;
         return energy >= 180 ? MEDIUM : SMALL;
      }
   }

   boolean supports(Size size) {
      if (this == WOOD) return size == Size.SMALL || size == Size.MEDIUM;
      if (this == REDSTONE) return size == Size.MEDIUM || size == Size.LARGE || size == Size.WIDE;
      return this != ROCK || size != Size.HEAVY;
   }

   Size size(double energy, double scale) {
      if (this == WOOD) return energy >= 180 ? Size.MEDIUM : Size.SMALL;
      if (this == REDSTONE) {
         if (scale >= 1) return Size.WIDE;
         return scale >= 0.5 ? Size.LARGE : Size.MEDIUM;
      }
      Size requested = Size.choose(energy, scale);
      return supports(requested) ? requested : Size.WIDE;
   }

   int lifetime(Size size, int variation) {
      // Two ticks of variation and up to five for fine powder never cross into the next tier.
      return size.baseTicks + extraTicks + variation;
   }

   String texture(Size size, int frame) {
      return "impact/" + name + "_" + size.pixels + "_" + frame;
   }

   int looseAmount(int granted, double scale) {
      // A single slot can still show the material. Leave room for chips on larger grants.
      if (granted <= 1) return granted;
      if (scale > 0.25) return this == GRAVEL ? (granted + 1) / 2 : granted * 3 / 4;
      return switch (this) {
         case GRAVEL -> (granted + 2) / 3;
         case POWDER -> granted * 3 / 5;
         default -> granted / 2;
      };
   }

   FragmentMotion launch(FragmentMotion.Spray basis, FragmentMotion source, double strength,
                         double scale, boolean high, java.util.random.RandomGenerator random) {
      // A ground-hugging front outruns the slower dust rising behind it.
      double lateral = spread * (strength + scale * (high ? 0.17 : 0.46));
      double outward = lift * (strength + scale * (high ? 0.31 : 0.04));
      return basis.sample(source, lateral, outward, random);
   }

   static int frame(int age, int lifetime) {
      // Open at the contact before stretching the dispersal phase of a large hit.
      if (age < 2) return age;
      return Math.min(FRAMES - 1, 2 + (age - 2) * (FRAMES - 2) / (lifetime - 2));
   }

   static float opacity(float t) {
      // A compact, denser burst under the chips, then a thinning cloud.
      return 0.82F * Math.min(1, 0.65F + 3.8F * t) * (1 - t * t);
   }

   static FragmentMotion toSurface(double x, double y, double z, FragmentMotion normal) {
      // Only centre-addressed terrain packets need projection. An explicit contact is already on the face.
      if (x - Math.floor(x) != 0.5 || y - Math.floor(y) != 0.5 || z - Math.floor(z) != 0.5) {
         return FragmentMotion.STILL;
      }
      double largest = Math.max(Math.abs(normal.x()), Math.max(Math.abs(normal.y()), Math.abs(normal.z())));
      return normal.scaled(0.5 / largest);
   }
}
