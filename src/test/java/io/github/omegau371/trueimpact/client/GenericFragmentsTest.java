package io.github.omegau371.trueimpact.client;

import java.util.HashSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static io.github.omegau371.trueimpact.client.GenericFragments.*;
import static org.junit.jupiter.api.Assertions.*;

class GenericFragmentsTest {
   @Test void firstSlotAlwaysShowsTheMaterialAndEveryThirdKeepsVanillaTexels() {
      var seen = new HashSet<DebrisKind>();
      var unknown = Family.identify("unregistered_pack", "odd_structure");
      assertSame(Family.DEFAULT, unknown);
      for (int i = 0; i < 24; i++) {
         var kind = unknown.piece("odd_structure", i);
         assertSame(piece(i), kind);
         if (i % 3 == 2) assertNull(kind);
         else {
            assertTrue(isGeneric(kind));
            assertEquals(0, kind.emittedLight(0));
            seen.add(kind);
         }
      }
      assertEquals(8, seen.size());
      assertFalse(isGeneric(null));
      assertFalse(isGeneric(SHARD));
   }

   @Test void neutralTintTracksTheIconAndOptionalBiomeWithoutClipping() {
      assertEquals(0, tint(0, -1));
      assertEquals(0xffffff, tint(0xffffff, -1));
      assertEquals(0xff4022, tint(0xff4022, -1));
      assertEquals(tint(0x42883d, -1), tint(0xffffff, 0x42883d));
      int previous = 0;
      for (int value = 0; value <= 255; value++) {
         int rgb = tint(value * 0x010101, -1);
         int channel = rgb & 255;
         assertEquals(channel * 0x010101, rgb);
         assertTrue(channel >= previous && channel <= value * 1.10);
         previous = channel;
      }
   }

   @Test void eightDistinctMasksStayOnTheNativeGridAndSurviveSmallCrops() throws Exception {
      var shapes = new HashSet<Long>();
      int count = 0, total = 0;
      for (var kind : values()) {
         if (!isGeneric(kind)) continue;
         String path = "/assets/true_impact/textures/particle/" + kind.texture + ".png";
         try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path);
            var image = ImageIO.read(stream);
            assertEquals(kind.pixels(), image.getWidth());
            assertEquals(kind.pixels(), image.getHeight());
            long silhouette = 0;
            int centre = 0;
            for (int y = 0; y < 6; y++) {
               for (int x = 0; x < 6; x++) {
                  int argb = image.getRGB(x, y);
                  if ((argb >>> 24) == 0) continue;
                  assertEquals(255, argb >>> 24);
                  assertEquals((argb & 255) * 0x010101, argb & 0xffffff);
                  assertTrue(x >= 1 && x <= 4 && y >= 1 && y <= 4, path);
                  if (x >= 2 && x <= 3 && y >= 2 && y <= 3) centre++;
                  count++;
                  total += argb & 255;
                  silhouette |= 1L << (y * 6 + x);
               }
            }
            assertTrue(centre >= 2 && Long.bitCount(silhouette) <= 8, path);
            assertTrue(shapes.add(silhouette), path);
         }
      }
      assertEquals(8, shapes.size());
      assertTrue(total / count >= 205 && total / count <= 229);
   }
}
