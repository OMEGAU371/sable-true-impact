package io.github.omegau371.trueimpact.client;

/** Droplets lose their glow first, then darken to a cool crust. Never change world lighting. */
final class LavaCooling {
   static final int SOLID = 48;
   static final int WALL_LIFE = 50;
   private static final int FADE = 30;

   private LavaCooling() {}

   static float opacity(int elapsed) {
      return Math.clamp((WALL_LIFE - elapsed) / (float)FADE, 0, 1);
   }

   static int light(int age) {
      return Math.clamp(15 - age / 3, 0, 15);
   }

   static int tint(int age) {
      if (age <= 8) return 0xfffa94;
      if (age < 20) return blend(0xfffa94, 0xff9b48, age - 8, 12);
      if (age < 32) return blend(0xff9b48, 0xad3830, age - 20, 12);
      return blend(0xad3830, 0x373d4b, Math.min(age - 32, SOLID - 32), SOLID - 32);
   }

   private static int blend(int start, int end, int step, int length) {
      int rgb = 0;
      for (int shift = 0; shift <= 16; shift += 8) {
         int a = start >> shift & 255, b = end >> shift & 255;
         rgb |= (a + (b - a) * step / length) << shift;
      }
      return rgb;
   }
}
