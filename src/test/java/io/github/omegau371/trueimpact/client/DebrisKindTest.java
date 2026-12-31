package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.EnumSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static org.junit.jupiter.api.Assertions.*;

class DebrisKindTest {
   @Test void cherryKeepsIndividualTexelsAndReplacesPaletteOnReload() {
      CherryPalette palette = new CherryPalette();
      int[] abgr = {0xffe7cbfc, 0xff2d9984, 0x00ffffff, 0xffe7cbfc};
      palette.read(4, 1, (x, y) -> abgr[x]);
      assertEquals(3, palette.size());
      assertEquals(0xfccbe7, palette.color(0));
      assertEquals(0x84992d, palette.color(1));
      assertEquals(palette.color(0), palette.color(2));
      assertTrue(CherryPalette.green(palette.color(1)));
      assertFalse(CherryPalette.green(palette.color(0)));
      palette.read(64, 64, (x, y) -> 0xff123456);
      assertEquals(256, palette.size());
      assertEquals(0x563412, palette.color(255));
      palette.read(1, 1, (x, y) -> 0);
      assertEquals(1, palette.size());
      assertEquals(0xf7b9dc, palette.color(0));
      assertEquals(LEAF_CHERRY, Family.FOLIAGE.piece("cherry_leaves", 3));
      assertEquals(TWIG, Family.FOLIAGE.piece("oak_leaves", 3));
   }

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
   void opaqueMaterialsKeepSmallBlockCropsAlongsideDistinctivePieces() {
      for (String block : new String[]{"dark_oak_log", "spruce_planks", "stripped_oak_log", "red_wool",
            "bricks", "hay_block", "blue_terracotta"}) {
         Family family = Family.identify(block);
         assertNotNull(family.piece(block, 0), block);
         int crops = 0;
         for (int i = 0; i < 20; i++) if (family.piece(block, i) == null) crops++;
         assertTrue(crops == 4 || crops == 5, block);
      }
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
   void goldFoilFallsAtFullGravityWithMoreDragThanCurls() {
      assertCycle("minecraft", "gold_block", GOLD_CURL, GOLD_FLAKE, GOLD_FLAKE);
      assertCycle("minecraft", "raw_gold_block", GOLD_NUGGET, GOLD_GRIT, GOLD_GRIT);
      assertEquals(1, GOLD_CURL.weight);
      assertEquals(1, GOLD_FLAKE.weight);
      assertFalse(GOLD_CURL.floats() || GOLD_FLAKE.floats());
      assertTrue(GOLD_FLAKE.drag < GOLD_CURL.drag);
      assertTrue(GOLD_CURL.bounce < SHAVING.bounce);
      assertEquals(1.24, GOLD_NUGGET.weight);
      assertEquals(0.91, GOLD_GRIT.weight);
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
      assertEquals(Family.ORE, Family.identify("minecraft", "gold_ore"));
      assertEquals(Family.ORE, Family.identify("minecraft", "deepslate_gold_ore"));
      assertEquals(Family.CHASSIS, Family.identify("create", "sail_frame"));
      assertEquals(Family.DEFAULT, Family.identify("create", "red_symmetric_sail"));
      assertEquals(Family.DEFAULT, Family.identify("simulated", "red_sail"));
      assertEquals(Family.DEFAULT, Family.identify("other", "red_envelope_encased_shaft"));
      assertEquals(Family.DEFAULT, Family.identify("create", "dark_red_sail"));
      assertEquals(Family.DEFAULT, Family.identify("aeronautics", "silver_envelope"));
   }

   @Test
   void propellersUseTheRegisteredBladeMaterialEvenWhenTheyShareAnIcon() {
      assertSheds("aeronautics", "wooden_propeller", WOOD_BLADE, WOOD_SLIVER);
      assertSheds("aeronautics", "andesite_propeller", BLADE_EDGE);
      assertSheds("aeronautics", "smart_propeller", BLADE_EDGE, BRASS_TIP);
      assertFalse(pieces("aeronautics", "wooden_propeller").contains(BLADE_EDGE));
      assertFalse(pieces("aeronautics", "andesite_propeller").contains(BRASS_TIP));
      var blades = EnumSet.of(WOOD_BLADE, WOOD_SLIVER, BLADE_EDGE, BRASS_TIP);
      for (String bearing : new String[]{"propeller_bearing", "gyroscopic_propeller_bearing"}) {
         assertSheds("aeronautics", bearing, BUSHING);
         assertTrue(java.util.Collections.disjoint(blades, pieces("aeronautics", bearing)), bearing);
      }
      for (String propeller : new String[]{"wooden_propeller", "andesite_propeller", "smart_propeller"}) {
         assertTrue(java.util.Collections.disjoint(blades, pieces("create", propeller)), propeller);
      }
   }

   @Test
   void createWindowsMixGlassWithTheCorrectFrameForBlocksAndPanes() {
      for (String suffix : new String[]{"_window", "_window_pane"}) {
         for (String wood : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "crimson",
            "warped", "mangrove", "cherry", "bamboo"}) {
            assertSheds("create", wood + suffix, FRAME_JOINT, SHARD, SPLINTER);
            assertFalse(pieces("create", wood + suffix).contains(STEEL_CHIP));
         }
         for (String iron : new String[]{"industrial_iron", "ornate_iron", "weathered_iron"}) {
            assertSheds("create", iron + suffix, FRAME_JOINT, SHARD, STEEL_CHIP);
            assertFalse(pieces("create", iron + suffix).contains(SPLINTER));
         }
      }
      assertEquals(Family.GLASS, Family.identify("create", "framed_glass"));
      assertSheds("create", "framed_glass_door", SHARD);
      assertSheds("create", "framed_glass_trapdoor", SHARD);
      assertFalse(pieces("other", "oak_window").contains(FRAME_JOINT));
      assertFalse(pieces("create", "fake_window_pane").contains(FRAME_JOINT));
   }

