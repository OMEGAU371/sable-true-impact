package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SoulFlightTest {
   @Test void onlyBreaksShareTheTwoWispBudgetAndKeepSediment() {
      for (var id : new String[]{"soul_sand", "soul_soil"}) {
         assertTrue(SoulFlight.fromSoil("minecraft", id, true, 2, 0));
         assertTrue(SoulFlight.fromSoil("minecraft", id, true, 20, 1));
         assertFalse(SoulFlight.fromSoil("minecraft", id, true, 20, 2));
         assertFalse(SoulFlight.fromSoil("minecraft", id, true, 1, 0));
         assertFalse(SoulFlight.fromSoil("minecraft", id, false, 10, 0));
         assertFalse(SoulFlight.fromSoil("other", id, true, 10, 0));
      }
      for (var id : new String[]{"sand", "dirt", "soul_torch", "soul_campfire"})
         assertFalse(SoulFlight.fromSoil("minecraft", id, true, 10, 0));
   }

   @Test void evenADownwardSlamLeavesTheWispRisingWhileSolidChipsKeepTheirWeight() {
      assertEquals(DebrisKind.SOUL, DebrisKind.Family.SCULK.piece("sculk", 0));
      var chip = DebrisKind.Family.SCULK.piece("sculk", 1);
      assertEquals(DebrisKind.SCULK_CHIP, chip);
      assertTrue(chip.weight > 0);
      for (double y : new double[]{-4, 0, 4}) {
         var flight = SoulFlight.launch(new FragmentMotion(3, y, 4), 0.7);
         assertEquals(0.06, Math.hypot(flight.kick().x(), flight.kick().z()), 1e-8);
         double height = 0;
         for (int tick = 0; tick < 44; tick++) {
            var v = flight.step(tick);
            assertTrue(v.y() > 0 && v.y() < 0.1);
            assertTrue(Math.hypot(v.x(), v.z()) <= (tick < 20 ? 0.075 : 0.015));
            height += v.y();
         }
         assertTrue(height > 1.8 && height < 2.5);
      }
   }

   @Test void driftContinuesWithoutAnImpulseAndOpacityFadesSmoothly() {
      var flight = SoulFlight.launch(FragmentMotion.STILL, 0);
      assertTrue(flight.step(0).x() > 0);
      assertTrue(flight.step(16).x() < 0);
      assertEquals(1, SoulFlight.opacity(0));
      assertEquals(1, SoulFlight.opacity(0.4F));
      assertEquals(0.5F, SoulFlight.opacity(0.7F), 1e-6F);
      assertEquals(0, SoulFlight.opacity(1));
      for (int i = 1; i <= 100; i++) {
         assertTrue(SoulFlight.opacity(i / 100F) <= SoulFlight.opacity((i - 1) / 100F));
      }
   }
}
