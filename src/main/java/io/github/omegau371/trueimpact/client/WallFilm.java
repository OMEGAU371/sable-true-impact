package io.github.omegau371.trueimpact.client;

/** Adhesion and runoff for a clipped vertical face, in ticks and blocks per tick. */
enum WallFilm {
   WATER(1, 14, 0.065, 0x65acff),
   GEL(5, 22, 0.032, 0x76d657),
   HONEY(7, 36, 0.019, 0xffb52d),
   CREAM(10, 35, 0.012, 0xfdf4d8),
   CHOCOLATE(5, 29, 0.024, 0x793d2b),
   LAVA(9, 43, 0.014, 0xff681a);

   private final int hold;
   private final int run;
   private final double terminal;
   final int rgb;

   WallFilm(int hold, int run, double terminal, int rgb) {
      this.hold = hold;
      this.run = run;
      this.terminal = terminal;
      this.rgb = rgb;
   }

   static WallFilm of(DebrisKind kind) {
      if (kind == null) return null;
      return switch (kind) {
         case GEL_CUBE, GEL_BIT, SIM_GLUE -> GEL;
         case HONEY_DROP, HONEY_BEAD -> HONEY;
         case WATER_DROP -> WATER;
         case CAKE_CREAM, CAKE_BEAD -> CREAM;
         case CHOCOLATE_DROP -> CHOCOLATE;
         case LAVA_DROP, LAVA_BEAD -> LAVA;
         default -> null;
      };
   }

   float coverage(DebrisKind kind) {
      if (this == GEL && (kind == DebrisKind.GEL_CUBE || kind == DebrisKind.GEL_BIT)) return 0.68F;
      return this == WATER ? 0.65F : this == HONEY ? 0.66F : 1F;
   }

   int duration() {
      return hold + run;
   }

   double speed(int ticks, double down) {
      return Math.min(terminal, Math.max(0, down) * Math.max(0, ticks - hold) * 0.65);
   }

   float opacity(float ticks) {
      return 0.8F * Math.clamp((duration() - ticks) / Math.min(10, run), 0, 1);
   }
}
