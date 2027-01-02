package io.github.omegau371.trueimpact.physics;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FragmentImpactTest {
   @Test void fastHitsScaleTheLocalImpulseButLeaveExistingMotionIntact() {
      var spray = new FragmentMotion.Spray(FragmentMotion.UP);
      var carried = new FragmentMotion(.1, -.3, .6);
      for (int i = 0; i < 50; ++i) {
         var slow = spray.impact(FragmentMotion.STILL, .15, .2, new Random(i));
         var fast = spray.impact(FragmentMotion.STILL, .15, .9, new Random(i));
         var v = spray.impact(carried, .15, .9, new Random(i));
         assertTrue(fast.lengthSquared() > slow.lengthSquared() && slow.y() > 0);
         assertEquals(carried.x(), v.x() - fast.x(), 1e-12);
         assertEquals(carried.y(), v.y() - fast.y(), 1e-12);
         assertEquals(carried.z(), v.z() - fast.z(), 1e-12);
      }
   }

   @Test void wallShedsOnBothSidesWithoutUnboundedVelocity() {
      var spray = new FragmentMotion.Spray(new FragmentMotion(1, 0, 0));
      var random = new Random(34);
      int through = 0;
      for (int i = 0; i < 1000; i++) {
         var v = spray.impact(FragmentMotion.STILL, .8, 1, random);
         if (v.x() < 0) through++;
         assertTrue(v.lengthSquared() <= 2 * .62 * .62);
      }
      assertTrue(through > 400 && through < 700);
   }
}
