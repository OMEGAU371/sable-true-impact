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

   // Droplets carry the hot palette in the sprite. The ground and wall quads use a white texel.
   static int tint(int age) {
      return cool(age, 0xffffff, 0xf6bb98, 0xa46962, 0x3b3846);
   }

   static int filmColor(int age) {
      return cool(age, 0xe66410, 0xca4e06, 0x723232, 0x32333d);
   }

   private static int cool(int age, int hot, int molten, int rim, int cold) {
      if (age <= 8) return hot;
      if (age < 20) return blend(hot, molten, age - 8, 12);
      if (age < 32) return blend(molten, rim, age - 20, 12);
      return blend(rim, cold, Math.min(age, SOLID) - 32, SOLID - 32);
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
