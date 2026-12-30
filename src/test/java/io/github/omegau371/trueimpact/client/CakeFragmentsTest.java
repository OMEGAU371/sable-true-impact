package io.github.omegau371.trueimpact.client;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static org.junit.jupiter.api.Assertions.*;

class CakeFragmentsTest {
   @Test void reducedBudgetsStillShowFruitCreamAndSponge() {
      assertTrue(CakeFragments.matches("minecraft", "cake"));
      assertFalse(CakeFragments.matches("other", "cake"));
      assertFalse(CakeFragments.matches("minecraft", "pancake"));
      assertFalse(CakeFragments.matches("minecraft", "unknown_candle_cake"));
      int previous = Integer.MAX_VALUE;
      for (int bites = 0; bites <= 6; bites++) {
         int count = CakeFragments.limit(bites);
         assertTrue(count < previous && count >= 3);
         previous = count;
         String amount = Integer.toString(bites);
         DeviceState state = key -> key.equals("bites") ? amount : "";
         assertSame(CAKE_CREAM, UtilityFragments.piece("cake", state, 0));
         assertSame(CAKE_CHERRY, UtilityFragments.piece("cake", state, 1));
         var parts = EnumSet.noneOf(DebrisKind.class);
         for (int i = 0; i < count; i++) parts.add(UtilityFragments.piece("cake", state, i));
         assertTrue(parts.contains(CAKE_CRUMB));
         assertEquals(bites < 5, parts.contains(CAKE_CHUNK));
         assertTrue(parts.contains(CAKE_BEAD));
         assertTrue(EnumSet.of(CAKE_CREAM, CAKE_CHERRY, CAKE_BEAD, CAKE_CRUMB, CAKE_CHUNK).containsAll(parts));
      }
   }

   @Test void creamAndSpongeStayInTheirOwnLayersOfTheRemainingSlices() {
      var random = new Random(411);
      for (int n = 0; n <= 6; n++) {
         for (var kind : EnumSet.of(CAKE_CREAM, CAKE_BEAD, CAKE_CRUMB, CAKE_CHUNK)) {
            for (int i = 0; i < 256; i++) {
               var pos = CakeFragments.offset(kind, n, random);
               double x = 8 + pos.x() * 16, y = 8 + pos.y() * 16, z = 8 + pos.z() * 16;
               assertTrue(x >= 1 + 2 * n && x < 15 && z >= 1 && z < 15);
               if (kind == CAKE_CREAM || kind == CAKE_BEAD) assertTrue(y >= 6 && y < 8);
               else assertTrue(y >= 0 && y < 4);
            }
         }
      }
   }

   @Test void cherriesUseOnlyVisibleGarnishPixels() {
      var random = new Random(812);
      int[] visible = {25, 24, 18, 14, 6, 3, 1};
      for (int n = 0; n <= 7; n++) {
         boolean candle = n == 7;
         int bites = candle ? 0 : n;
         var cells = new HashSet<Integer>();
         for (int i = 0; i < 512; i++) {
            var pos = CakeFragments.offset(CAKE_CHERRY, bites, candle, random);
            int x = (int)(8 + 16 * pos.x()), z = (int)(8 + 16 * pos.z());
            assertTrue(x >= 1 + 2 * bites && x < 15 && z >= 1 && z < 15);
            assertTrue(pos.y() > -1.0 / 16 && pos.y() <= 0);
            if (candle) assertFalse(x >= 7 && x < 9 && z >= 7 && z < 9);
            cells.add(x * 16 + z);
         }
         assertEquals(candle ? 21 : visible[bites], cells.size());
         assertTrue(cells.contains(13 * 16 + 9));
      }
   }

   @Test void oneCandleContributesAtMostOneWickAndOneWaxChipEvenWhenLit() {
      var random = new Random(74);
      for (String path : new String[]{"candle_cake", "red_candle_cake", "light_blue_candle_cake"}) {
         assertTrue(CakeFragments.matches("minecraft", path));
         for (String lit : new String[]{"true", "false"}) {
            int wax = 0, wick = 0;
            DeviceState state = key -> key.equals("lit") ? lit : "";
            for (int i = 0; i < 48; i++) {
               var kind = UtilityFragments.piece(path, state, i);
               assertNotEquals(UTIL_CINDER, kind);
               if (kind != UTIL_WAX && kind != UTIL_WICK) continue;
               var pos = CakeFragments.offset(kind, 0, true, random);
               assertTrue(Math.abs(pos.x()) <= 1.0 / 16 && Math.abs(pos.z()) <= 1.0 / 16);
               if (kind == UTIL_WAX) {
                  wax++;
                  assertTrue(pos.y() >= 0 && pos.y() < 6.0 / 16);
               } else {
                  wick++;
                  assertTrue(pos.y() >= 6.0 / 16 && pos.y() < 7.0 / 16);
                  assertEquals(Math.abs(pos.x()), Math.abs(pos.z()), 1e-12);
               }
            }
            assertEquals(1, wax);
            assertEquals(1, wick);
         }
      }
   }
}
