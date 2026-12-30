package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static io.github.omegau371.trueimpact.client.DeviceState.EMPTY;
import static org.junit.jupiter.api.Assertions.*;

class MasonryFragmentsTest {
   private static void check(String namespace, String path, Family family, DebrisKind first) {
      assertSame(family, MasonryFragments.identify(namespace, path), path);
      assertSame(family, Family.identify(namespace, path), path);
      assertSame(first, MasonryFragments.piece(path, EMPTY, 0), path);
      for (int i = 1; i < 5; i++) {
         if (MasonryFragments.piece(path, EMPTY, i) == null) return;
      }
      fail("Missing original block crop for " + path);
   }

   @Test void createCutPillarAndLayeredRockKeepTheirOwnProfiles() {
      for (String base : new String[]{"andesite", "asurine", "calcite", "crimsite", "deepslate", "diorite", "dripstone",
            "granite", "limestone", "ochrum", "scorchia", "scoria", "tuff", "veridium"}) {
         check("create", "layered_" + base, Family.MASONRY, MAS_PLATE);
         check("create", base + "_pillar", Family.MASONRY, MAS_RIB);
         for (String suffix : new String[]{"", "_wall", "_slab", "_stairs"}) {
            check("create", "cut_" + base + suffix, Family.MASONRY, MAS_PRESSED);
            check("create", "polished_cut_" + base + suffix, Family.MASONRY, MAS_FACET);
         }
      }
      for (String raw : new String[]{"asurine", "crimsite", "ochrum", "veridium"}) {
         check("create", raw, Family.MASONRY, MAS_FISSURE);
      }
      check("create", "scoria", Family.MASONRY, MAS_PUMICE);
      check("create", "scorchia", Family.MASONRY, MAS_PUMICE);
      check("create", "limestone", Family.MASONRY, MAS_BROKEN);
      assertNull(MasonryFragments.identify("minecraft", "layered_crimsite"));
      assertNull(MasonryFragments.identify("create", "cut_copper_stairs"));
      assertNull(MasonryFragments.identify("create", "cut_crimsite_brick_wall"));
      assertNull(MasonryFragments.identify("other", "asurine"));
   }

