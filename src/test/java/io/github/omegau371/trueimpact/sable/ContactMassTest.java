package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.observation.BodyType;
import io.github.omegau371.trueimpact.observation.SnapshotPhase;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContactMassTest {
   private static final double MASS = 7.5;
   private static final double IYY = MASS * (225 + 1) / 12;

   private static double[] velocity(double vx, double vy, double vz, double spin) {
      return ContactMass.capture(vx,vy,vz, 0,spin,0, 6 / MASS,1 / IYY,1 / IYY, 0,0,0);
   }

   private static BodySnapshot beam(int id, double yaw) {
      return new BodySnapshot(42, 3, SnapshotPhase.POST_STEP, BodyType.ACTIVE_SUBLEVEL, id,
         MASS, true, 20481032.5, 128.5, 20481032.5, 224.5, 53.3, -367.5,
         0, Math.sin(yaw * 0.5), 0, Math.cos(yaw * 0.5), 0, 0, 0, 20481032, 128, 20481032,
         true, 0, 0, 0, 0, 0, 0);
   }

   @Test void spinningBeamCannotSpendMoreThanItsRotationalKineticEnergy() {
      // Replay the 15 x 1 x 1 spruce beam with a transverse wall normal. The old
      // full-mass estimate at the tip exceeded 960 J with under 374 J of spin.
      double spin = 2.2794168;
      double yaw = 2 * Math.asin(0.1477354);
      var body = beam(1, yaw);
      double[] before = velocity(0,-1.09384,0,spin);
      var hit = DrivingProtection.terrain(body, before, 7.5,-0.5,-0.5, 0,0,-1, 2);
      assertNotNull(hit);
      double x = 7.5 * Math.cos(yaw) - 0.5 * Math.sin(yaw);
      double oldEnergy = 0.5 * MASS * spin * spin * x * x;
      assertTrue(oldEnergy > 960);
      double work = 0.5 * MASS * hit.energySpeedSq();
      assertTrue(work > 0 && work < 0.5 * IYY * spin * spin);
      assertNull(DrivingProtection.terrain(body, before, 7.5,-0.5,-0.5, 0,0,1, 2));
      assertNull(DrivingProtection.terrain(body, before, -7.5,-0.5,0.5, 0,0,-1, 2));
   }

   @Test void translationAcrossAFlatSupportKeepsItsFullBudget() {
      var before = velocity(12,-5,0,0);
      for (double x : new double[]{0, 7.5, -7.5}) {
         var hit = DrivingProtection.terrain(beam(1, 0), before, x,-0.5,0, 0,-1,0, 2);
         assertNotNull(hit);
         assertEquals(25, hit.energySpeedSq(), 1e-10);
      }
   }

   @Test void singularOrMissingInertiaCannotJustifyAddedRotationalWork() {
      for (double invalid : new double[]{0, Double.NaN, -1, Double.POSITIVE_INFINITY}) {
         var before = ContactMass.capture(0,0,0, 0,2,0, 1,invalid,1, 0,0,0);
         assertNull(DrivingProtection.terrain(beam(1, 0), before, 7.5,0,0, 0,0,-1, 2));
         before[2] = -3;
         var hit = DrivingProtection.terrain(beam(1, 0), before, 7.5,0,0, 0,0,-1, 2);
         assertNotNull(hit);
         assertEquals(9, hit.energySpeedSq(), 1e-9);
      }
   }

   @Test void relativeNormalMassIncludesBothArmsAndIgnoresCommonDrift() {
      var a = beam(1, 0);
      var b = beam(2, 0);
      double[] data = {1,2,4000, 0,0,-1, 0,0,1, 7,0,0, -7,0,0};
      double[] v = velocity(50,0,0,2);
      var hit = DrivingProtection.evaluate(data, 0, a,b,Map.of(1,v,2,v),2);
      assertNotNull(hit);
      assertEquals(0.5 * 28 * 28 / (2 / MASS + 2 * 49 / IYY), 0.5 * MASS / 2 * hit.energySpeedSq(), 1e-6);
   }

   @Test void randomOrientationsAndEccentricHitsStayWithinAvailableWork() {
      var rng = new Random(127329);
      int impacts = 0;
      for (int i = 0; i < 25000; i++) {
         var body = beam(1, rng.nextDouble(-Math.PI, Math.PI));
         double speed = rng.nextDouble(-5, 5), spin = rng.nextDouble(-5,5);
         var before = velocity(0,0,speed,spin);
         double x = rng.nextDouble(-7.5,7.5), z = rng.nextDouble(-0.5,0.5);
         var hit = DrivingProtection.terrain(body, before, x,0,z, 0,0,-1, 2);
         if (hit == null) continue;
         impacts++;
         double work = 0.5 * MASS * hit.energySpeedSq();
         assertTrue(work > 0 && work <= 0.5 * (MASS*speed*speed + IYY*spin*spin) + 1e-7);
      }
      assertTrue(impacts > 5000);
   }
}
