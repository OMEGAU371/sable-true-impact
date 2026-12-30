package io.github.omegau371.trueimpact.physics;

import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FragmentMotionTest {
   @Test
   void terrainNeverInheritsTheStrikersSpeed() {
      assertEquals(FragmentMotion.STILL, FragmentMotion.inherit(false, 20, -15, 12));
      var source = FragmentMotion.inherit(true, 20, -15, 12);
      assertEquals(1, source.x(), 1.0e-12);
      assertEquals(-0.75, source.y(), 1.0e-12);
      assertEquals(0.6, source.z(), 1.0e-12);
   }

   @Test
   void rotationContributesTangentialMotionEvenWhenTheBodyHasJustStopped() {
      // Feed two pre-impact contact velocities at radii 1 and 6, angular speed 3 rad/s.
      var root = FragmentMotion.inherit(true, 3, 0, 0);
      var tip = FragmentMotion.inherit(true, 18, 0, 0);
      for (int i = 0; i < 200; i++) {
         var slow = root.spray(FragmentMotion.UP, 0.12, new Random(i));
         var fast = tip.spray(FragmentMotion.UP, 0.12, new Random(i));
         assertEquals(0.75, fast.x() - slow.x(), 1.0e-12);
         assertEquals(slow.y(), fast.y());
         assertEquals(slow.z(), fast.z());
         // A chip does not query the source again. Its forward speed survives the next free tick.
         assertEquals(fast.x() * 0.98, FragmentMotion.rebound(fast.x(), fast.x(), 0.2));
      }
   }

   @Test
   void localSprayStaysOutwardBoundedAndLaterallyUnbiasedAcrossNormals() {
      Random rng = new Random(24);
      for (int index = 0; index < 40; index++) {
         FragmentMotion n = switch (index) {
            case 0 -> FragmentMotion.UP;
            case 1 -> new FragmentMotion(1, 0, 0);
            case 2 -> new FragmentMotion(0, 0, -1);
            default -> new FragmentMotion(rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian()).unitOrUp();
         };
         double tx = 0, ty = 0, tz = 0;
         for (int i = 0; i < 5000; i++) {
            var v = FragmentMotion.STILL.spray(n, 0.2, rng);
            double out = v.x() * n.x() + v.y() * n.y() + v.z() * n.z();
            assertTrue(out > 0 && out <= 0.2);
            assertTrue(v.lengthSquared() <= 0.08);
            tx += v.x() - out * n.x();
            ty += v.y() - out * n.y();
            tz += v.z() - out * n.z();
         }
         assertTrue(Math.sqrt(tx * tx + ty * ty + tz * tz) / 5000 < 0.008);
      }
   }

   @Test
   void bounceCannotCreateEnergyAndSmallImpactsSettle() {
      Random rng = new Random(0x51);
      for (int i = 0; i < 10_000; i++) {
         double incident = rng.nextDouble(-2.0, 2.0);
         double actual = incident * rng.nextDouble();
         double bounced = FragmentMotion.rebound(incident, actual, rng.nextDouble(0.06, 0.42));
         assertTrue(incident * bounced <= 0);
         assertTrue(Math.abs(bounced) < Math.abs(incident));
      }
      assertEquals(0, FragmentMotion.rebound(-11.0 / 400, 0, 0.42));
   }

   @Test
   void nonFiniteAndExtremeInputsDoNotCreateEnormousSweptBoxes() {
      assertEquals(FragmentMotion.STILL, FragmentMotion.inherit(true, 0, Double.NaN, 0));
      assertEquals(FragmentMotion.UP, FragmentMotion.STILL.unitOrUp());
      assertEquals(FragmentMotion.UP, new FragmentMotion(1, Double.POSITIVE_INFINITY, 2).unitOrUp());
      var velocity = FragmentMotion.inherit(true, 300_000, -400_000, 0);
      assertEquals(4, velocity.lengthSquared(), 1.0e-12);
      assertEquals(-0.75, velocity.x() / velocity.y(), 1.0e-12);
   }
}
