package io.github.omegau371.trueimpact.physics;

import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FacePressureTest {
   private static final double EPS = 1e-12;

   @Test void alignedOverlapsAndBoundaryTouches() {
      for (int k = 0; k < 4; k++) {
         double angle = k * Math.PI / 2, c = Math.cos(angle), s = Math.sin(angle);
         assertEquals(1, FacePressure.area(0, 0, c, s), EPS);
         assertEquals(0.375, FacePressure.area(-0.25, 0.5, c, s), EPS);
         assertEquals(0, FacePressure.area(0, -1, c, s), EPS);
         assertEquals(0, FacePressure.area(1, 1, c, s), EPS);
      }
   }

   @Test void rotatedOverlapUsesTheActualPolygonAndCorrectYawSign() {
      double q = Math.sqrt(0.5);
      assertEquals(2 * Math.sqrt(2) - 2, FacePressure.area(0, 0, q, q), EPS);
      assertEquals(0, FacePressure.area(0.5 + q, 0, q, q), EPS);
      // The bounding boxes intersect but the two faces do not.
      assertEquals(0, FacePressure.area(1, 1, q, q), EPS);
      // A 3-4-5 rotation clips different triangular caps under reflection.
      assertEquals(1.0 / 12, FacePressure.area(0.9, 0.3, 0.8, 0.6), EPS);
      assertEquals(0.09, FacePressure.area(0.9, 0.3, 0.8, -0.6), EPS);
   }

   @Test void randomYawAndFarCoordinatesPartitionOneSquareBlock() {
      Random rng = new Random(322456);
      for (int i = 0; i < 25000; i++) {
         double theta = rng.nextDouble(-Math.PI, Math.PI), c = Math.cos(theta), s = Math.sin(theta);
         double x = 29_000_000.5 + rng.nextDouble(-0.5, 0.5);
         double z = -29_000_000.5 + rng.nextDouble(-0.5, 0.5);
         double sum = 0;
         for (int ix = -1; ix <= 1; ix++) for (int iz = -1; iz <= 1; iz++) {
            double dx = x - (29_000_000.5 + ix), dz = z - (-29_000_000.5 + iz);
            double area = FacePressure.area(dx, dz, c, s);
            assertTrue(area >= 0 && area <= 1);
            assertEquals(area, FacePressure.area(-dx, -dz, c, s), EPS);
            assertEquals(area, FacePressure.area(dx, -dz, c, -s), EPS);
            sum += area;
         }
         assertEquals(1, sum, EPS);
      }
   }

   @Test void centredAndOffCentreWeightsAreContinuousPositiveAndSymmetric() {
      assertEquals(1, FacePressure.weight(0, 0, 0));
      assertEquals(0.5, FacePressure.weight(1, 0, 2));
      assertEquals(1.0 / 3, FacePressure.weight(3, -3, 18), EPS);
      double mid = FacePressure.weight(0.5, 0.5, 24.5);
      assertEquals(mid, FacePressure.weight(-0.5, -0.5, 24.5));
      assertTrue(mid > FacePressure.weight(1.5, 0.5, 24.5));
      // Move the mass one cell toward the right, keeping the geometric footprint fixed.
      double right = FacePressure.weight(2 - 1, 0, 13);
      double left = FacePressure.weight(-2 - 1, 0, 13);
      assertTrue(right > left && left > 0);
   }

   @Test void rejectedGeometryCannotInjectNanIntoTheBudget() {
      assertEquals(0, FacePressure.area(Double.NaN, 0, 1, 0));
      assertEquals(0, FacePressure.area(0, 0, 0, 0));
      assertEquals(0, FacePressure.area(0, 0, 0, Double.POSITIVE_INFINITY));
      assertEquals(0, FacePressure.weight(0, 0, -1));
      assertEquals(0, FacePressure.weight(0, Double.NaN, 1));
      assertEquals(0, FacePressure.weight(0, 0, Double.POSITIVE_INFINITY));
   }
}
