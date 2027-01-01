package io.github.omegau371.trueimpact.client;

import java.util.Random;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FragmentLandingTest {
   private static final int[][] FACES = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
   private static final float EPS = 1e-5F;

   @Test void theLowestEdgeTracksTheBoxFootThroughTheLastStepAndRebound() {
      var random = new Random(414);
      for (boolean link : new boolean[]{false, true}) {
         for (int i = 0; i < 120; i++) {
            var camera = new Quaternionf().rotationYXZ(random.nextFloat() * 6, random.nextFloat() * 3 - 1.5F, 0);
            float roll = random.nextFloat() * 6;
            var contact = new FragmentLanding(camera, roll, 0.12F, 0, 1, 0, i % 3, random.nextFloat(), link);
            for (float part : new float[]{0, 0.25F, 0.5F, 0.99F, 1}) {
               var q = new Quaternionf(camera).rotateZ(roll + 0.12F * (part - 1));
               float extent = FragmentLanding.floorHeight(q, link);
               assertEquals(contact.height(q), extent, EPS);
               float low = Float.MAX_VALUE;
               for (float x : new float[]{-1, 1}) for (float y : new float[]{-1, 1}) {
                  var corner = new Vector3f(link ? x * (x < 0 ? 2F / 3 : 1F / 3) : x, link ? y * 2F / 3 : y, 0);
                  low = Math.min(low, q.transform(corner).y);
               }
               assertEquals(0, extent + low, EPS);
               if (part == 1) {
                  contact.advance(0);
                  assertEquals(extent, contact.height(contact.frame), EPS);
               }
            }
         }
      }
   }

   @Test void oneFlatChoiceAndTwoDistinctSlopesEvenLookingStraightAtTheSurface() {
      for (int[] face : FACES) {
         var n = new Vector3f(face[0], face[1], face[2]);
         var camera = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), n);
         for (int third = 0; third < 3; third++) {
            var landing = new FragmentLanding(camera, 1.2F, -0.07F, face[0], face[1], face[2],
               third, third == 1 ? 0 : 1, false);
            assertEquals(third == 0, landing.rest.flat());
            assertEquals(Math.cos(Math.toRadians(third == 0 ? 0 : third == 1 ? 12 : 72)),
               Math.abs(landing.rest.normal().dot(n)), EPS);
         }
      }
   }

   @Test void startsAtTheActualRollAndEndsAtRestOnEitherSideWithoutPenetrating() {
      Random r = new Random(418);
      for (int[] face : FACES) {
         var n = new Vector3f(face[0], face[1], face[2]);
         for (int i = 0; i < 300; ++i) {
            boolean link = i % 2 == 0;
            var camera = new Quaternionf().rotationYXZ(6.28F * r.nextFloat(), 3.14F * r.nextFloat() - 1.57F, 0);
            float roll = r.nextFloat() * 40 - 20;
            var prev = new Quaternionf(camera).rotateZ(roll);
            var landing = new FragmentLanding(camera, roll, r.nextFloat() - 0.5F,
               face[0], face[1], face[2], i % 3, r.nextFloat(), link);
            assertEquals(i % 3 == 0, landing.rest.flat());
            for (int j = 0; j <= 30; j++) {
               landing.advance(j / 6F);
               var q = landing.frame;
               if (j == 0) assertEquals(1, Math.abs(q.dot(prev)), EPS);
               assertTrue(Math.abs(q.dot(prev)) > Math.cos(Math.toRadians(4)));
               float height = j == 30 ? landing.rest.rise() : landing.height(q);
               float lowest = Float.MAX_VALUE;
               for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2) {
                  float u = link ? (x < 0 ? -2F / 3 : 1F / 3) : x;
                  float v = link ? y * (2F / 3) : y;
                  lowest = Math.min(lowest, n.dot(q.transform(new Vector3f(u, v, 0))) + height);
               }
               assertEquals(0, lowest, EPS);
               prev.set(q);
            }
            assertEquals(1, Math.abs(landing.frame.dot(landing.rest.facing())), EPS);
         }
      }
   }

   @Test void signedSpinCoastsInsteadOfRerollingAtContact() {
      for (float spin : new float[]{-0.12F, 0, 0.12F}) {
         var landing = new FragmentLanding(new Quaternionf(), 0, spin, 0, 0, 1, 0, 0, false);
         float prior = 0, speed = Math.abs(spin);
         for (int i = 1; i <= FragmentLanding.TICKS; i++) {
            landing.advance(i);
            float angle = 2 * (float)Math.atan2(landing.frame.z, landing.frame.w);
            assertTrue((angle - prior) * spin >= 0);
            assertTrue(Math.abs(angle - prior) <= speed + EPS);
            speed = Math.abs(angle - prior);
            prior = angle;
         }
      }
   }

   @Test void solidFallbackAndCharcoalSettleButFilmsSparksAndWispsDoNot() {
      assertTrue(FragmentLanding.applies(null));
      assertTrue(FragmentLanding.applies(DebrisKind.UTIL_CHAR));
      assertFalse(FragmentLanding.applies(DebrisKind.SPARK));
      assertFalse(FragmentLanding.applies(DebrisKind.SOUL));
      for (var kind : DebrisKind.values()) {
         if (WallFilm.of(kind) != null) assertFalse(FragmentLanding.applies(kind));
      }
   }
}