   @Test
   void emptyRopePulleysAndWinchesOnlyShedHardware() {
      assertSame(Family.DRUM, Family.identify("create", "rope_pulley"));
      assertSame(Family.DRUM, Family.identify("simulated", "rope_winch"));
      for (String path : new String[]{"rope_pulley", "rope_winch"}) {
         var empty = assertSheds(Family.DRUM.withRope(false), path, WINCH_RIM);
         assertFalse(empty.contains(CORD_END) || empty.contains(CORD_FIBRE), path);
      }
   }

   @Test
   void ropeEvidenceAddsCordToDrumsOnly() {
      for (var family : Family.values()) {
         assertSame(family, family.withRope(false));
         assertSame(family == Family.DRUM ? Family.WINCH : family, family.withRope(true));
      }
      for (String path : new String[]{"rope_pulley", "rope_winch"}) {
         assertSheds(Family.DRUM.withRope(true), path, WINCH_RIM, CORD_END, CORD_FIBRE);
      }
   }

   @Test
   void ropeAndRubberPulleysDoNotConfuseCordWithHose() {
      assertSheds("create", "rope", CORD_END, CORD_FIBRE);
      for (String pulley : new String[]{"elevator_pulley", "hose_pulley"}) {
         assertSheds("create", pulley, RUBBER_STRIP);
         assertFalse(pieces("create", pulley).contains(CORD_END));
      }
      var connector = pieces("simulated", "rope_connector");
      assertFalse(connector.contains(CORD_END) || connector.contains(CORD_FIBRE));
      assertFalse(pieces("simulated", "rope_pulley").contains(CORD_END));
   }

   @Test
   void movingPartsKeepTeethBushingsLinksAndCoilsDistinct() {
      assertSheds("create", "cogwheel", GEAR_TOOTH, WOOD_SLIVER);
      assertSheds("create", "andesite_encased_large_cogwheel", GEAR_TOOTH, BUSHING);
      assertSheds("create", "brass_encased_cogwheel", GEAR_TOOTH, BRASS_SWARF);
      assertSheds("create", "shaft", BUSHING, STEEL_CHIP);
      assertSheds("create", "chain_conveyor", CHAIN_LINK);
      assertSheds("simulated", "torsion_spring", SPRING_COIL);
      assertTrue(SPRING_COIL.bounce > CHAIN_LINK.bounce);
      assertFalse(pieces("other", "cogwheel").contains(GEAR_TOOTH));
   }

