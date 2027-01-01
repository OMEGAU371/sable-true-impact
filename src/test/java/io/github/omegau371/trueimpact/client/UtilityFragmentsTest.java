package io.github.omegau371.trueimpact.client;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static io.github.omegau371.trueimpact.client.DeviceState.EMPTY;
import static io.github.omegau371.trueimpact.client.UtilityFragments.*;
import static org.junit.jupiter.api.Assertions.*;

class UtilityFragmentsTest {
   private static DeviceState property(String name, String value) {
      return key -> key.equals(name) ? value : "";
   }

   private static DeviceState flags(String first, String second) {
      return key -> key.equals(first) || key.equals(second) ? "true" : "";
   }

   private static EnumSet<DebrisKind> pieces(String path, DeviceState state) {
      var result = EnumSet.noneOf(DebrisKind.class);
      for (int i = 0; i < 12; i++) {
         var kind = piece(path, state, i);
         if (kind != null) result.add(kind);
      }
      return result;
   }

   private static int count(String path, DeviceState state, DebrisKind kind, int slots) {
      int n = 0;
      for (int i = 0; i < slots; i++) if (piece(path, state, i) == kind) n++;
      return n;
   }

   @Test
   void slattedCompostersHaveNoMetalAndOnlyRipeCompostYieldsMeal() {
      var random = new java.util.Random(808);
      int previous = 0;
      for (int level = 0; level <= 8; level++) {
         var state = property("level", String.valueOf(level));
         int contents = 0;
         boolean vanilla = false;
         for (int i = 0; i < 12; i++) {
            var part = piece("composter", state, i);
            if (part == UTIL_COMPOST || part == UTIL_MEAL) {
               assertTrue(level > 0);
               var v = ModelGrid.compostSample(level, random);
               assertTrue(Math.abs(v.x()) < .375 && Math.abs(v.z()) < .375);
               assertTrue(v.y() > -.375 && v.y() * 16 + 8 < 2 * Math.min(level, 7) + 1);
               contents++;
            } else {
               assertTrue(part == null || part == SPLINTER || GenericFragments.isGeneric(part));
               vanilla |= part == null;
            }
         }
         assertTrue(vanilla && contents >= previous && contents <= 6);
         assertEquals(level == 8, pieces("composter", state).contains(UTIL_MEAL));
         previous = contents;
         var grid = new ModelGrid();
         grid.fillComposter(level);
         assertEquals(144 * Math.max(0, 2 * Math.min(level, 7) - 1), grid.cells().length);
      }
   }

   @Test
   void onlyRegisteredIdsSelectUtilityParts() {
      for (String path : new String[]{"chest", "trapped_chest", "lectern", "soul_wall_torch",
            "potted_wither_rose", "bamboo_wall_hanging_sign", "blast_furnace", "vault", "conduit"}) {
         assertTrue(matches("minecraft", path), path);
         assertFalse(matches("other", path), path);
      }
      for (String path : new String[]{"hopper", "dropper", "crafter", "jukebox", "redstone_lamp",
            "lightning_rod", "shulker_box_lid", "potted_rock", "silver_bed", "creative_fluid_tank"}) {
         assertFalse(matches("minecraft", path), path);
      }
      assertFalse(matches("minecraft", "red_toolbox"));
      assertFalse(matches("create", "red_shulker_box"));
      assertNull(piece("unknown", EMPTY, 0));
      assertEquals(0xaabbcc, tint("furnace", 0xaabbcc));
   }

   @Test
   void lidsAreIndependentOfContents() {
      var open = property("ti_open", "true");
      var stored = property("ti_stored", "true");
      for (String path : new String[]{"chest", "trapped_chest", "ender_chest", "shulker_box",
            "pink_shulker_box", "green_toolbox"}) {
         assertNotSame(piece(path, EMPTY, 0), piece(path, open, 0), path);
         for (int i = 0; i < 10; i++) assertSame(piece(path, EMPTY, i), piece(path, stored, i), path);
      }
      assertSame(UTIL_TRAP_LATCH, piece("trapped_chest", EMPTY, 0));
      assertSame(UTIL_LID, piece("barrel", property("open", "true"), 0));
      assertSame(UTIL_HINGE, piece("red_postbox", property("open", "true"), 0));
   }

   @Test
   void bareShelvesAndLecternsDoNotProduceBooks() {
      for (String path : new String[]{"lectern", "chiseled_bookshelf"}) {
         var empty = pieces(path, EMPTY);
         assertFalse(empty.contains(UTIL_BOOK) || empty.contains(UTIL_PAGE), path);
      }
      assertTrue(pieces("lectern", property("has_book", "true")).contains(UTIL_BOOK));
      for (int slot = 0; slot < 6; slot++) {
         var shelf = property("slot_" + slot + "_occupied", "true");
         assertEquals(1, count("chiseled_bookshelf", shelf, UTIL_BOOK, 6)
            + count("chiseled_bookshelf", shelf, UTIL_PAGE, 6));
      }
   }

