package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImpactParticleBudgetTest {
   private static int crash(ImpactParticleBudget budget, long tick, long frame, int quality,
                            int fps, int distance, int burstLimit) {
      // Full extended packet viewed from the house demonstration camera.
      return budget.takeImpact(tick, frame, quality, fps, distance * distance, .6,
         true, false, true, 96, 48, FragmentVolume.FULL, ParticleSettings.Density.DEFAULT, burstLimit, true);
   }

   @Test
   void aLargeCrashSharesTheBurstAcrossAllSourcesAndBothClocks() {
      var budget = new ImpactParticleBudget();
      int cap = ParticleSettings.DEFAULT.burstLimit();
      budget.beginFrame(1);
      for (int i = 0; i < 96; i++) {
         assertEquals(cap / 96, crash(budget, 1, 1, 48, 60, 18, cap));
      }
      assertEquals(cap, budget.peak());
      budget.beginFrame(2);
      assertEquals(0, crash(budget, 1, 2, 48, 60, 18, cap));
      for (int i = 0; i < 96; i++) {
         assertEquals(cap / 96, crash(budget, 2, 2, 48, 60, 18, cap));
      }
      assertEquals(0, crash(budget, 3, 2, 48, 60, 18, cap));
      assertEquals(0, budget.takeImpact(3, 2, 48, 120, 1, 1, true, false, true, 1));
   }

   @Test
   void vanillaQualityDistanceAndSlowFramesStillLimitDenseCrashes() {
      for (int[] trial : new int[][]{
         // quality, fps, distance, expected allowance for the packet
         {48, 60, 24, 768}, {48, 44, 18, 384}, {16, 60, 18, 16},
         {0, 60, 18, 0}, {48, 60, 25, 24}, {48, 60, 49, 0}
      }) {
         var budget = new ImpactParticleBudget();
         int sum = 0;
         for (int i = 0; i < 96; i++) sum += crash(budget, 1, 1, trial[0], trial[1], trial[2], 768);
         assertEquals(trial[3], sum);
      }
   }

   @Test
   void aCustomBurstLimitRoundsWithoutLosingSlotsOrChargingThinBlocksForFullCubes() {
      var budget = new ImpactParticleBudget();
      int granted = 0;
      for (int i = 0; i < 96; i++) {
         int share = crash(budget, 1, 1, 48, 60, 18, 197);
         assertEquals(i < 5 ? 3 : 2, share);
         granted += share;
      }
      assertEquals(197, granted);
      budget.beginFrame(2);
      assertEquals(1, budget.takeImpact(2, 2, 48, 60, 324, 1, true, false, true, 96,
         1, FragmentVolume.voxels(1), ParticleSettings.Density.FANCY, 197, true));
      assertEquals(3, crash(budget, 2, 2, 48, 60, 18, 197));
   }

   private static int singleBreak(int limit, int fps, double distanceSquared, double power) {
      return new ImpactParticleBudget().takeImpact(1, 1, limit, fps, distanceSquared, power, true, false, true, 1);
   }

   @Test
   void densityOnlyIncreasesForHealthyNearbyBreaksOnAll() {
      assertEquals(12, singleBreak(48, 90, 144, 0));
      assertEquals(18, singleBreak(48, 90, 144, 0.5));
      assertEquals(24, singleBreak(48, 90, 144, 1));
      assertEquals(16, singleBreak(48, 89, 144, 1));
      assertEquals(8, singleBreak(48, 45, 144, 0));
      assertEquals(6, singleBreak(48, 44, 144, 1));
      assertEquals(12, singleBreak(48, 0, 144, 1));
      assertEquals(6, singleBreak(16, 144, 144, 1));
      assertEquals(0, singleBreak(0, 144, 144, 1));
      assertEquals(6, singleBreak(48, 144, Math.nextUp(144.0), 1));
      assertEquals(2, singleBreak(48, 144, 48 * 48, 1));
      assertEquals(0, singleBreak(48, 144, 49 * 49, 1));
      assertEquals(0, singleBreak(48, 144, 4, Double.NaN));
   }

   @Test
   void strongPacketsSplitBothDensityTiersWithoutStarvingTheLastBlock() {
      for (int fps : new int[]{60, 90}) {
         int cap = fps == 90 ? 72 : 48;
         for (int sources = 3; sources <= 12; sources++) {
            var budget = new ImpactParticleBudget();
            for (int i = 0; i < sources; i++) {
               int share = cap / sources + (i < cap % sources ? 1 : 0);
               assertEquals(share, budget.takeImpact(1, 1, 48, fps, 4, 1, true, false, true, sources));
            }
            assertEquals(cap, budget.peak());
            assertEquals(0, budget.takeImpact(1, 1, 48, fps, 4, 1, true, false, true, 1));
         }
      }
   }

   @Test
   void settingsChangesAndCatchUpTicksCannotRefillTheCloseBreakAllowance() {
      var budget = new ImpactParticleBudget();
      budget.beginFrame(1);
      assertEquals(2, budget.takeImpact(1, 1, 48, 144, 4, 1, false, true, true, 1));
      assertEquals(8, budget.takeImpact(1, 1, 48, 144, 4, 1, false, false, true, 1));
      assertEquals(6, budget.takeImpact(1, 1, 16, 144, 4, 1, true, false, true, 1));
      assertEquals(0, budget.takeImpact(1, 1, 16, 144, 4, 1, true, false, true, 1));
      assertEquals(24, budget.takeImpact(1, 1, 48, 144, 4, 1, true, false, true, 1));
      assertEquals(8, budget.take(1, 1, 48, 144, 4, 12, true, false));
      assertEquals(0, budget.takeImpact(1, 1, 48, 60, 4, 1, true, false, true, 1));
      budget.beginFrame(2);
      assertEquals(24, budget.takeImpact(1, 2, 48, 144, 4, 1, true, false, true, 1));
      assertEquals(0, budget.takeImpact(1, 2, 48, 144, 4, 1, true, false, true, 1));
      for (int tick = 2; tick <= 4; tick++) {
         assertEquals(tick < 4 ? 24 : 0, budget.takeImpact(tick, 2, 48, 144, 4, 1, true, false, true, 1));
      }
      assertEquals(72, budget.peak());
   }

   @Test
   void stalledFramesDisableTheBoostUntilRecoveryEvenWithHighReportedFps() {
      var budget = new ImpactParticleBudget();
      budget.beginFrame(1);
      long now = 50_000_001L;
      assertEquals(6, budget.takeImpact(1, now, 48, 144, 4, 1, true, false, true, 1));
      budget.beginFrame(now);
      for (int i = 0; i <= 50; i++) {
         budget.beginFrame(now);
         assertEquals(i < 50 ? 6 : 24, budget.takeImpact(i + 2, now, 48, 144, 4, 1, true, false, true, 1));
         now += 10_000_000L;
      }
   }

   @Test
   void manyRenderFramesDoNotRefillTheSameTickAndCatchUpTicksCannotFloodOneFrame() {
      var budget = new ImpactParticleBudget();
      long now = 1;
      for (int tick = 0; tick < 1000; tick++) {
         int count = 0;
         for (int packet = 0; packet < 100; packet++) {
            if (packet % 25 == 0) budget.beginFrame(now += 8_000_000L);
            count += budget.take(tick, now, 48, 144, 4, 7, true, false);
         }
         assertEquals(48, count);
      }
      budget.beginFrame(++now);
      int caughtUp = 0;
      for (int tick = 1000; tick < 1100; tick++) {
         caughtUp += budget.take(tick, now, 48, 144, 4, 12, true, false);
      }
      assertEquals(48, caughtUp);
      assertEquals(48, budget.peak());
   }

   @Test
   void minimalDecreasedAndDistanceCutoffAreHardLimits() {
      var budget = new ImpactParticleBudget();
      assertEquals(0, budget.take(1, 1, 0, 144, 4, 10, true, false));
      assertEquals(0, budget.take(1, 1, 48, 144, 49 * 49, 10, true, false));
      assertEquals(0, budget.take(1, 1, 48, 144, Double.NaN, 10, true, false));
      int emitted = 0;
      for (int i = 0; i < 10_000; i++) emitted += budget.take(1, 1, 16, 144, 4, 12, true, false);
      assertEquals(16, emitted);
   }

   @Test
   void farHitsAndScrapesLeaveRoomForNearbyFracture() {
      var budget = new ImpactParticleBudget();
      int trails = 0, far = 0, close = 0;
      for (int i = 0; i < 20; i++) trails += budget.take(1, 1, 48, 144, 4, 12, false, true);
      for (int i = 0; i < 20; i++) far += budget.take(1, 1, 48, 144, 25 * 25, 12, true, false);
      for (int i = 0; i < 20; i++) close += budget.take(1, 1, 48, 144, 4, 12, true, false);
      assertTrue(trails > 0 && trails <= 16);
      assertTrue(far > 0 && trails + far <= 24);
      assertEquals(24, close);
   }

   @Test
   void aSlowFrameCutsTheNextHalfSecondWithoutPermanentlySuppressingParticles() {
      var budget = new ImpactParticleBudget();
      long now = 1;
      budget.beginFrame(now);
      budget.beginFrame(now += 51_000_000L);
      for (int tick = 0; tick <= 55; tick++) {
         budget.beginFrame(now);
         int total = 0;
         for (int i = 0; i < 12; i++) total += budget.take(tick, now, 48, 110, 4, 12, true, false);
         assertEquals(tick < 50 ? 24 : 48, total);
         now += 10_000_000L;
      }
      budget.beginFrame(now);
      assertEquals(1, budget.take(70, now, 48, 20, 4, 2, false, true));
   }
}
