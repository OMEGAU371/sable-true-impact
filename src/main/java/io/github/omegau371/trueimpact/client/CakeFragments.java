package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.Arrays;
import java.util.random.RandomGenerator;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Local coordinates in sixteenths. The vanilla cake loses two columns from its west side per bite. */
final class CakeFragments {
   // Red garnish locations on the 1.21.1 top, packed as (x << 4) | z in west-to-east order.
   private static final int[] FRUIT = {
      0x27, 0x3b, 0x3c, 0x43, 0x44, 0x4b, 0x4c, 0x53, 0x54, 0x67, 0x68,
      0x76, 0x77, 0x78, 0x79, 0x86, 0x87, 0x88, 0x89, 0x97, 0x98, 0xac, 0xb2, 0xb5, 0xd9
   };
   private static final int[] EXPOSED = Arrays.stream(FRUIT)
      .filter(p -> p != 0x77 && p != 0x78 && p != 0x87 && p != 0x88).toArray();

   private CakeFragments() {}

   static boolean matches(String namespace, String path) {
      return namespace.equals("minecraft") && (path.equals("cake") || path.equals("candle_cake")
         || path.endsWith("_candle_cake") && UtilityFragments.matches(namespace, path));
   }

   static int limit(int bites) {
      return 16 - 2 * Math.clamp(bites, 0, 6);
   }

   static DebrisKind piece(int bites, boolean candle, int index) {
      // A reduced allowance should still show cream, fruit and sponge. A single candle can shed
      // one piece of wax and one wick at most. FireSource handles the flame separately.
      return switch (index) {
         case 0, 7, 13 -> CAKE_CREAM;
         case 1 -> CAKE_CHERRY;
         case 2, 6, 11 -> bites >= 5 ? CAKE_CRUMB : CAKE_CHUNK;
         case 3 -> candle ? UTIL_WAX : CAKE_BEAD;
         case 5, 10, 14 -> CAKE_BEAD;
         case 8 -> candle ? UTIL_WICK : CAKE_CRUMB;
         case 9 -> bites < 3 ? CAKE_CHERRY : CAKE_CRUMB;
         default -> CAKE_CRUMB;
      };
   }

   static FragmentMotion offset(DebrisKind kind, int bites, RandomGenerator random) {
      return offset(kind, bites, false, random);
   }

   static FragmentMotion offset(DebrisKind kind, int bites, boolean candle, RandomGenerator random) {
      if (kind == UTIL_WAX) return local(random.nextDouble(7, 9), random.nextDouble(8, 14), random.nextDouble(7, 9));
      if (kind == UTIL_WICK) {
         // Two crossed one-pixel planes rotated 45 degrees above the candle.
         double d = random.nextDouble(-0.35, 0.35);
         return local(8 + d, random.nextDouble(14, 15), 8 + (random.nextBoolean() ? d : -d));
      }
      int west = 1 + 2 * Math.clamp(bites, 0, 6);
      if (kind == CAKE_CHERRY) {
         int[] top = candle ? EXPOSED : FRUIT;
         int first = 0;
         while ((top[first] >> 4) < west) first++;
         int cell = top[random.nextInt(first, top.length)];
         return local((cell >> 4) + random.nextDouble(0.1, 0.9), 7.95, (cell & 15) + random.nextDouble(0.1, 0.9));
      }
      boolean cream = kind == CAKE_CREAM || kind == CAKE_BEAD;
      double y = cream ? random.nextDouble(6, 8) : random.nextDouble(0.25, 4);
      return local(random.nextDouble(west, 15), y, random.nextDouble(1, 15));
   }

   private static FragmentMotion local(double x, double y, double z) {
      return new FragmentMotion((x - 8) / 16, (y - 8) / 16, (z - 8) / 16);
   }
}
