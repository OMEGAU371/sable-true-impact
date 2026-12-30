package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.HashSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static org.junit.jupiter.api.Assertions.*;

class OreFragmentsTest {
   @Test
   void reducedBudgetsShowTheMineralThenTheCorrectHost() {
      pair("minecraft", "coal", COAL_CHUNK, COAL_CHUNK);
      pair("minecraft", "copper", COPPER_NODULE, COPPER_GRIT);
      pair("minecraft", "iron", IRON_NODULE, IRON_GRIT);
      pair("minecraft", "gold", GOLD_NUGGET, GOLD_GRIT);
      pair("minecraft", "lapis", LAPIS_CHIP, LAPIS_CHIP);
      pair("minecraft", "redstone", REDSTONE_CHIP, REDSTONE_CHIP);
      pair("minecraft", "diamond", DIAMOND, DIAMOND_CHIP);
      pair("minecraft", "emerald", EMERALD, EMERALD_CHIP);
      pair("create", "zinc", ZINC_NODULE, ZINC_GRIT);
      vein("minecraft", "nether_quartz_ore", QUARTZ_POINT, NETHERRACK_CHIP, QUARTZ_POINT);
      vein("minecraft", "nether_gold_ore", GOLD_GRIT, NETHERRACK_CHIP, GOLD_GRIT);
      vein("minecraft", "gilded_blackstone", GOLD_GRIT, BLACKSTONE_CHIP, GOLD_GRIT);
   }

   private static void pair(String namespace, String name, DebrisKind main, DebrisKind fine) {
      vein(namespace, name + "_ore", main, STONE_CHIP, fine);
      vein(namespace, "deepslate_" + name + "_ore", main, SHALE_CHIP, fine);
   }

   private static void vein(String namespace, String path, DebrisKind main, DebrisKind host, DebrisKind fine) {
      Family family = Family.identify(namespace, path);
      assertSame(Family.ORE, family, path);
      assertSame(main, family.piece(path, 0), path);
      assertSame(host, family.piece(path, 1), path);
      assertNull(family.piece(path, 2), path);
      assertSame(fine, family.piece(path, 3), path);
      assertNotSame(Family.ORE, Family.identify("other", path), path);
   }

   @Test
   void rawBlocksAndAncientDebrisContainNoUnrelatedHostRock() {
      solid("minecraft", "raw_copper_block", COPPER_NODULE, COPPER_GRIT);
      solid("minecraft", "raw_iron_block", IRON_NODULE, IRON_GRIT);
      solid("create", "raw_zinc_block", ZINC_NODULE, ZINC_GRIT);
      solid("minecraft", "ancient_debris", ANCIENT_PLATE, ANCIENT_CHIP);
      assertSame(Family.RAW_GOLD, Family.identify("minecraft", "raw_gold_block"));
   }

   private static void solid(String namespace, String path, DebrisKind main, DebrisKind fine) {
      Family family = Family.identify(namespace, path);
      assertSame(Family.ORE, family, path);
      assertSame(main, family.piece(path, 0), path);
      assertSame(fine, family.piece(path, 1), path);
      for (int i = 2; i < 12; i++) {
         DebrisKind kind = family.piece(path, i);
         assertTrue(kind == null || kind == main || kind == fine, path);
      }
   }

   @Test
   void onlyExplicitRegistryIdsSelectOreSprites() {
      assertNotSame(Family.ORE, Family.identify("minecraft", "zinc_ore"));
      assertNotSame(Family.ORE, Family.identify("create", "deepslate_iron_ore"));
      assertNotSame(Family.ORE, Family.identify("other", "raw_zinc_block"));
      assertNotSame(Family.ORE, Family.identify("create", "crushed_raw_zinc"));
      assertNotSame(Family.ORE, Family.identify("minecraft", "copper_block"));
      assertNotSame(Family.ORE, Family.identify("create", "zinc_block"));
   }

   @Test
   void opaqueMineralFacetsHaveDistinctSmallSilhouettes() throws Exception {
      var shapes = new HashSet<Long>();
      for (DebrisKind kind : new DebrisKind[]{STONE_CHIP, SHALE_CHIP, NETHERRACK_CHIP, BLACKSTONE_CHIP,
            COAL_CHUNK, COPPER_NODULE, COPPER_GRIT, IRON_NODULE, IRON_GRIT, ZINC_NODULE, ZINC_GRIT,
            LAPIS_CHIP, REDSTONE_CHIP, QUARTZ_POINT, ANCIENT_PLATE, ANCIENT_CHIP}) {
         String path = "/assets/true_impact/textures/particle/" + kind.texture + ".png";
         try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            var image = ImageIO.read(in);
            long mask = 0;
            var colours = new HashSet<Integer>();
            for (int y = 0; y < image.getHeight(); y++) {
               for (int x = 0; x < image.getWidth(); x++) {
                  int argb = image.getRGB(x, y);
                  if (argb >>> 24 == 0) continue;
                  assertEquals(255, argb >>> 24, path);
                  colours.add(argb);
                  mask |= 1L << (y * image.getWidth() + x);
               }
            }
            assertTrue(colours.size() >= 4, path);
            assertTrue(Long.bitCount(mask) <= 14, path);
            assertTrue(shapes.add(mask), path);
         }
      }
   }
}
