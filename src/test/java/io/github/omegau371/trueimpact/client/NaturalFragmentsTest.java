package io.github.omegau371.trueimpact.client;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static io.github.omegau371.trueimpact.client.NaturalFragments.*;
import static org.junit.jupiter.api.Assertions.*;

class NaturalFragmentsTest {
   private static final DeviceState EMPTY = DeviceState.EMPTY;

   @Test void fastFruitBreaksStayWetAndTinyGrantsStillShowSeedsAndPulp() {
      for (String path : new String[]{"melon", "pumpkin"}) {
         assertTrue(fleshy(path));
         var row = new HashSet<DebrisKind>();
         for (int cell = -5; cell < -2; cell++) row.add(burstPiece(path, EMPTY, 0, 1, cell));
         assertEquals(Set.of(NAT_RIND, NAT_PULP, NAT_SEED), row);
         for (int i = 0; i < 5; i++) assertSame(piece(path, EMPTY, i), burstPiece(path, EMPTY, i, 5, 2));
      }
      assertTrue(fleshy("carved_pumpkin"));
      assertTrue(fleshy("cactus"));
      assertFalse(fleshy("bone_block"));
      assertFalse(fleshy("dead_bush"));
      assertSame(NAT_RIND, burstPiece("carved_pumpkin", EMPTY, 0, 1, 2));
      assertNotEquals(tint("melon", EMPTY, NAT_PULP, 0), tint("pumpkin", EMPTY, NAT_PULP, 0));
   }

   @Test void allNaturalBlocksHaveSpecificDebrisEvenAtOneSlot() {
      Set<String> paths = new HashSet<>(Arrays.asList("""
         acacia_sapling allium attached_melon_stem attached_pumpkin_stem azalea azure_bluet bamboo
         bamboo_sapling beetroots big_dripleaf big_dripleaf_stem birch_sapling blue_orchid bone_block
         brown_mushroom brown_mushroom_block cactus carrots carved_pumpkin cave_vines cave_vines_plant
         cherry_sapling chorus_flower chorus_plant cobweb cocoa cornflower creeper_head creeper_wall_head
         crimson_fungus crimson_roots dandelion dark_oak_sapling dead_bush dragon_egg dragon_head
         dragon_wall_head fern flowering_azalea frogspawn hanging_roots jungle_sapling kelp kelp_plant
         large_fern lilac lily_of_the_valley lily_pad mangrove_propagule mangrove_roots melon melon_stem
         moss_block moss_carpet muddy_mangrove_roots mushroom_stem nether_sprouts nether_wart
         nether_wart_block oak_sapling orange_tulip oxeye_daisy peony piglin_head piglin_wall_head
         pink_petals pink_tulip pitcher_crop pitcher_plant player_head player_wall_head poppy potatoes
         pumpkin pumpkin_stem red_mushroom red_mushroom_block red_tulip rose_bush seagrass short_grass
         skeleton_skull skeleton_wall_skull small_dripleaf sniffer_egg sponge spore_blossom spruce_sapling
         sugar_cane sunflower sweet_berry_bush tall_grass tall_seagrass torchflower torchflower_crop
         turtle_egg twisting_vines twisting_vines_plant vine warped_fungus warped_roots warped_wart_block
         weeping_vines weeping_vines_plant wet_sponge wheat white_tulip wither_rose wither_skeleton_skull
         wither_skeleton_wall_skull zombie_head zombie_wall_head
         """.trim().split("\\s+")));
      for (String colour : new String[]{"tube", "brain", "bubble", "horn", "fire"}) {
         for (String form : new String[]{"", "_block", "_fan", "_wall_fan"}) {
            paths.add(colour + "_coral" + form);
            paths.add("dead_" + colour + "_coral" + form);
         }
      }
      assertEquals(152, paths.size());
      for (String path : paths) {
         assertSame(Family.NATURAL, Family.identify("minecraft", path), path);
         assertNull(identify("other", path), path);
         assertNotNull(piece(path, EMPTY, 0), path);
         assertSame(piece(path, EMPTY, 0), Family.NATURAL.piece(path, 0), path);
      }
      for (String unknown : new String[]{"coral", "fake_coral_fan", "brain_coral_pipe", "giant_head", "redstone_torch"}) {
         assertNull(identify("minecraft", unknown));
      }
   }