   @Test void timberBambooAndPetrifiedWoodBreakDifferently() {
      for (String wood : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove",
            "cherry", "crimson", "warped"}) {
         for (String suffix : new String[]{"_slab", "_stairs"}) {
            String path = wood + suffix;
            assertSame(Family.BOARD, Family.identify("minecraft", path));
            assertSame(SPLINTER, Family.BOARD.piece(path, 0));
            assertNull(MasonryFragments.identify("other", path));
         }
      }
      check("minecraft", "bamboo_block", Family.BAMBOO, MAS_NODE);
      check("minecraft", "bamboo_slab", Family.BAMBOO, MAS_REED);
      check("minecraft", "bamboo_mosaic_stairs", Family.BAMBOO, MAS_REED);
      assertSame(MAS_TILE, MasonryFragments.piece("bamboo_mosaic_stairs", EMPTY, 1));
      check("minecraft", "petrified_oak_slab", Family.MASONRY, MAS_BROKEN);
      assertFalse(Family.BAMBOO.shedsRockDust(true, "bamboo_slab"));
      assertNull(MasonryFragments.identify("minecraft", "old_oak_slab"));
   }

   @Test void storageBlocksAndUnusualStonesUseTheRightShards() {
      check("minecraft", "coal_block", Family.MASONRY, COAL_CHUNK);
      check("minecraft", "lapis_block", Family.MASONRY, LAPIS_CHIP);
      for (String metal : new String[]{"iron_block", "netherite_block"}) {
         assertSame(Family.METAL, Family.identify("minecraft", metal));
         assertNull(MasonryFragments.identify("create", metal));
      }
      check("minecraft", "dripstone_block", Family.MASONRY, MAS_SPIRE);
      check("minecraft", "prismarine_stairs", Family.MASONRY, MAS_PRISM);
      check("minecraft", "deepslate_tile_wall", Family.MASONRY, MAS_PLATE);
      check("minecraft", "quartz_slab", Family.MASONRY, MAS_CLEAVAGE);
      assertSame(MAS_TEAR, MasonryFragments.piece("crying_obsidian", EMPTY, 1));
      assertNotSame(MAS_TEAR, MasonryFragments.piece("obsidian", EMPTY, 1));
      assertSame(MAS_MOLTEN, MasonryFragments.piece("magma_block", EMPTY, 1));
   }

   @Test void allConcreteColoursKeepTheirDyeAndFinePowder() {
      for (String dye : new String[]{"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
            "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"}) {
         String solid = dye + "_concrete", powder = solid + "_powder";
         check("minecraft", solid, Family.MASONRY, MAS_PRESSED);
         check("minecraft", powder, Family.SEDIMENT, MAS_FINES);
         assertTrue(Family.MASONRY.shedsRockDust(false, solid));
         assertFalse(Family.SEDIMENT.shedsRockDust(true, powder));
         assertTrue(MAS_FINES.weight < MAS_PRESSED.weight);
         assertEquals(MasonryFragments.tint(solid, EMPTY, MAS_PRESSED, 0x30486a, -1),
            MasonryFragments.tint(powder, EMPTY, MAS_FINES, 0x30486a, -1));
      }
      assertNull(MasonryFragments.identify("minecraft", "dark_red_concrete"));
      assertNull(MasonryFragments.identify("other", "blue_concrete_powder"));
      assertEquals(0, MasonryFragments.tint("black_concrete", EMPTY, MAS_PRESSED, 0, -1));
   }

   @Test void grassAndDampSoilUseTheOldState() {
      DeviceState wet = key -> key.equals("moisture") ? "5" : "";
      DeviceState snowy = key -> key.equals("snowy") ? "true" : "";
      assertSame(MAS_MUD, MasonryFragments.piece("farmland", wet, 1));
      assertSame(MAS_FINES, MasonryFragments.piece("farmland", EMPTY, 1));
      assertTrue(MasonryFragments.tint("farmland", wet, MAS_CLOD, 0x866043, -1)
         < MasonryFragments.tint("farmland", EMPTY, MAS_CLOD, 0x866043, -1));
      assertSame(FLAKE, MasonryFragments.piece("grass_block", snowy, 0));
      assertSame(MAS_TURF, MasonryFragments.piece("grass_block", EMPTY, 0));
      assertNotEquals(MasonryFragments.tint("grass_block", EMPTY, MAS_TURF, 0x866043, -1),
         MasonryFragments.tint("grass_block", EMPTY, MAS_TURF, 0x866043, 0x50974e));
      assertEquals(MasonryFragments.tint("grass_block", EMPTY, MAS_CLOD, 0x866043, -1),
         MasonryFragments.tint("grass_block", EMPTY, MAS_CLOD, 0x866043, 0x50974e));
      assertTrue(MAS_MUD.bounce < MAS_SAND.bounce);
   }

   @Test void everyNewMaskIsDistinctAndStillVisibleOnThinShapes() throws Exception {
      var art = new HashSet<String>();
      for (DebrisKind kind : EnumSet.allOf(DebrisKind.class)) {
         if (!kind.name().startsWith("MAS_")) continue;
         var path = "/assets/true_impact/textures/particle/" + kind.texture + ".png";
         try (var input = getClass().getResourceAsStream(path)) {
            assertNotNull(input, path);
            var image = ImageIO.read(input);
            assertEquals(6, image.getWidth());
            assertEquals(6, image.getHeight());
            assertTrue(art.add(Arrays.toString(image.getRGB(0, 0, 6, 6, null, 0, 6))), path);
            for (int size = 2; size <= 6; size++) {
               int edge = (6 - size) / 2;
               var crop = image.getRGB(edge, edge, size, size, null, 0, size);
               assertTrue(Arrays.stream(crop).anyMatch(c -> c >>> 24 != 0), path);
            }
         }
      }
      assertEquals(23, art.size());
   }
}
