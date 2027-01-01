package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings.Density;
import java.util.BitSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingleBreakTest {
   private static int single(ImpactParticleBudget budget, long tick, long now, int fps, int distance,
                             int quality, Density density, int cap) {
      double power = Math.sqrt(360.0 / 1800);
      int base = budget.takeImpact(tick, now, quality, fps, distance * distance, power,
         true, false, true, 1, 48, FragmentVolume.FULL, density, cap, false);
      return base + budget.singleBreakBonus(now, quality, fps, distance * distance, power, base, density, cap);
   }

   @Test void nearbyBreakKeepsTheOriginalGrantForSparksAndSplashes() {
      var budget = new ImpactParticleBudget();
      int base = budget.takeImpact(1, 1, 48, 60, 144, .45, true, false, true, 1);
      assertEquals(11, base);
      assertEquals(72, budget.singleBreakBonus(1, 48, 60, 144, .45, base, Density.DEFAULT, 768));
      assertEquals(83, budget.peak());
      for (var density : Density.values()) {
         assertEquals(density.amount(83), single(new ImpactParticleBudget(), 1, 1, 120, 10, 48, density, 768));
      }
   }

   @Test void smallCapsAndLatePacketsRespectBothClocks() {
      assertEquals(32, single(new ImpactParticleBudget(), 1, 1, 60, 5, 48, Density.DEFAULT, 32));
      var b = new ImpactParticleBudget();
      b.beginFrame(1);
      assertEquals(83, single(b, 1, 1, 60, 5, 48, Density.DEFAULT, 88));
      b.beginFrame(2);
      assertEquals(5, single(b, 1, 2, 60, 5, 48, Density.DEFAULT, 88));
      assertEquals(0, single(b, 1, 2, 60, 5, 48, Density.DEFAULT, 88));
      assertEquals(11, single(b, 2, 2, 60, 5, 48, Density.DEFAULT, 88));
      b.beginFrame(3);
      assertEquals(83, single(b, 3, 3, 60, 5, 48, Density.DEFAULT, 88));
      assertEquals(5, single(b, 4, 3, 60, 5, 48, Density.DEFAULT, 88));
      assertEquals(88, b.peak());
   }

   @Test void crashAfterSingleBreakStillFitsConfiguredBurst() {
      var b = new ImpactParticleBudget();
      int sum = single(b, 1, 1, 60, 5, 48, Density.DEFAULT, 768);
      for (int i = 0; i < 96; i++) {
         sum += b.takeImpact(1, 1, 48, 60, 25, .6, true, false, true, 96, 48,
            FragmentVolume.FULL, Density.DEFAULT, 768, true);
      }
      assertEquals(768, sum);
      assertEquals(sum, b.peak());
   }

   @Test void reducedDistantAndStalledFramesKeepTheOrdinaryBudget() {
      var b = new ImpactParticleBudget();
      assertTrue(single(b, 1, 1, 60, 5, 16, Density.DEFAULT, 768) <= 8);
      assertTrue(single(new ImpactParticleBudget(), 1, 1, 60, 13, 48, Density.DEFAULT, 768) <= 8);
      for (int fps : new int[] {0, 44}) {
         assertTrue(single(new ImpactParticleBudget(), 1, 1, fps, 5, 48, Density.DEFAULT, 768) <= 8);
      }
      b.beginFrame(1);
      b.beginFrame(50_000_001);
      assertTrue(single(b, 2, 50_000_002, 120, 5, 48, Density.DEFAULT, 768) <= 8);
   }

   @Test void eachPassSpreadsFragmentsThroughAll64Cells() {
      var random = new Random(123);
      for (int seed = 0; seed < 64; seed++) {
         var cells = new BitSet(64);
         for (int i = 0; i < 64; i++) {
            var p = FragmentVolume.cubeSample(i, seed, random);
            assertTrue(Math.max(Math.max(Math.abs(p.x()), Math.abs(p.y())), Math.abs(p.z())) < .5);
            cells.set((int)(4 * p.x() + 2) + 4 * (int)(4 * p.y() + 2) + 16 * (int)(4 * p.z() + 2));
         }
         assertEquals(64, cells.cardinality());
      }
   }
}
