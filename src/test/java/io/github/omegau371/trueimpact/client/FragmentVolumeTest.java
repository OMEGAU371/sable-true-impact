package io.github.omegau371.trueimpact.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FragmentVolumeTest {
   @Test void modelVolumesAndFragmentCountsIncreaseTogether() {
      assertEquals(2, FragmentVolume.voxels(24).pixels());
      assertEquals(3, FragmentVolume.voxels(256).pixels());
      assertEquals(5, FragmentVolume.ofFraction(0.5).pixels());
      assertEquals(6, FragmentVolume.FULL.pixels());
      for (int candles = 1; candles <= 4; candles++) {
         var volume = FragmentVolume.voxels(new int[]{24, 44, 56, 76}[candles - 1]);
         assertEquals(candles + 1, new ImpactParticleBudget().takeImpact(1, 1, 48, 120, 4, 1,
            true, false, true, 1, candles + 1, volume));
      }
      assertEquals(4, FragmentVolume.voxels(40).amount(24));
      assertEquals(7, FragmentVolume.voxels(256).amount(24));
      assertEquals(18, FragmentVolume.ofFraction(0.5).amount(24));
      assertEquals(24, FragmentVolume.FULL.amount(24));
   }

   @Test void cannotExceedOrReverseAnyAllowance() {
      for (int n = 0; n <= 24; n++) {
         int previous = 0;
         for (int cells = 1; cells <= 4096; cells++) {
            int actual = FragmentVolume.voxels(cells).amount(n);
            assertTrue(previous <= actual && actual <= n);
            previous = actual;
         }
         assertEquals(n, previous);
      }
      assertSame(FragmentVolume.FULL, FragmentVolume.ofFraction(Double.NaN));
   }

   @Test void unusedShareStaysAvailableToOtherImpacts() {
      var budget = new ImpactParticleBudget();
      assertEquals(2, budget.takeImpact(5, 1, 48, 120, 4, 1, true, false, true, 1, 2, FragmentVolume.voxels(24)));
      for (int n : new int[]{24, 24, 22, 0}) {
         assertEquals(n, budget.takeImpact(5, 1, 48, 120, 4, 1, true, false, true, 1));
      }
   }
}
