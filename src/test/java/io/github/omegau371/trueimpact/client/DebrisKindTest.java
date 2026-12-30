package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.EnumSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static org.junit.jupiter.api.Assertions.*;

class DebrisKindTest {
   private static EnumSet<DebrisKind> pieces(String block) {
      var kinds = EnumSet.noneOf(DebrisKind.class);
      var family = Family.identify(block);
      for (int i = 0; i < 6; i++) {
         var kind = family.piece(block, i);
         if (kind != null) kinds.add(kind);
      }
      return kinds;
   }

   @Test
   void naturalAndProcessedWoodShedDifferentPieces() {
      assertEquals(EnumSet.of(LEAF, TWIG), pieces("oak_leaves"));
      assertEquals(EnumSet.of(SPLINTER, BARK, TWIG), pieces("dark_oak_log"));
      assertEquals(EnumSet.of(SPLINTER), pieces("stripped_oak_log"));
      assertEquals(EnumSet.of(SPLINTER), pieces("cherry_planks"));
   }

   @Test
   void brickGlassAndWoolHaveDistinctSilhouettes() {
      for (String block : new String[]{"bricks", "stone_bricks", "nether_brick_stairs"}) {
         assertEquals(EnumSet.of(BRICK, RUBBLE), pieces(block));
      }
      assertEquals(EnumSet.of(FIBRE, YARN), pieces("light_blue_wool"));
      assertEquals(EnumSet.of(SHARD, SLIVER), pieces("cyan_stained_glass_pane"));
      assertEquals(EnumSet.of(SHARD, SLIVER), pieces("glass"));
      assertEquals(Family.DEFAULT, Family.identify("glassblower"));
   }

   @Test
   void stainedPanesKeepTheirRealColourEvenIfItMatchesTheOldFallback() {
      for (var dye : new String[]{"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
         "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"}) {
         for (var suffix : new String[]{"_stained_glass", "_stained_glass_pane"}) {
            assertEquals(EnumSet.of(SHARD, SLIVER), pieces(dye + suffix));
         }
      }
      assertEquals(0x999999, glassColor(0x999999, 0x121212));
      assertEquals(0x123456, glassColor(-1, 0xff123456));
      assertEquals(0xbfe6f6, glassColor(-1, -1));
      assertEquals(0, glassColor(0, 0xffffff));
   }

   @Test
   void layeredRockSplitsIntoPlatesAndCobbleBounces() {
      assertEquals(EnumSet.of(SLATE), pieces("cobbled_deepslate"));
      assertEquals(EnumSet.of(SLATE), pieces("deepslate"));
      assertEquals(EnumSet.of(PEBBLE), pieces("mossy_cobblestone"));
      assertEquals(EnumSet.of(PEBBLE), pieces("cobblestone"));
      assertEquals(EnumSet.of(FLINT), pieces("stone"));
      assertTrue(PEBBLE.bounce > SLATE.bounce && PEBBLE.weight > SLATE.weight);
   }

   @Test
   void refinedGoldShedsFlutteringFoilAndRawGoldShedsHeavierGrit() {
      assertCycle("minecraft", "gold_block", GOLD_CURL, GOLD_FLAKE, GOLD_FLAKE);
      assertCycle("minecraft", "raw_gold_block", GOLD_NUGGET, GOLD_GRIT, GOLD_GRIT);
      assertTrue(GOLD_FLAKE.floats());
      assertTrue(GOLD_CURL.bounce < SHAVING.bounce);
      assertTrue(GOLD_NUGGET.weight > GOLD_FLAKE.weight && GOLD_GRIT.weight > GOLD_FLAKE.weight);
   }

   @Test
   void allCanvasColoursKeepSailCornersAndOnlyEncasedShaftsShedPins() {
      for (String dye : new String[]{"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
         "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"}) {
         assertCycle("create", dye + "_sail", SAIL_CORNER, CANVAS_STRIP, CANVAS_STRIP);
         assertCycle("simulated", dye + "_symmetric_sail", SAIL_CORNER, CANVAS_STRIP, CANVAS_STRIP);
         assertCycle("aeronautics", dye + "_envelope", ENVELOPE_PATCH, CANVAS_STRIP, CANVAS_STRIP);
         assertCycle("aeronautics", dye + "_envelope_encased_shaft", ENVELOPE_PATCH, CANVAS_STRIP, CANVAS_STRIP, SHAFT_PIN);
      }
      assertTrue(SAIL_CORNER.floats() && CANVAS_STRIP.floats() && ENVELOPE_PATCH.floats());
      assertFalse(SHAFT_PIN.floats());
   }