   @Test void harvestRequiresRipenessAndBlossomsStayOnTheUpperHalf() {
      ripe("wheat", 7, NAT_GRAIN);
      ripe("beetroots", 3, NAT_BEET);
      ripe("potatoes", 7, NAT_TUBER);
      ripe("carrots", 7, NAT_CARROT);
      ripe("cocoa", 2, NAT_BEAN);
      ripe("sweet_berry_bush", 2, NAT_BERRY);
      for (String path : new String[]{"cave_vines", "cave_vines_plant"}) {
         assertSame(NAT_BERRY, piece(path, property("berries", "true"), 0));
         assertAbsent(path, property("berries", "false"), NAT_BERRY);
      }
      assertAbsent("bamboo", property("leaves", "none"), NAT_BLADE);
      assertSame(NAT_BLADE, piece("bamboo", property("leaves", "large"), 1));
      for (String path : new String[]{"sunflower", "lilac", "peony", "rose_bush", "pitcher_plant"}) {
         assertAbsent(path, property("half", "lower"), NAT_PETAL);
         assertSame(NAT_PETAL, piece(path, property("half", "upper"), 0));
      }
      assertAbsent("chorus_flower", property("age", "5"), NAT_PETAL);
      assertAbsent("carved_pumpkin", EMPTY, NAT_SEED);
   }

   @Test void drySpongeDeadCoralAndUncrackedEggsStayDistinct() {
      assertSame(WATER_DROP, piece("wet_sponge", EMPTY, 1));
      assertAbsent("sponge", EMPTY, WATER_DROP);
      for (String species : new String[]{"tube", "brain", "bubble", "horn", "fire"}) {
         String fan = species + "_coral_fan";
         assertSame(NAT_POLYP, piece(fan, EMPTY, 1));
         assertAbsent("dead_" + fan, EMPTY, NAT_POLYP);
      }
      for (String egg : new String[]{"sniffer_egg", "turtle_egg"}) {
         assertSame(NAT_SHELL, piece(egg, property("hatch", "0"), 0));
         assertSame(NAT_CRACK, piece(egg, property("hatch", "2"), 0));
      }
   }

   @Test void petalsAndSkullsAvoidUnrelatedIconColours() {
      int green = 0x459824;
      assertEquals(0xf13633, tint("poppy", EMPTY, NAT_PETAL, green));
      assertEquals(0x657dff, tint("cornflower", EMPTY, NAT_PETAL, green));
      assertNotEquals(tint("blue_orchid", EMPTY, NAT_BLADE, green), tint("blue_orchid", EMPTY, NAT_PETAL, green));
      assertEquals(tint("piglin_head", EMPTY, NAT_SCALE, 0), tint("piglin_wall_head", EMPTY, NAT_SCALE, 0x513e32));
      assertNotEquals(tint("skeleton_skull", EMPTY, NAT_BONE, 0), tint("wither_skeleton_skull", EMPTY, NAT_BONE, 0));
      assertNotEquals(tint("fern", EMPTY, NAT_BLADE, 0x8c8c8c, 0x338844),
                      tint("fern", EMPTY, NAT_BLADE, 0x8c8c8c, 0x99aa40));
      assertNotEquals(tint("horn_coral", EMPTY, NAT_REEF, 0xd8c742), tint("horn_coral", EMPTY, NAT_REEF, 0x84123a));
      assertTrue(NAT_PETAL.floats());
      assertFalse(NAT_CORAL.floats());
      assertTrue(NAT_DAMP.weight > NAT_PORE.weight);
   }

   @Test void authoredFragmentsRemainVisibleAtTheSmallestCrop() throws Exception {
      Set<String> images = new HashSet<>();
      for (var kind : values()) {
         if (!kind.name().startsWith("NAT_")) continue;
         String path = "/assets/true_impact/textures/particle/" + kind.texture + ".png";
         try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            var image = ImageIO.read(in);
            assertEquals(6, image.getWidth(), path);
            assertEquals(6, image.getHeight(), path);
            int[] pixels = image.getRGB(0, 0, 6, 6, null, 0, 6);
            assertTrue(images.add(Arrays.toString(pixels)), path);
            int ink = 0, centre = 0;
            for (int i = 0; i < pixels.length; i++) {
               if ((pixels[i] >>> 24) == 0) continue;
               ink++;
               if (i % 6 >= 2 && i % 6 < 4 && i / 6 >= 2 && i / 6 < 4) centre++;
            }
            assertTrue(ink >= 3 && ink <= 12 && centre >= 2, path);
         }
      }
      assertTrue(images.size() >= 38);
   }

   private static void ripe(String path, int at, DebrisKind mature) {
      assertAbsent(path, property("age", Integer.toString(at - 1)), mature);
      assertSame(mature, piece(path, property("age", Integer.toString(at)), 0));
   }

   private static DeviceState property(String name, String value) {
      return key -> key.equals(name) ? value : "";
   }

   private static void assertAbsent(String path, DeviceState state, DebrisKind kind) {
      for (int i = 0; i < 10; i++) assertNotSame(kind, piece(path, state, i), path);
   }
}
