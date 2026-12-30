package io.github.omegau371.trueimpact.physics;

import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PenetrationTest {
   private static RigidMotion motion(double x, double y, double z) {
      return new RigidMotion(0, 0, 0, x, y, z, 0, 100, 0);
   }

   @Test void floorWallAndCeilingUseTheInwardSideOfTheStruckFace() {
      assertEquals(49, Penetration.struckCell(50, -1));
      assertEquals(50, Penetration.struckCell(50, 1));
      assertEquals(50, Penetration.struckCell(50.01, 0));
      assertEquals(-28000001, Penetration.struckCell(-28000000, -1));
      assertEquals(-28000000, Penetration.struckCell(-28000000, 1));
   }

   @Test void bothStructuresSpendOneBudgetAndMustAffordTheNextCell() {
      assertTrue(Penetration.affordable(100, 30, 40, 30));
      assertFalse(Penetration.affordable(100, 30, 40, 30.01));
      assertFalse(Penetration.affordable(100, 90, 10, 1));
      assertFalse(Penetration.affordable(100, 0, 0, Double.NaN));
      assertFalse(Penetration.affordable(100, 0, 0, 0));
      assertFalse(Penetration.affordable(Double.POSITIVE_INFINITY, 0, 0, 1));
   }

   @Test void obliqueStrikePreservesAllOfTheSolversTangent() {
      var path = Penetration.approach(motion(6, 8, 0), 3, 4, 0);
      assertNotNull(path);
      assertEquals(10, path.incoming(), 1e-10);
      assertEquals(250, path.budget(5, 9000, 10000), 1e-10);
      var change = path.restore(true, 5, 90, 30, 4, -3, 2);
      assertNotNull(change);
      assertEquals(3.6, change.x(), 1e-10);
      assertEquals(4.8, change.y(), 1e-10);
      assertEquals(0, change.z(), 1e-10);
      assertEquals(6, change.target(), 1e-10);
      assertEquals(0, 4 * change.x() - 3 * change.y(), 1e-10);
   }

   @Test void noThrustFromPureRotationSeparationOrAnUnbrokenBarrier() {
      assertNull(Penetration.approach(motion(0, 0, 0), 1, 0, 0));
      assertNull(Penetration.approach(motion(-10, 3, 0), 1, 0, 0));
      assertNull(Penetration.approach(motion(5, 6, 7), 0, 0, 0));
      assertNull(Penetration.approach(motion(5, 6, 7), Double.NaN, 0, 0));
      assertNull(Penetration.approach(null, 0, -1, 0));
      var path = Penetration.approach(motion(20, -9, 5), 0, -1, 0);
      assertNotNull(path);
      assertNull(path.restore(false, 4, 2000, 30, 10, 0, 4));
      assertNull(path.restore(true, 4, 0, 30, 10, 0, 4));
      assertNull(path.restore(true, 4, 2000, 30, 10, -11, 4));
      assertNull(path.restore(true, 4, 2000, 30, 10, Double.NaN, 4));
      assertEquals(-9, path.restore(true, 4, 2000, 30, 10, 0, 4).y());
      assertEquals(-3, path.restore(true, 4, 2000, 3, 10, 0, 4).y());
   }

   @Test void randomizedObliqueImpactsRespectNormalWorkAndDirection() {
      var random = new Random(4712);
      for (int i = 0; i < 20000; i++) {
         double x = random.nextDouble(-1, 1);
         double y = random.nextDouble(-1, 1);
         double z = random.nextDouble(-1, 1);
         var path = Penetration.approach(motion(20*x,20*y,20*z), x,y,z);
         assertNotNull(path);
         double m = random.nextDouble(0.1, 5000);
         double work = random.nextDouble(1, 50000);
         var change = path.restore(true, m, work, 30, 0, 0, 0);
         assertNotNull(change);
         double speed = change.target();
         assertTrue(speed <= path.incoming() && speed <= 30);
         assertTrue(0.5 * m * speed * speed <= work + 1e-8);
         assertEquals(0, y * change.z() - z * change.y(), 1e-10);
         assertEquals(0, z * change.x() - x * change.z(), 1e-10);
         assertEquals(0, x * change.y() - y * change.x(), 1e-10);
      }
   }
}