   private static void assertCycle(String namespace, String path, DebrisKind... cycle) {
      Family family = Family.identify(namespace, path);
      assertNotEquals(Family.METAL, family, path);
      assertFalse(family.shedsRockDust(true, path), path);
      for (int i = 0; i < 12; i++) {
         assertSame(cycle[i % cycle.length], family.piece(path, i), path + " at " + i);
      }
   }

   @Test
   void goldAndCanvasRequireTheRightNamespaceAndExactBlockName() {
      assertEquals(Family.DEFAULT, Family.identify("other", "gold_block"));
      assertEquals(Family.DEFAULT, Family.identify("minecraft", "gold_ore"));
      assertEquals(Family.LAYERED, Family.identify("minecraft", "deepslate_gold_ore"));
      assertEquals(Family.DEFAULT, Family.identify("create", "sail_frame"));
      assertEquals(Family.DEFAULT, Family.identify("create", "red_symmetric_sail"));
      assertEquals(Family.DEFAULT, Family.identify("simulated", "red_sail"));
      assertEquals(Family.DEFAULT, Family.identify("other", "red_envelope_encased_shaft"));
      assertEquals(Family.DEFAULT, Family.identify("create", "dark_red_sail"));
      assertEquals(Family.DEFAULT, Family.identify("aeronautics", "silver_envelope"));
   }

   @Test
   void hardGemBlocksUseCrystalShardsWithoutMetalSparks() {
      for (var path : new String[]{"diamond_block", "emerald_block", "amethyst_block"}) {
         assertEquals(Family.GEM, Family.identify(path));
         assertFalse(Family.identify(path).shedsRockDust(true, path));
      }
      assertEquals(EnumSet.of(DIAMOND, DIAMOND_CHIP), pieces("diamond_block"));
      assertEquals(EnumSet.of(EMERALD, EMERALD_CHIP), pieces("emerald_block"));
      assertEquals(EnumSet.of(CRYSTAL), pieces("amethyst_block"));
      assertNotEquals(Family.GEM, Family.identify("diamond_ore"));
      assertEquals(Family.LAYERED, Family.identify("deepslate_emerald_ore"));
   }

   @Test
   void reducedBudgetsStillShowTheMainCutAndKeepTheCrystalMotion() {
      for (var path : new String[]{"diamond_block", "emerald_block"}) {
         var main = path.equals("diamond_block") ? DIAMOND : EMERALD;
         var chip = main == DIAMOND ? DIAMOND_CHIP : EMERALD_CHIP;
         for (int i = 0; i < 12; i++) {
            var kind = Family.identify(path).piece(path, i);
            assertSame(i % 3 == 0 ? main : chip, kind);
            assertEquals(CRYSTAL.weight, kind.weight);
            assertEquals(CRYSTAL.drag, kind.drag);
            assertEquals(CRYSTAL.bounce, kind.bounce);
            assertEquals(CRYSTAL.spin, kind.spin);
            assertEquals(CRYSTAL.rest, kind.rest);
         }
      }
   }

   @Test
   void gemCutsHaveDistinctSilhouettesAndColouredFacets() throws Exception {
      var masks = new java.util.HashSet<Long>();
      for (var kind : new DebrisKind[]{CRYSTAL, DIAMOND, DIAMOND_CHIP, EMERALD, EMERALD_CHIP}) {
         try (var in = getClass().getResourceAsStream("/assets/true_impact/textures/particle/" + kind.texture + ".png")) {
            assertNotNull(in);
            var image = ImageIO.read(in);
            long mask = 0;
            int cyan = 0, green = 0;
            var colours = new java.util.HashSet<Integer>();
            for (int y = 0; y < image.getHeight(); y++) {
               for (int x = 0; x < image.getWidth(); x++) {
                  int rgb = image.getRGB(x, y);
                  if (rgb >>> 24 == 0) continue;
                  mask |= 1L << (y * image.getWidth() + x);
                  colours.add(rgb);
                  int g = rgb >> 8 & 255, b = rgb & 255;
                  if (b > g && g > (rgb >> 16 & 255)) cyan++;
                  if (g > b + 20) green++;
               }
            }
            assertTrue(masks.add(mask), kind.name());
            if (kind == CRYSTAL) continue;
            assertTrue(colours.size() >= 4);
            assertTrue(kind == DIAMOND || kind == DIAMOND_CHIP ? cyan > green : green > cyan);
            assertEquals(kind == DIAMOND_CHIP || kind == EMERALD_CHIP, Long.bitCount(mask) <= 8);
         }
      }
   }

