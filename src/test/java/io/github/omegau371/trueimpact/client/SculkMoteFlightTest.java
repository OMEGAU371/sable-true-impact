package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SculkMoteFlightTest {
   @Test void impactDecaysIntoASlowAscendingCurlEvenWhenStruckDownward() {
      for (double y : new double[]{-5, 0, 5}) {
         var flight = SculkMoteFlight.launch(new FragmentMotion(3, y, 4), 0.6, 0.18);
         assertEquals(0.03, flight.kick().x(), 1e-9);
         assertEquals(0.04, flight.kick().z(), 1e-9);
         double height = 0;
         for (int tick = 0; tick < 80; tick++) {
            var v = flight.step(tick);
            assertTrue(v.y() > 0 && v.y() < 0.043);
            assertTrue(Math.hypot(v.x(), v.z()) < (tick < 20 ? 0.063 : 0.013));
            height += v.y();
         }
         assertTrue(height > 0.7 && height < 1.1);
      }
   }

   @Test void stillAirAllowsDriftAndIndividualPulsePhases() {
      var a = SculkMoteFlight.launch(FragmentMotion.STILL, Math.PI / 2, 0.18);
      var b = SculkMoteFlight.launch(FragmentMotion.STILL, -Math.PI / 2, 0.18);
      assertTrue(a.step(0).z() > 0 && a.step(30).z() < 0);
      assertEquals(1, a.pulse(0));
      assertEquals(0, b.pulse(0));
      for (int tick = 1; tick <= 80; tick++) {
         assertEquals(1, a.pulse(tick) + b.pulse(tick), 1e-6F);
         assertTrue(Math.abs(a.pulse(tick) - a.pulse(tick - 1)) < 0.1);
      }
   }

   @Test void brightnessEnvelopeFadesWithoutAFlashAtExpiry() {
      assertEquals(1, SculkMoteFlight.fade(0.65F));
      assertEquals(0.5F, SculkMoteFlight.fade(0.825F), 1e-6F);
      assertEquals(0, SculkMoteFlight.fade(1));
      for (int i = 1; i <= 100; i++) {
         assertTrue(SculkMoteFlight.fade(i / 100F) <= SculkMoteFlight.fade((i - 1) / 100F));
      }
   }
}
