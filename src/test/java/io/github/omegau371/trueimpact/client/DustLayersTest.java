package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DustProfile.Size;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DustProfile.Size.*;
import static org.junit.jupiter.api.Assertions.*;

class DustLayersTest {
   @Test void largerImpactsReuseNativeSmallerSpritesAndKeepThePeak() {
      for (DustProfile profile : DustProfile.values()) {
         for (Size peak : new Size[]{LARGE, WIDE, HEAVY}) {
            if (!profile.supports(peak)) continue;
            var layers = new FractureDust.Layers();
            for (int count = 2; count <= 24; count++) {
               var seen = EnumSet.noneOf(Size.class);
               // Production emits the outer layers before slot zero.
               for (int layer = count - 1; layer >= 0; layer--) {
                  var size = layers.next(profile, peak, layer, count, count);
                  assertTrue(profile.supports(size));
                  assertTrue(size.pixels <= peak.pixels);
                  assertTrue(profile.texture(size, 0).endsWith("_" + size.pixels + "_0"));
                  if (layer == 0) assertSame(peak, size);
                  if (size != peak) assertTrue(profile.lifetime(size, 2) < profile.lifetime(peak, 0));
                  seen.add(size);
               }
               assertTrue(seen.size() >= 2, profile + " " + peak + " " + count);
               if (count >= 9) {
                  for (Size size : Size.values()) {
                     assertEquals(profile.supports(size) && size.pixels <= peak.pixels, seen.contains(size));
                  }
               }
            }
         }
      }
   }

   @Test void oneSlotHitsShareACursorAcrossPacketsAndResetAfterAGap() {
      var layers = new FractureDust.Layers();
      assertEquals(WIDE, layers.next(DustProfile.ROCK, WIDE, 0, 1, 50));
      assertEquals(LARGE, layers.next(DustProfile.ROCK, WIDE, 0, 1, 50));
      assertEquals(WIDE, layers.next(DustProfile.ROCK, WIDE, 0, 1, 51));
      assertEquals(MEDIUM, layers.next(DustProfile.ROCK, WIDE, 0, 1, 55));
      assertEquals(WIDE, layers.next(DustProfile.ROCK, WIDE, 0, 1, 56));
      assertEquals(WIDE, layers.next(DustProfile.ROCK, WIDE, 0, 1, 61));
      assertEquals(WIDE, layers.next(DustProfile.ROCK, WIDE, 0, 1, 5));
      assertEquals(LARGE, layers.next(DustProfile.ROCK, LARGE, 0, 1, 5));
      assertEquals(WIDE, layers.next(DustProfile.DIRT, WIDE, 0, 1, 5));
      assertEquals(LARGE, layers.next(DustProfile.ROCK, WIDE, 0, 1, 5));
   }

   @Test void smallDustAndSingleWireBreaksKeepPreviousDistributions() {
      var layers = new FractureDust.Layers();
      for (DustProfile profile : DustProfile.values()) {
         for (int layer = 0; layer < 12; layer++) {
            if (profile.supports(SMALL)) assertEquals(SMALL, layers.next(profile, SMALL, layer, 12, 0));
            var expected = (profile == DustProfile.ROCK || profile == DustProfile.WOOD) && (layer & 1) != 0 ? SMALL : MEDIUM;
            assertEquals(expected, layers.next(profile, MEDIUM, layer, 12, 0));
         }
      }
   }

   @Test void chargedCoresStayOnTheOriginalSignalCycle() {
      var layers = new FractureDust.Layers();
      for (int layer = 11; layer >= 0; layer--) {
         var size = layers.next(DustProfile.REDSTONE, WIDE, layer, 12, 8);
         assertEquals(layer % 4 == 0, size == WIDE);
         if (size == WIDE) assertEquals(15, RedstonePowder.charge(15, layer));
         assertNotEquals(SMALL, size);
      }
   }
}
