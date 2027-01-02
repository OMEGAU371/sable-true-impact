package io.github.omegau371.trueimpact.client;

import java.util.List;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.FragmentSurface.*;
import static org.junit.jupiter.api.Assertions.*;

class FragmentSurfaceTest {
   private static final List<FragmentSurface> SURFACES = List.of(STONE, ICE, BLUE_ICE, SLIME, HONEY, SOFT);
   private static final double GRAVITY = 0.04;

   @Test
   void ordinaryGroundPreservesDifferencesBetweenSources() {
      double ordinary = STONE.rebound(0.8, 0.25, GRAVITY);
      double elastic = STONE.rebound(0.8, 0.85, GRAVITY);
      assertTrue(ordinary > 0 && elastic > ordinary);
      assertTrue(STONE.retention(0.2) > STONE.retention(0.8));
   }

   @Test
   void softGroundDampsBothTheBounceAndTheSlide() {
      for (double bounce : new double[]{0.25, 0.85}) {
         assertTrue(SOFT.rebound(0.8, bounce, GRAVITY) < STONE.rebound(0.8, bounce, GRAVITY));
      }
      assertTrue(SOFT.retention(0.5) < STONE.retention(0.5));
   }

   @Test
   void honeyStopsEvenAHighlyElasticSlipperyFragment() {
      assertTrue(HONEY.adheres());
      assertEquals(0, HONEY.rebound(1.5, 0.9, GRAVITY));
      assertEquals(0, HONEY.retention(0));
      for (var surface : List.of(STONE, ICE, BLUE_ICE, SLIME, SOFT)) assertFalse(surface.adheres());
   }

   @Test
   void slimeCanReturnAnInelasticFragmentButCannotLaunchOneAtRest() {
      assertEquals(0, STONE.rebound(0.6, 0, GRAVITY));
      assertTrue(SLIME.rebound(0.6, 0, GRAVITY) > 0);
      assertEquals(0, SLIME.rebound(0.001, 0.9, GRAVITY));
      // A resting chip only acquires one tick of downward speed before the next contact.
      for (double gravity : new double[]{0.01, GRAVITY, 0.12}) {
         assertEquals(0, SLIME.rebound(gravity, 0.9, gravity));
      }
   }

   @Test
   void repeatedSlimeImpactsEventuallySettle() {
      double speed = 0.8;
      for (int impact = 0; impact < 100 && speed > 0; impact++) {
         double outgoing = SLIME.rebound(speed, 0.85, GRAVITY);
         assertTrue(outgoing >= 0 && outgoing < speed);
         speed = outgoing;
      }
      assertEquals(0, speed);
   }

   @Test
   void onlyIceGlidesAndTheThresholdUsesBothHorizontalComponents() {
      for (var surface : List.of(ICE, BLUE_ICE)) {
         assertFalse(surface.glides(0, Math.nextDown(0.01)));
         assertTrue(surface.glides(-0.01, 0));
         assertTrue(surface.glides(0, 0.01));
         assertTrue(surface.glides(0.008, -0.008));
         assertFalse(surface.glides(-0.006, 0.006));
      }
      for (var surface : List.of(STONE, SLIME, HONEY, SOFT)) assertFalse(surface.glides(1, 1));
   }

   @Test
   void solidChipsCanSkidAfterTheirLastBounceAndStopOnRoughGround() {
      assertEquals(0, STONE.rebound(0.12, 0.1, GRAVITY));
      for (var surface : List.of(STONE, WOOD, METAL, SOFT, SLIME)) {
         assertTrue(surface.skids(0.018, -0.018));
         assertTrue(surface.skids(-0.025, 0));
         assertFalse(surface.skids(0, Math.nextDown(0.025)));
         double speed = 0.4;
         int ticks = 0;
         do {
            speed *= surface.retention(0.5) * 0.98;
            if (++ticks == 20) fail("Skid did not stop on " + surface);
         } while (surface.skids(speed, 0));
         assertTrue(ticks > 1);
      }
      for (var surface : List.of(HONEY, ICE, BLUE_ICE)) assertFalse(surface.skids(1, 1));
   }

   @Test
   void lightFragmentsCanReboundAboveTheirOwnOneTickGravityWithoutBouncingAtRest() {
      double lightGravity = GRAVITY * 0.4;
      assertEquals(0, STONE.rebound(0.15, 0.2, GRAVITY));
      assertEquals(0.03, STONE.rebound(0.15, 0.2, lightGravity), 1e-9);
      assertEquals(0, SLIME.rebound(lightGravity, 0.9, lightGravity));
   }

   @Test
   void blueIceRetainsSpeedLongerButBothIceTypesEventuallyStop() {
      assertTrue(BLUE_ICE.retention(0.5) > ICE.retention(0.5));
      assertTrue(ICE.retention(0.5) > STONE.retention(0.5));
      int iceTicks = glideTicks(ICE);
      assertTrue(iceTicks > 1);
      assertTrue(glideTicks(BLUE_ICE) > iceTicks);
   }

   private static int glideTicks(FragmentSurface surface) {
      double speed = 0.2;
      int ticks = 0;
      while (surface.glides(speed, 0) && ticks < 2000) {
         speed *= surface.retention(0.5);
         ticks++;
      }
      assertTrue(speed >= 0 && speed < 0.01);
      return ticks;
   }

   @Test
   void contactNeverAddsNormalOrTangentialEnergy() {
      for (var surface : SURFACES) {
         for (double coefficient : new double[]{0, 0.2, 0.85, 1}) {
            double retained = surface.retention(coefficient);
            assertTrue(retained >= 0 && retained <= 1);
            for (double incoming : new double[]{0, 0.02, 0.25, 1, 10}) {
               double outgoing = surface.rebound(incoming, coefficient, GRAVITY);
               assertTrue(outgoing >= 0 && outgoing <= incoming);
            }
         }
      }
   }
}