   @Test
   void createStockMaterialsAndBoundCardboardUseTheirOwnPieces() {
      assertSheds("create", "brass_block", BRASS_SWARF, BRASS_TIP);
      assertSheds("create", "andesite_alloy_block", ALLOY_CHIP);
      assertSheds("create", "rose_quartz_lamp", ROSE_POINT, ROSE_CHIP);
      assertSheds("create", "cardboard_block", CORRUGATION, CARD_FLAP);
      assertSheds("create", "bound_cardboard_block", CORRUGATION, CARD_FLAP, CORD_END);
      assertFalse(pieces("create", "cardboard_block").contains(CORD_END));
   }

   @Test
   void wroughtCopperKeepsItsCurlsThroughWaxingAndOxidation() {
      for (String wax : new String[]{"", "waxed_"}) {
         for (String stage : new String[]{"", "exposed_", "weathered_", "oxidized_"}) {
            String prefix = wax + stage;
            for (String form : new String[]{stage.isEmpty() ? "copper_block" : "copper", "chiseled_copper",
               "cut_copper", "cut_copper_slab", "cut_copper_stairs", "copper_bulb", "copper_door",
               "copper_grate", "copper_trapdoor"}) {
               assertSheds("minecraft", prefix + form, COPPER_CURL, COPPER_CHIP);
            }
            for (String form : new String[]{"copper_tiles", "copper_tile_slab", "copper_tile_stairs",
               "copper_shingles", "copper_shingle_slab", "copper_shingle_stairs"}) {
               assertSheds("create", prefix + form, COPPER_CURL);
            }
         }
      }
      for (String form : new String[]{"copper_bars", "copper_ladder", "copper_scaffolding", "copper_door"}) {
         assertSheds("create", form, COPPER_CURL);
      }
      for (String path : new String[]{"copper_ore", "deepslate_copper_ore", "raw_copper_block", "copper",
         "exposed_copper_block", "waxed_waxed_cut_copper", "oxidized_waxed_copper", "copper_tiles"}) {
         assertFalse(pieces("minecraft", path).contains(COPPER_CURL), path);
      }
      for (String path : new String[]{"copper_backtank", "copper_tile", "oxidized_copper_tiles_stairs", "cut_copper"}) {
         assertFalse(pieces("create", path).contains(COPPER_CURL), path);
      }
      assertFalse(pieces("other", "copper_block").contains(COPPER_CURL));
   }

   @Test
   void stickyBlocksAndLiftCrystalsKeepDistinctFragments() {
      assertSheds("minecraft", "honey_block", HONEY_DROP, HONEY_BEAD);
      assertSheds("minecraft", "slime_block", GEL_CUBE, GEL_BIT);
      assertTrue(GEL_CUBE.bounce > HONEY_DROP.bounce);
      assertFalse(pieces("minecraft", "honeycomb_block").contains(HONEY_DROP));
      assertSheds("aeronautics", "levitite", LEVITITE_TIP, LIFT_CHIP);
      assertSheds("aeronautics", "pearlescent_levitite", PEARL_TIP, LIFT_CHIP);
      assertFalse(pieces("aeronautics", "levitite").contains(PEARL_TIP));
      var blend = pieces("aeronautics", "levitite_blend");
      assertFalse(blend.contains(LEVITITE_TIP) || blend.contains(PEARL_TIP) || blend.contains(LIFT_CHIP));
      assertFalse(pieces("other", "levitite").contains(LEVITITE_TIP));
   }

   private static EnumSet<DebrisKind> pieces(String namespace, String path) {
      return pieces(Family.identify(namespace, path), path);
   }

