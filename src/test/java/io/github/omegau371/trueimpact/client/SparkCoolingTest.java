package io.github.omegau371.trueimpact.client;

import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SparkCoolingTest {
   @Test
   void coolsMonotonicallyAndKeepsWorldLight() {
      for (int duration = 24; duration <= 32; duration++) {
         float last = SparkCooling.heat(0, duration);
         assertEquals(1, last);
         for (int i = 1; i <= duration * 2; i++) {
            float heat = SparkCooling.heat(i * 0.5F, duration);
            assertTrue(heat < last);
            assertTrue(SparkCooling.light(heat, 7) >= 7);
            last = heat;
         }
         assertEquals(0, last);
         assertEquals(0, SparkCooling.light(last, 0));
         assertEquals(15, SparkCooling.light(1, 0));
         assertEquals(0, SparkCooling.heat(620, duration));
      }
   }

   @Test
   void trailIsBoundedByTimeAndDistance() {
      assertEquals(0, SparkCooling.spacing(0.01));
      for (double speed : new double[]{0.05, 0.1, 0.2, 0.6, 1, 2.3}) {
         double span = 3 * SparkCooling.spacing(speed);
         assertTrue(span > 0 && span <= 1.00001);
         assertTrue(span * speed <= 3.0 / 16 + 1e-6);
      }
      assertTrue(SparkCooling.afterglow(1, 1) > SparkCooling.afterglow(1, 2));
      assertTrue(SparkCooling.afterglow(1, 2) > SparkCooling.afterglow(1, 3));
      assertEquals(0, SparkCooling.afterglow(0, 1));
   }

   @Test
   void haloLeavesTheOnePixelCoreClear() throws Exception {
      try (var in = getClass().getResourceAsStream("/assets/true_impact/textures/particle/impact/spark_glow.png")) {
         assertNotNull(in);
         var image = ImageIO.read(in);
         assertEquals(3, image.getWidth());
         assertEquals(3, image.getHeight());
         assertEquals(0, image.getRGB(1, 1) >>> 24);
         assertTrue((image.getRGB(0, 1) >>> 24) > (image.getRGB(0, 0) >>> 24));
      }
   }
}