   @Test
   void heatAndLightFollowTheCurrentBlockState() {
      var lit = property("lit", "true");
      for (String path : new String[]{"furnace", "blast_furnace", "smoker", "campfire", "candle",
            "blue_candle"}) {
         assertFalse(pieces(path, EMPTY).contains(UTIL_CINDER), path);
         assertSame(UTIL_CINDER, piece(path, lit, 0), path);
      }
      assertFalse(pieces("black_candle_cake", lit).contains(UTIL_CINDER));
      assertSame(UTIL_SOUL_CINDER, piece("soul_campfire", lit, 0));
      assertFalse(pieces("soul_campfire", flags("lit", "waterlogged")).contains(UTIL_SOUL_CINDER));
      assertFalse(pieces("red_candle", flags("lit", "waterlogged")).contains(UTIL_CINDER));
      assertTrue(pieces("lantern", property("hanging", "true")).contains(CHAIN_LINK));
      assertFalse(pieces("lantern", EMPTY).contains(CHAIN_LINK));
   }

   @Test
   void cauldronsUseOnlyTheirOwnContentsAndFillLevel() {
      for (String path : new String[]{"cauldron", "water_cauldron", "powder_snow_cauldron"}) {
         var empty = pieces(path, EMPTY);
         assertFalse(empty.contains(WATER_DROP) || empty.contains(UTIL_SNOW) || empty.contains(LAVA_DROP));
      }
      for (int n = 1; n <= 3; n++) {
         DeviceState level = property("level", Integer.toString(n));
         assertEquals(n, count("water_cauldron", level, WATER_DROP, 6));
         assertEquals(n, count("powder_snow_cauldron", level, UTIL_SNOW, 6));
         assertFalse(pieces("water_cauldron", level).contains(LAVA_DROP));
      }
      assertTrue(pieces("lava_cauldron", EMPTY).contains(LAVA_BEAD));
      assertFalse(pieces("lava_cauldron", EMPTY).contains(WATER_DROP));
   }

   @Test
   void brewingUsesTheBottleSlotsAndTheActualTimer() {
      assertFalse(pieces("brewing_stand", EMPTY).contains(UTIL_VIAL));
      for (int slot = 0; slot < 3; slot++) {
         var filled = property("has_bottle_" + slot, "true");
         assertEquals(1, count("brewing_stand", filled, UTIL_VIAL, 6));
         assertFalse(pieces("brewing_stand", filled).contains(UTIL_BUBBLE));
      }
      assertSame(UTIL_BUBBLE, piece("brewing_stand", flags("has_bottle_1", "ti_active"), 0));
   }

   @Test
   void ripeHiveAndComposterProduceDifferentResidue() {
      for (int n = 0; n <= 5; n++) {
         DeviceState honey = property("honey_level", Integer.toString(n));
         for (String path : new String[]{"beehive", "bee_nest"}) {
            assertEquals(n == 5, pieces(path, honey).contains(HONEY_BEAD));
         }
      }
      assertFalse(pieces("honeycomb_block", property("honey_level", "5")).contains(HONEY_BEAD));
      assertFalse(pieces("composter", EMPTY).contains(UTIL_COMPOST));
      assertFalse(pieces("composter", property("level", "7")).contains(UTIL_MEAL));
      assertTrue(pieces("composter", property("level", "8")).contains(UTIL_MEAL));
   }

   @Test
   void onlyActiveDevicesAndChargedAnchorsShowTheirEffect() {
      DeviceState active = property("ti_active", "true");
      for (var entry : Map.of("bell", UTIL_GLINT, "beacon", UTIL_STAR, "conduit", UTIL_PEARL,
            "spawner", UTIL_CINDER).entrySet()) {
         assertFalse(pieces(entry.getKey(), EMPTY).contains(entry.getValue()));
         assertSame(entry.getValue(), piece(entry.getKey(), active, 0));
      }
      for (int n = 0; n <= 4; n++) {
         assertEquals(n, count("respawn_anchor", property("charges", Integer.toString(n)), UTIL_CHARGE, 8));
      }
      DeviceState ominous = key -> switch (key) {
         case "trial_spawner_state", "vault_state" -> "active";
         case "ominous" -> "true";
         default -> "";
      };
      assertSame(UTIL_SOUL_CINDER, piece("trial_spawner", ominous, 0));
      assertSame(UTIL_SOUL_CINDER, piece("vault", ominous, 0));
      assertFalse(pieces("trial_spawner", property("trial_spawner_state", "cooldown")).contains(UTIL_CINDER));
      assertTrue(pieces("vault", EMPTY).contains(UTIL_LOCK));
   }

