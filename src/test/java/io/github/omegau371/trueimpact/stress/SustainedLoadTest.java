package io.github.omegau371.trueimpact.stress;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SustainedLoadTest {
   @Test void noFatigueBelowCapacityEvenAfterAnHour() {
      var load = new SustainedLoad();
      for (long tick = 0; tick <= 72000; tick += 5) {
         assertEquals(0, load.sample("root", 1.0, tick, 5));
      }
   }

   @Test void transientAndDuplicateSamplesCannotBreakABlock() {
      var load = new SustainedLoad();
      assertEquals(0, load.sample("root", 20, 0, 10));
      assertEquals(0, load.sample("root", 20, 10, 10));
      assertEquals(0, load.sample("root", 20, 10, 10));
      assertEquals(0.4, load.sample("root", 20, 20, 10));
      assertEquals(0.4, load.sample("root", 20, 20, 10));
      assertEquals(0.8, load.sample("root", 20, 30, 10));
      assertEquals(1, load.sample("root", 20, 40, 10));
   }

   @Test void movingSupportChangingMaterialOrMissingAnObservationRestartsTheClock() {
      var load = new SustainedLoad();
      for (long tick : new long[]{0, 10, 20}) load.sample("glass", 2, tick, 10);
      assertEquals(0, load.sample("oak", 2, 30, 10));
      assertEquals(0, load.sample("oak", 2, 40, 10));
      assertEquals(0.25, load.sample("oak", 2, 50, 10));
      assertEquals(0, load.sample("oak", 2, 100, 10));
      assertEquals(0, load.sample("oak", 2, 110, 10));
      assertEquals(0, load.sample(null, 2, 120, 10));
      assertEquals(0, load.sample("oak", 2, 130, 10));
      assertEquals(0, load.sample("oak", Double.NaN, 140, 10));
   }

   @Test void ratesFollowTimeAfterSettlingAndUnloadingRelievesStress() {
      for (int interval : new int[]{5, 10, 20}) {
         var load = new SustainedLoad();
         for (int tick = 0; tick <= 40; tick += interval) load.sample(1, 1.5, tick, interval);
         assertEquals(0.5, load.sample(1, 1.5, 40+interval, interval), 1e-10);
         assertEquals(0, load.sample(1, 0.8, 40+interval*2, interval));
      }
   }
}
