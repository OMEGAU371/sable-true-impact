package io.github.omegau371.trueimpact.client;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModelGridTest {
   private static void box(ModelGrid g, int x, int y, int z, int right, int top, int far) {
      double[] lo = {x, y, z}, hi = {right, top, far};
      for (int axis = 0; axis < 3; axis++) {
         for (int sign : new int[]{-1, 1}) {
            var a = lo.clone();
            if (sign > 0) a[axis] = hi[axis];
            var b = a.clone();
            var d = a.clone();
            b[(axis + 1) % 3] = hi[(axis + 1) % 3];
            d[(axis + 2) % 3] = hi[(axis + 2) % 3];
            g.face(axis, sign, a, b, d, null);
         }
      }
   }

   @Test void overlappingRailsOnlyCountOnceAndLeaveTwoOpenings() {
      var g = new ModelGrid();
      box(g, 6, 0, 6, 10, 16, 10);
      box(g, 0, 6, 7, 16, 9, 9);
      box(g, 0, 12, 7, 16, 15, 9);
      var cells = g.solid();
      assertEquals(256 + 2 * 12 * 3 * 2, cells.length);
      var random = new Random(45);
      int inRails = 0;
      for (int i = 0; i < 20000; i++) {
         var sample = ModelGrid.sample(cells, random);
         double x = sample.x() * 16 + 8, y = sample.y() * 16 + 8, z = sample.z() * 16 + 8;
         if (x >= 6 && x < 10) {
            assertTrue(z > 6 && z < 10);
         } else {
            assertTrue(z > 7 && z < 9 && (y > 6 && y < 9 || y > 12 && y < 15));
            inRails++;
         }
      }
      assertEquals(0.36, inRails / 20000.0, 0.02);
   }

   @Test void hollowContainerDoesNotBecomeABoundingBox() {
      var g = new ModelGrid();
      box(g, 0, 0, 0, 16, 2, 16);
      box(g, 0, 0, 0, 2, 16, 16);
      box(g, 14, 0, 0, 16, 16, 16);
      box(g, 0, 0, 0, 16, 16, 2);
      box(g, 0, 0, 14, 16, 16, 16);
      assertEquals(4096 - 12 * 12 * 14, g.solid().length);
      g.reset();
      box(g, 0, 8, 0, 16, 16, 16);
      box(g, 0, 0, 0, 8, 8, 8);
      assertEquals(2560, g.solid().length);
   }

   @Test void transparentMaskAndSinglePlaneDoNotFillEmptyCells() {
      var g = new ModelGrid();
      for (int sign : new int[]{-1, 1}) {
         double z = 8 + sign;
         g.face(2, sign, new double[]{0, 0, z}, new double[]{16, 0, z}, new double[]{0, 16, z},
            (s, t) -> Math.abs(s - 0.5) < 1.0 / 16 && t < 10.0 / 16);
         assertEquals(sign < 0 ? 0 : 40, g.solid().length);
      }
   }

   @Test
   void aThinSkinDoesNotFillTheHollowCentreOrTransparentTexels() {
      var g = new ModelGrid();
      g.face(2, 1, new double[]{0, 0, 16}, new double[]{16, 0, 16}, new double[]{0, 16, 16},
         (s, t) -> s < 0.5, true);
      assertEquals(128, g.cells().length);
      for (var cell : g.cells()) {
         assertEquals(15, cell >> 8);
         assertTrue((cell & 15) < 8);
      }
      g.reset();
      assertEquals(0, g.cells().length);
   }

   @Test
   void edgeStripsDoNotFillTheHolesInADoubleSidedGrille() {
      var g = new ModelGrid();
      for (int sign : new int[]{-1, 1}) {
         g.face(2, sign, new double[]{0, 0, 8}, new double[]{16, 0, 8}, new double[]{0, 16, 8},
            (s, t) -> s < .25 || s > .75, true);
         double y = sign < 0 ? 0 : 16;
         g.face(1, sign, new double[]{0, y, 7}, new double[]{0, y, 9}, new double[]{16, y, 7}, null, true);
      }
      assertEquals(2 * (16 * 8 + 2 * 8), g.cells().length);
      for (short c : g.cells()) {
         int x = c & 15, y = c >> 4 & 15;
         assertTrue(x < 4 || x >= 12 || y == 0 || y == 15);
      }
   }

   @Test
   void slopingTopUsesThePlaneAtEachCellCentre() {
      var g = new ModelGrid();
      g.face(1, -1, new double[]{0, 0, 0}, new double[]{16, 0, 0}, new double[]{0, 0, 16}, null);
      g.face(1, 1, new double[]{0, 0, 0}, new double[]{16, 8, 0}, new double[]{0, 0, 16}, null);
      assertEquals(1024, g.solid().length);
   }
}