   private static EnumSet<DebrisKind> pieces(Family family, String path) {
      var kinds = EnumSet.noneOf(DebrisKind.class);
      for (int i = 0; i < 12; i++) {
         var kind = family.piece(path, i);
         if (kind != null) kinds.add(kind);
      }
      return kinds;
   }

   private static void assertSheds(String namespace, String path, DebrisKind... expected) {
      assertSheds(Family.identify(namespace, path), path, expected);
   }

   private static EnumSet<DebrisKind> assertSheds(Family family, String path, DebrisKind... expected) {
      assertNotEquals(Family.METAL, family, path);
      assertFalse(family.shedsRockDust(true, path), path);
      var kinds = pieces(family, path);
      assertFalse(kinds.contains(SPARK), path);
      for (var kind : expected) assertTrue(kinds.contains(kind), path + " missing " + kind);
      return kinds;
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
         assertEquals(EnumSet.of(SOUL, SCULK_CHIP), pieces(path));
         assertNull(Family.identify(path).piece(path, 3));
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
         assertEquals(leaf == LEAF_CHERRY ? 3F / 16 : 2F / 16, leaf.halfWidth() * 2);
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
      assertEquals(1F, FragmentFlight.scale(600, FragmentFlight.MAX_AGE));
      assertEquals(0.5F, FragmentFlight.scale(612, FragmentFlight.MAX_AGE));
      assertEquals(0F, FragmentFlight.scale(624, FragmentFlight.MAX_AGE));
      for (int i = 600; i < 624; i++) {
         assertTrue(FragmentFlight.scale(i, FragmentFlight.MAX_AGE) > FragmentFlight.scale(i + 0.5F, FragmentFlight.MAX_AGE));
         assertTrue(FragmentFlight.scale(i + 0.5F, FragmentFlight.MAX_AGE) > FragmentFlight.scale(i + 1, FragmentFlight.MAX_AGE));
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
   void waterOnlyUsesOneWhiteTexelForTinting() throws Exception {
      assertEquals(EnumSet.of(WATER_DROP), pieces("minecraft", "water"));
      assertSheds("minecraft", "lava", LAVA_DROP, LAVA_BEAD);
      assertNull(getClass().getResource("/assets/true_impact/textures/particle/impact/debris/water_bead.png"));
      try (var in = getClass().getResourceAsStream("/assets/true_impact/textures/particle/" + WATER_DROP.texture + ".png")) {
         assertNotNull(in);
         var image = ImageIO.read(in);
         assertEquals(1, image.getWidth());
         assertEquals(1, image.getHeight());
         assertEquals(0xffffffff, image.getRGB(0, 0));
      }
   }

   @Test
   void honeyHighlightsAndShadowsBothRemainTranslucent() throws Exception {
      for (var kind : new DebrisKind[]{HONEY_DROP, HONEY_BEAD}) {
         try (var in = getClass().getResourceAsStream("/assets/true_impact/textures/particle/" + kind.texture + ".png")) {
            assertNotNull(in);
            var image = ImageIO.read(in);
            var alpha = new java.util.IntSummaryStatistics();
            for (int y = 0; y < image.getHeight(); y++) {
               for (int x = 0; x < image.getWidth(); x++) {
                  int a = image.getRGB(x, y) >>> 24;
                  if (a > 0) alpha.accept(a);
               }
            }
            assertEquals(127, alpha.getMin(), kind.name());
            assertEquals(222, alpha.getMax(), kind.name());
         }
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
            if (kind.snowflake()) {
               assertEquals(3, size);
               assertEquals(5, pixels);
               for (int y = 0; y < 3; y++) {
                  for (int x = 0; x < 3; x++) {
                     boolean visible = kind == FLAKE ? x == y || x + y == 2 : x == 1 || y == 1;
                     assertEquals(visible ? 0xffffffff : 0, image.getRGB(x, y), path);
                  }
               }
            } else if (kind == LEAF_CHERRY) {
               assertEquals(3, size);
               assertEquals(5, pixels);
            } else if (kind.name().startsWith("LEAF")) {
               assertEquals(2, size);
               assertTrue(pixels >= 1 && pixels <= 4, path);
            }
         }
      }
   }
}