   @Test
   void seatsMixDyedFabricAndStuffingWithTheActualSeatTop() {
      for (String dye : new String[]{"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
            "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"}) {
         String path = dye + "_seat";
         assertEquals(EnumSet.of(UTIL_CANVAS, FIBRE, UTIL_THREAD), pieces(dye + "_table_cloth", EMPTY));
         assertTrue(pieces(dye + "_bed", EMPTY).contains(FIBRE));
         assertEquals(EnumSet.of(UTIL_LINEN, UTIL_FLUFF, FIBRE), pieces(path, EMPTY), path);
         for (int i = 0; i < 12; i += 4) {
            assertSame(UTIL_LINEN, piece(path, EMPTY, i), path);
            assertSame(FIBRE, piece(path, EMPTY, i + 1), path);
            assertSame(UTIL_FLUFF, piece(path, EMPTY, i + 2), path);
            assertNull(piece(path, EMPTY, i + 3), path);
         }
      }
   }

   @Test
   void metalCountertopsDoNotShedFabric() {
      for (String metal : new String[]{"copper", "andesite", "brass"}) {
         var chips = pieces(metal + "_table_cloth", EMPTY);
         assertFalse(chips.isEmpty());
         assertTrue(java.util.Collections.disjoint(chips, EnumSet.of(UTIL_FLUFF, UTIL_THREAD, FIBRE, UTIL_CANVAS)));
      }
   }

   @Test
   void eachMaterialUsesItsOwnDyePalette() {
      for (String type : new String[]{"shulker_box", "bed", "banner", "wall_banner", "candle", "candle_cake",
            "toolbox", "postbox", "seat", "table_cloth"}) {
         String namespace = switch (type) {
            case "toolbox", "postbox", "seat", "table_cloth" -> "create";
            default -> "minecraft";
         };
         var colours = new HashSet<Integer>();
         for (String dye : new String[]{"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
               "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"}) {
            String path = dye + "_" + type;
            assertTrue(matches(namespace, path), path);
            assertNotEquals(-1, tint(path, -1));
            assertTrue(colours.add(tint(path, -1)), path);
         }
      }
      assertNotEquals(tint("red_toolbox", -1), tint("red_postbox", -1));
      assertNotEquals(tint("red_bed", -1), tint("red_shulker_box", -1));
      assertNotEquals(-1, tint("shulker_box", -1));
      assertNotEquals(-1, tint("candle", -1));
   }

   @Test
   void smallOpaqueClustersLeaveTransparentSpace() throws Exception {
      for (DebrisKind kind : values()) {
         if (!kind.name().startsWith("UTIL_")) continue;
         String path = "/assets/true_impact/textures/particle/" + kind.texture + ".png";
         try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            var image = ImageIO.read(in);
            assertEquals(kind.pixels(), image.getWidth(), path);
            assertEquals(kind.pixels(), image.getHeight(), path);
            int pixels = 0;
            for (int y = 0; y < kind.pixels(); y++) {
               for (int x = 0; x < kind.pixels(); x++) {
                  int alpha = image.getRGB(x, y) >>> 24;
                  if (alpha > 0) {
                     assertEquals(255, alpha, path);
                     pixels++;
                  }
               }
            }
            assertTrue(pixels >= 3 && pixels <= 14, path);
         }
      }
   }

   @Test void vanillaChainDropsOnlyOpenSquareLinksInTheVanillaPalette() throws Exception {
      var links = pieces("chain", EMPTY);
      assertEquals(EnumSet.of(UTIL_LINK_SIDE, UTIL_LINK_END, UTIL_LINK_UPPER, UTIL_LINK_BASE), links);
      for (var kind : links) {
         assertTrue(kind.openLink());
         try (var in = getClass().getResourceAsStream("/assets/true_impact/textures/particle/" + kind.texture + ".png")) {
            var art = ImageIO.read(in);
            var colors = new HashSet<Integer>();
            int count = 0;
            for (int y = 0; y < 6; y++) for (int x = 0; x < 6; x++) {
               int pixel = art.getRGB(x, y);
               if ((x == 1 || x == 3) && (y == 1 || y == 4)) assertEquals(255, pixel >>> 24);
               if ((pixel >>> 24) == 0) continue;
               assertTrue(x >= 1 && x <= 3 && y >= 1 && y <= 4 && (x != 2 || y == 1 || y == 4));
               colors.add(pixel);
               count++;
            }
            assertEquals(9, count);
            assertEquals(java.util.Set.of(0xff252c3d, 0xff3e4453, 0xff495065), colors);
         }
      }
   }

}
