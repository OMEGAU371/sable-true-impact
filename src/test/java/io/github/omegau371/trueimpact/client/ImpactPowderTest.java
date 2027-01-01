package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DustProfile.Size;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImpactPowderTest {
   @Test void dryBreaksKeepChangingAboveTheOldPowerCeiling() {
      double prev = -1;
      int chips = Integer.MAX_VALUE;
      int dust = 0;
      for (double energy : new double[]{360, 1800, 7200, 30000}) {
         double fraction = ImpactPowder.fraction(energy, 1.5F, 6, MaterialClass.STONE);
         var split = ImpactPowder.split(92, 4, 0, fraction, 1);
         assertTrue(fraction > prev);
         assertTrue(split.chips() < chips && split.dust() > dust);
         prev = fraction;
         chips = split.chips();
         dust = split.dust();
      }
      assertEquals(0, chips);
      assertEquals(24, dust);
      assertEquals(1, prev);
      assertEquals(Size.HEAVY, ImpactPowder.peak(Size.SMALL, prev));
   }

   @Test void hardMetalsDelayPowderAndInvalidInputsNeverPulverize() {
      var stone = ImpactPowder.fraction(7200, 1.5F, 6, MaterialClass.STONE);
      assertTrue(ImpactPowder.fraction(7200, 5, 6, MaterialClass.METAL) < stone);
      assertEquals(0, ImpactPowder.fraction(360, .3F, .3F, MaterialClass.BRITTLE));
      assertEquals(0, ImpactPowder.fraction(1000000, -1, 6, MaterialClass.HIGH_STRENGTH));
      for (double energy : new double[]{Double.NaN, 0, -1, Double.POSITIVE_INFINITY}) {
         assertEquals(0, ImpactPowder.fraction(energy, 1, 2, MaterialClass.WOOD));
      }
   }

   @Test void largeCloudsKeepSmallLayersAndRespectEveryGrant() {
      for (var peak : Size.values()) {
         assertEquals(peak, ImpactPowder.layer(peak, 0));
         for (int i = 1; i < 24; i++) assertTrue(ImpactPowder.layer(peak, i).pixels <= peak.pixels);
      }
      assertEquals(Size.SMALL, ImpactPowder.layer(Size.HEAVY, 10));
      for (int events : new int[]{1, 5, 36}) for (int n = 1; n < 186; n++) {
         int last = n;
         for (int step = 0; step <= 50; step++) {
            var s = ImpactPowder.split(n, n / 8, Math.min(n, 2), step / 50.0, events);
            assertTrue(s.chips() >= 0 && s.chips() <= last);
            assertTrue(s.dust() + s.sparks() + s.chips() <= n);
            if (step == 50) {
               assertEquals(0, s.chips() + s.sparks());
               assertTrue(s.dust() > 0);
            }
            last = s.chips();
         }
      }
   }
}