   @Test
   void planksCrystalsAndSculkNeverUseTheStoneCloud() {
      for (var path : new String[]{"amethyst_block", "budding_amethyst", "amethyst_cluster", "large_amethyst_bud",
         "small_amethyst_bud", "medium_amethyst_bud", "quartz_block", "modded_crystal_cluster"}) {
         assertEquals(EnumSet.of(CRYSTAL), pieces(path));
      }
      for (var path : new String[]{"sculk", "sculk_vein", "sculk_sensor", "calibrated_sculk_sensor",
         "sculk_catalyst", "sculk_shrieker"}) {
         assertEquals(EnumSet.of(SOUL), pieces(path));
         assertNull(Family.identify(path).piece(path, 1));
      }
      for (var path : new String[]{"oak_planks", "spruce_log", "sculk", "amethyst_block", "light_gray_stained_glass"}) {
         assertFalse(Family.identify(path).shedsRockDust(true, path));
      }
      assertTrue(Family.identify("stone").shedsRockDust(true, "stone"));
   }

   @Test
   void chipsKeepMaterialSpecificFlightAndRestitution() {
      assertTrue(LEAF.floats() && FIBRE.floats() && !BRICK.floats());
      assertTrue(YARN.bounce > FIBRE.bounce);
      assertTrue(LEAF.drag < TWIG.drag);
      assertTrue(SHARD.spin > BRICK.spin);
      assertTrue(BARK.weight < SPLINTER.weight);
      assertTrue(FIBRE.rest > SHARD.rest);
   }

   @Test
   void tenLeafTypesKeepDistinctSpritesAndMotions() {
      var foliage = EnumSet.noneOf(DebrisKind.class);
      for (String tree : new String[]{"oak", "birch", "spruce", "cherry", "jungle", "acacia", "dark_oak",
         "mangrove", "azalea", "flowering_azalea"}) {
         var kind = DebrisKind.leaf(tree + "_leaves");
         assertTrue(foliage.add(kind));
         assertTrue(kind.floats());
      }
      assertTrue(LEAF_SPRUCE.weight > LEAF_CHERRY.weight && LEAF_SPRUCE.drag > LEAF_CHERRY.drag);
      for (var leaf : foliage) {
         assertTrue(leaf.leaf);
         assertEquals(12, leaf.rest);
         assertEquals(0.125F, leaf.halfWidth() * 2);
      }
      assertFalse(TWIG.leaf);
      assertEquals(0.375F, SHARD.halfWidth() * 2);
      assertEquals(LEAF, DebrisKind.leaf("modded_leaves"));
   }

   @Test
   void tintFollowsTheCanopyAndUntintedLeavesKeepTheirPalette() {
      assertEquals(0xe5acc2, foliageColor(0xe5acc2, -1));
      assertEquals(0x408020, foliageColor(0x808080, 0x80ff40));
      assertNotEquals(foliageColor(0x909090, 0x6a7039), foliageColor(0x909090, 0x77ab2f));
   }

   @Test
   void airborneFragmentsStayFullSizeForThirtySecondsThenShrinkSmoothly() {
      assertEquals(1F, FragmentFlight.scale(600));
      assertEquals(0.5F, FragmentFlight.scale(612));
      assertEquals(0F, FragmentFlight.scale(624));
      for (int i = 600; i < 624; i++) {
         assertTrue(FragmentFlight.scale(i) > FragmentFlight.scale(i + 0.5F));
         assertTrue(FragmentFlight.scale(i + 0.5F) > FragmentFlight.scale(i + 1));
      }
   }

   @Test
   void groundedLeavesRestAndSinkPastTheirFarthestCorner() {
      assertEquals(0, FragmentFlight.depth(0, LEAF.halfWidth()));
      assertEquals(0.75 * LEAF.halfWidth(), FragmentFlight.depth(9, LEAF.halfWidth()), 1e-7);
      for (var kind : values()) {
         float radius = kind.halfWidth();
         assertTrue(FragmentFlight.depth(18, radius) > Math.sqrt(2) * radius);
         for (int i = 0; i < 18; i++) assertTrue(FragmentFlight.depth(i + 1, radius) > FragmentFlight.depth(i, radius));
      }
   }

   @Test
   void everyFragmentUsesItsAuthoredGrid() throws Exception {
      for (var kind : values()) {
         String path = "/assets/true_impact/textures/particle/" + kind.texture + ".png";
         try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            var image = ImageIO.read(in);
            int size = kind.pixels();
            assertEquals(size, image.getWidth());
            assertEquals(size, image.getHeight());
            assertEquals(1F / 16, 2 * kind.halfWidth() / size);
            int pixels = 0;
            for (int y = 0; y < size; y++) {
               for (int x = 0; x < size; x++) {
                  if (image.getRGB(x, y) >>> 24 != 0) pixels++;
               }
            }
            assertTrue(pixels > 0 && pixels <= size * size, path);
            if (kind.name().startsWith("LEAF")) {
               assertEquals(2, size);
               assertTrue(pixels >= 1 && pixels <= 4, path);
            }
         }
      }
   }
}
