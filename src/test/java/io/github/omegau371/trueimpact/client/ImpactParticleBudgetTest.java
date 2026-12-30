package io.github.omegau371.trueimpact.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImpactParticleBudgetTest {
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
