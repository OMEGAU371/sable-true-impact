package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static org.junit.jupiter.api.Assertions.*;

class RotorMotionTest {
   private static final FragmentMotion HULL = new FragmentMotion(0.26, -0.1, 0.31);

   @Test
   void signedSpeedSurvivesSprayAndHullTranslation() {
      Random random = new Random(181);
      for (var axis : new FragmentMotion[]{FragmentMotion.UP, new FragmentMotion(1, 0, 0),
         new FragmentMotion(0, 0, 1), new FragmentMotion(-3, 2, 1).unitOrUp()}) {
         for (int rpm : new int[]{-1280, -192, -1, 0, 1, 32, 256, 1280}) {
            double speed = rpm * Math.TAU / 1200;
            var rotor = new RotorMotion(axis.scaled(speed), axis);
            assertEquals(speed, rotor.roll, 1e-6);
            for (int n = 0; n < 40; n++) {
               var r = rotor.offset(random);
               var v = rotor.launch(HULL, r, 0.27, random, ParticleSettings.DEFAULT, axis);
               double x = v.x() - HULL.x(), y = v.y() - HULL.y(), z = v.z() - HULL.z();
               double actual = axis.x()*(r.y()*z - r.z()*y) + axis.y()*(r.z()*x - r.x()*z) + axis.z()*(r.x()*y - r.y()*x);
               assertEquals(speed, actual / r.lengthSquared(), 1e-8);
               assertTrue(Math.abs(speed) * Math.sqrt(r.lengthSquared()) <= 2.000001);
            }
         }
      }
   }

   @Test
   void aRealRimAtHighRpmKeepsItsPositionAndBoundsTheAddedSpeed() {
      var rim = new FragmentMotion(0.5, 0, 0);
      for (int sign : new int[]{-1, 1}) {
         var fan = new RotorMotion(FragmentMotion.UP.scaled(sign * 1280 * Math.TAU / 1200), FragmentMotion.UP);
         var velocity = fan.launch(HULL, rim, 0, new Random(1), ParticleSettings.DEFAULT, FragmentMotion.UP);
         assertEquals(HULL.z() - 2 * sign, velocity.z(), 1e-8);
         assertEquals(HULL.x(), velocity.x(), 1e-8);
         assertEquals(HULL, fan.launch(HULL, FragmentMotion.STILL, 0, new Random(2), ParticleSettings.DEFAULT, FragmentMotion.UP));
      }
   }

   @Test
   void cameraSideAffectsOnlyTheBillboard() {
      var front = new RotorMotion(FragmentMotion.UP, FragmentMotion.UP);
      var back = new RotorMotion(FragmentMotion.UP, FragmentMotion.UP.scaled(-1));
      assertEquals(1, front.roll);
      assertEquals(-1, back.roll);
      var r = front.offset(new Random(97));
      assertEquals(front.launch(HULL, r, 0.3, new Random(4), ParticleSettings.DEFAULT, FragmentMotion.UP),
         back.launch(HULL, r, 0.3, new Random(4), ParticleSettings.DEFAULT, FragmentMotion.UP));
   }

   @Test
   void narrowSprayPreservesSpinAndHullMotionEvenAtZeroForce() {
      var rotor = new RotorMotion(FragmentMotion.UP, FragmentMotion.UP);
      var rim = new FragmentMotion(0.4, 0, 0);
      for (double force : new double[]{0, 1, 2}) {
         var options = new ParticleSettings(ParticleSettings.Density.DEFAULT, 1, 0, force, true, true, true, Map.of(), Map.of());
         var v = rotor.launch(HULL, rim, .3, new Random(7), options, FragmentMotion.UP);
         var full = rotor.launch(HULL, rim, .3, new Random(7), ParticleSettings.DEFAULT, FragmentMotion.UP);
         assertTrue(full.x() > HULL.x());
         assertEquals(HULL.x(), v.x(), 1e-9);
         assertEquals(HULL.z() - 0.4, v.z(), 1e-9);
         assertEquals(HULL.y() + force * (full.y() - HULL.y()), v.y(), 1e-9);
      }
   }

   @Test
   void fixedPartsDontBorrowBladeMotion() {
      assertTrue(RotorMotion.turns(Family.FAN, FAN_VANE));
      assertTrue(RotorMotion.turns(Family.MIXER, WHISK));
      assertTrue(RotorMotion.turns(Family.PUMP, IMPELLER));
      assertTrue(RotorMotion.turns(Family.DRILL, DRILL_FLUTE));
      assertFalse(RotorMotion.turns(Family.DRILL, ANDESITE_RIVET));
      assertFalse(RotorMotion.turns(Family.PRESS, PRESS_DIE));
      assertFalse(RotorMotion.turns(Family.PUMP, PIPE_LIP));
      assertFalse(RotorMotion.turns(Family.BELT, RUBBER_STRIP));
   }

   @Test
   void deviceCyclesOnlyContainSolidPartsEvenOnRepeatedBreaks() {
      for (String path : new String[]{"fluid_pipe", "glass_fluid_pipe", "encased_fluid_pipe", "smart_fluid_pipe",
         "mechanical_pump", "fluid_valve", "spout", "basin", "hose_pulley", "fluid_tank", "creative_fluid_tank",
         "item_drain", "portable_fluid_interface", "steam_engine", "steam_whistle"}) {
         var family = Family.identify("create", path);
         assertNotEquals(Family.DEFAULT, family, path);
         assertNotEquals(family, Family.identify("other", path));
         for (int n = 0; n < 24; n++) {
            var part = family.piece(path, n);
            assertNotNull(part, path);
            assertNull(WallFilm.of(part), path);
         }
      }
   }

   @Test
   void emptyCasingsNeverInventGearsOrGlass() {
      for (String path : new String[]{"brass_casing", "copper_casing", "andesite_casing", "sail_frame"}) {
         var family = Family.identify("create", path);
         assertNotEquals(Family.DEFAULT, family);
         for (int n = 0; n < 12; n++) {
            var kind = family.piece(path, n);
            assertNotEquals(GEAR_TOOTH, kind);
            assertNotEquals(SHARD, kind);
            assertNotEquals(CANVAS_STRIP, kind);
         }
      }
   }
}
