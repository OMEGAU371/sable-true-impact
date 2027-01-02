package io.github.omegau371.trueimpact.client;

import java.util.HashMap;
import java.util.Map;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Vanilla plants, reef material, shells and heads. All observations belong to the pre-break state. */
final class NaturalFragments {
   private NaturalFragments() {}

   private enum Mix {
      GRASS(NAT_BLADE, NAT_FROND, null, NAT_BLADE),
      SHOOT(NAT_LEAFLET, NAT_BLADE, null),
      SAPLING(NAT_LEAFLET, NAT_TWIG, null, NAT_FROND),
      BLOSSOM(NAT_PETAL, NAT_LEAFLET, NAT_TWIG, null),
      FLOWER(NAT_PETAL, NAT_BLADE, NAT_BELL, null),
      FLOWER_HEAD(NAT_PETAL, NAT_BELL, NAT_SEED, null),
      STEM(NAT_RUSH, NAT_BLADE, null),
      CANE(NAT_RUSH, NAT_RUSH, null),
      ROOTS(NAT_ROOT, NAT_TWIG, null, NAT_ROOT),
      BUSH(NAT_TWIG, NAT_ROOT, null),
      VINE(NAT_CURL, NAT_FROND, null),
      MOSS(NAT_MOSS, NAT_LEAFLET, null, NAT_MOSS),
      CACTUS(NAT_PRICKLE, NAT_RIND, NAT_PULP, null),
      MELON(NAT_RIND, NAT_PULP, NAT_SEED, null, NAT_PULP),
      CARVED(NAT_RIND, NAT_PULP, null),
      BERRIES(NAT_BERRY, NAT_FROND, NAT_CURL, null),
      GRAIN(NAT_GRAIN, NAT_STRAW, null, NAT_STRAW),
      BEETS(NAT_BEET, NAT_BLADE, null),
      CARROTS(NAT_CARROT, NAT_BLADE, null),
      POTATOES(NAT_TUBER, NAT_BLADE, null),
      COCOA(NAT_BEAN, NAT_RIND, null),
      BUD(NAT_CAP, NAT_RIND, null),
      CAP(NAT_CAP, NAT_GILL, NAT_SPORE, null),
      GILLS(NAT_GILL, NAT_GILL, null),
      FUNGUS(NAT_CAP, NAT_SPORE, null, NAT_CURL),
      WART(NAT_CAP, NAT_SPORE, null, NAT_CAP),
      POD(NAT_RIND, NAT_SPORE, null),
      REEF(NAT_CORAL, NAT_REEF, null, NAT_CORAL),
      CORAL(NAT_REEF, NAT_POLYP, null),
      FAN(NAT_FAN, NAT_POLYP, null, NAT_FAN),
      DEAD(NAT_REEF, NAT_CORAL, null),
      DEAD_FAN(NAT_FAN, NAT_REEF, null),
      BONE(NAT_BONE, NAT_PLATE, null),
      WEB(NAT_SILK, NAT_SILK, null),
      DRY(NAT_PORE, NAT_PORE, null),
      WET(NAT_DAMP, WATER_DROP, null, NAT_DAMP, WATER_DROP),
      SPAWN(NAT_SPAWN, NAT_SPAWN, null),
      SHELL(NAT_SHELL, NAT_SCALE, null, NAT_SHELL),
      HATCH(NAT_CRACK, NAT_SHELL, NAT_SCALE, null),
      // Vanilla uses soul sand for every skull's particle icon. A terrain slot would add brown sand.
      SKULL(NAT_BONE, NAT_PLATE, NAT_BONE),
      TROPHY(NAT_PLATE, NAT_SCALE, NAT_PLATE),
      HORNED(NAT_SCALE, NAT_HORN, NAT_PLATE);

      private final DebrisKind[] cycle;

      Mix(DebrisKind... cycle) {
         this.cycle = cycle;
      }
   }

   private static final Map<String, Mix> CORALS = corals();

   private static Map<String, Mix> corals() {
      var result = new HashMap<String, Mix>();
      for (var species : new String[]{"tube", "brain", "bubble", "fire", "horn"}) {
         String live = species + "_coral", dead = "dead_" + live;
         result.put(live, Mix.CORAL);
         result.put(live + "_block", Mix.REEF);
         result.put(dead, Mix.DEAD);
         result.put(dead + "_block", Mix.DEAD);
         for (var suffix : new String[]{"_fan", "_wall_fan"}) {
            result.put(live + suffix, Mix.FAN);
            result.put(dead + suffix, Mix.DEAD_FAN);
         }
      }
      return Map.copyOf(result);
   }

   static Family identify(String namespace, String path) {
      return "minecraft".equals(namespace) && mix(path, DeviceState.EMPTY) != null ? Family.NATURAL : null;
   }

   static DebrisKind piece(String path, DeviceState state, int index) {
      Mix mix = mix(path, state);
      return mix == null ? null : mix.cycle[index % mix.cycle.length];
   }

   static boolean fleshy(String path) {
      Mix kind = mix(path, DeviceState.EMPTY);
      return kind == Mix.MELON || kind == Mix.CARVED || kind == Mix.CACTUS;
   }

   // Large breaks may leave only one or two slots per fruit. Vary the first part across
   // neighbouring blocks so a whole row of melons does not emit rind alone.
   static DebrisKind burstPiece(String path, DeviceState state, int index, int count, int cell) {
      if (count < 3 && (path.equals("melon") || path.equals("pumpkin"))) {
         return Mix.MELON.cycle[Math.floorMod(cell + index, 3)];
      }
      return piece(path, state, index);
   }

   private static Mix mix(String path, DeviceState state) {
      return switch (path) {
         case "oak_sapling", "spruce_sapling", "birch_sapling", "acacia_sapling", "jungle_sapling",
            "dark_oak_sapling", "mangrove_propagule", "azalea" -> Mix.SAPLING;
         case "flowering_azalea", "cherry_sapling" -> Mix.BLOSSOM;
         case "short_grass", "tall_grass", "seagrass", "tall_seagrass", "fern", "large_fern" -> Mix.GRASS;
         case "vine", "kelp", "kelp_plant", "twisting_vines", "twisting_vines_plant", "weeping_vines",
            "weeping_vines_plant", "crimson_roots", "warped_roots" -> Mix.VINE;
         case "cave_vines", "cave_vines_plant" -> state.on("berries") ? Mix.BERRIES : Mix.VINE;
         case "sweet_berry_bush" -> state.number("age") >= 2 ? Mix.BERRIES : Mix.SHOOT;
         case "bamboo" -> switch (state.value("leaves")) {
            case "small", "large" -> Mix.STEM;
            default -> Mix.CANE;
         };
         case "sugar_cane", "bamboo_sapling", "big_dripleaf_stem" -> Mix.CANE;
         case "lily_pad", "big_dripleaf", "small_dripleaf", "nether_sprouts" -> Mix.SHOOT;
         case "moss_block", "moss_carpet" -> Mix.MOSS;
         case "dead_bush" -> Mix.BUSH;
         case "mangrove_roots", "muddy_mangrove_roots", "hanging_roots" -> Mix.ROOTS;
         case "wheat" -> state.number("age") >= 7 ? Mix.GRAIN : Mix.GRASS;
         case "beetroots" -> state.number("age") >= 3 ? Mix.BEETS : Mix.SHOOT;
         case "carrots" -> state.number("age") >= 7 ? Mix.CARROTS : Mix.SHOOT;
         case "potatoes" -> state.number("age") >= 7 ? Mix.POTATOES : Mix.SHOOT;
         case "cocoa" -> state.number("age") >= 2 ? Mix.COCOA : Mix.BUD;
         case "melon", "pumpkin" -> Mix.MELON;
         case "carved_pumpkin" -> Mix.CARVED;
         case "pumpkin_stem", "melon_stem", "attached_pumpkin_stem", "attached_melon_stem" -> Mix.CANE;
         case "cactus" -> Mix.CACTUS;
         case "red_mushroom", "red_mushroom_block", "brown_mushroom", "brown_mushroom_block" -> Mix.CAP;
         case "mushroom_stem" -> Mix.GILLS;
         case "warped_fungus", "crimson_fungus" -> Mix.FUNGUS;
         case "nether_wart" -> state.number("age") >= 3 ? Mix.WART : Mix.BUD;
         case "warped_wart_block", "nether_wart_block" -> Mix.WART;
         case "chorus_plant" -> Mix.POD;
         case "chorus_flower" -> state.number("age") >= 5 ? Mix.POD : Mix.FLOWER;
         case "torchflower_crop" -> Mix.SHOOT;
         case "pitcher_crop" -> state.number("age") >= 4 && upper(state) ? Mix.FLOWER : Mix.SHOOT;
         case "pitcher_plant", "sunflower" -> upper(state) ? Mix.FLOWER_HEAD : Mix.STEM;
         case "lilac", "peony", "rose_bush" -> upper(state) ? Mix.FLOWER : Mix.SHOOT;
         case "allium", "azure_bluet", "blue_orchid", "cornflower", "dandelion", "lily_of_the_valley",
            "orange_tulip", "oxeye_daisy", "pink_petals", "pink_tulip", "poppy", "red_tulip", "spore_blossom",
            "torchflower", "white_tulip", "wither_rose" -> Mix.FLOWER;
         case "dragon_egg" -> Mix.SHELL;
         case "turtle_egg", "sniffer_egg" -> state.number("hatch") > 0 ? Mix.HATCH : Mix.SHELL;
         case "frogspawn" -> Mix.SPAWN;
         case "bone_block" -> Mix.BONE;
         case "cobweb" -> Mix.WEB;
         case "sponge" -> Mix.DRY;
         case "wet_sponge" -> Mix.WET;
         case "skeleton_skull", "skeleton_wall_skull", "wither_skeleton_skull", "wither_skeleton_wall_skull" -> Mix.SKULL;
         case "dragon_head", "dragon_wall_head", "piglin_head", "piglin_wall_head" -> Mix.HORNED;
         case "zombie_head", "zombie_wall_head", "creeper_head", "creeper_wall_head", "player_head", "player_wall_head" -> Mix.TROPHY;
         default -> CORALS.get(path);
      };
   }

   private static boolean upper(DeviceState state) {
      return "upper".equals(state.value("half"));
   }

   static int tint(String path, DeviceState state, DebrisKind kind, int base) {
      return tint(path, state, kind, base, -1);
   }

   /** A flower's particle icon mixes the petals with its stalk. Colour these parts separately.
    * Neutral masks retain a highlight above the mean of the block texture. */
   static int tint(String path, DeviceState state, DebrisKind kind, int base, int biome) {
      return switch (kind) {
         case NAT_PETAL, NAT_BELL -> petal(path);
         case NAT_FROND, NAT_LEAFLET, NAT_CURL, NAT_BLADE, NAT_RUSH -> green(path, state, base, biome);
         case NAT_TWIG -> switch (path) {
            case "mangrove_roots", "muddy_mangrove_roots", "dead_bush", "hanging_roots" -> highlight(base);
            case "cherry_sapling" -> 0x543746;
            case "spruce_sapling", "dark_oak_sapling" -> 0x68462b;
            default -> 0x956a3b;
         };
         case NAT_BERRY -> path.equals("sweet_berry_bush") ? 0xd52617 : 0xffb135;
         case NAT_CAP -> switch (path) {
            case "cocoa" -> state.number("age") == 1 ? 0xb59142 : 0x9ca24b;
            case "warped_fungus" -> 0x14b485;
            case "crimson_fungus" -> 0xb3262c;
            default -> highlight(base);
         };
         case NAT_SPORE -> switch (path) {
            case "crimson_fungus", "warped_fungus" -> 0xff8836;
            case "brown_mushroom", "brown_mushroom_block", "red_mushroom", "red_mushroom_block" -> 0xffead2;
            case "chorus_flower", "chorus_plant" -> 0xb889be;
            default -> highlight(base);
         };
         case NAT_SEED -> switch (path) {
            case "melon" -> 0x44261c;
            case "sunflower" -> 0x7b4e24;
            default -> 0xedd490;
         };
         case NAT_PULP -> switch (path) {
            case "melon" -> 0xf35954;
            case "cactus" -> 0xc4cf7c;
            default -> 0xffaf48;
         };
         case NAT_RIND -> path.equals("cocoa") && state.number("age") >= 2 ? 0xbc7134 : highlight(base);
         case NAT_PRICKLE -> 0xbacf88;
         case NAT_SHELL, NAT_CRACK -> switch (path) {
            case "sniffer_egg" -> 0xb9402b;
            case "dragon_egg" -> 0x291835;
            default -> 0xfff1c9;
         };
         case NAT_SCALE -> switch (path) {
            case "turtle_egg" -> 0x51b6a0;
            case "sniffer_egg" -> 0x55aa69;
            case "dragon_egg" -> 0x60246f;
            default -> head(path);
         };
         case NAT_HORN -> path.startsWith("piglin") ? 0xffe3b8 : 0x9854aa;
         case NAT_PLATE, NAT_BONE -> path.equals("bone_block") ? highlight(base) : head(path);
         case NAT_SILK, NAT_GILL, NAT_GRAIN, NAT_STRAW, NAT_CARROT, NAT_BEET, NAT_TUBER, NAT_BEAN, NAT_SPAWN -> 0xffffff;
         default -> highlight(base);
      };
   }

   private static int green(String path, DeviceState state, int base, int biome) {
      if (biome != -1) return highlight(DebrisKind.foliageColor(base, biome));
      return switch (path) {
         case "wheat" -> state.number("age") < 4 ? 0x228c19 : 0x7b9e32;
         case "spruce_sapling" -> 0x456b41;
         case "oak_sapling", "dark_oak_sapling", "jungle_sapling" -> 0x448c27;
         case "cherry_sapling" -> 0xe693bd;
         case "pitcher_crop", "pitcher_plant" -> 0x7b9657;
         case "crimson_fungus" -> 0x8d2224;
         case "warped_fungus" -> 0x1b9e8c;
         case "chorus_flower" -> 0x895679;
         case "torchflower", "torchflower_crop" -> 0x237e54;
         case "wither_rose" -> 0x4b592d;
         case "allium", "azure_bluet", "blue_orchid", "cornflower", "dandelion", "lilac", "lily_of_the_valley",
            "orange_tulip", "oxeye_daisy", "peony", "pink_petals", "pink_tulip", "poppy", "red_tulip", "rose_bush",
            "spore_blossom", "sunflower", "white_tulip" -> 0x4c9730;
         default -> highlight(base);
      };
   }

   private static int petal(String path) {
      return switch (path) {
         case "poppy", "rose_bush", "red_tulip" -> 0xf13633;
         case "orange_tulip", "torchflower" -> 0xff9826;
         case "sunflower", "dandelion" -> 0xffdf38;
         case "cherry_sapling", "pink_petals" -> 0xffc0e5;
         case "pink_tulip" -> 0xf8c8ff;
         case "peony" -> 0xf79adf;
         case "spore_blossom", "flowering_azalea" -> 0xef76bd;
         case "blue_orchid" -> 0x3ec2ff;
         case "cornflower" -> 0x657dff;
         case "allium" -> 0xc694f4;
         case "lilac" -> 0xd77bd3;
         case "chorus_flower" -> 0xffe6fc;
         case "pitcher_crop", "pitcher_plant" -> 0x93a8f4;
         case "wither_rose" -> 0x463630;
         default -> 0xfcfdfc;
      };
   }

   private static int head(String path) {
      if (path.startsWith("wither_")) return 0x433e40;
      if (path.startsWith("skeleton_")) return 0xc6c6c6;
      if (path.startsWith("zombie_")) return 0x708647;
      if (path.startsWith("creeper_")) return 0x68bb54;
      if (path.startsWith("piglin_")) return 0xe19b81;
      if (path.startsWith("dragon_")) return 0x342a44;
      return 0xb38365;
   }

   private static int highlight(int rgb) {
      int r = Math.min(255, (rgb >> 16 & 255) * 6 / 5);
      int g = Math.min(255, (rgb >> 8 & 255) * 6 / 5);
      int b = Math.min(255, (rgb & 255) * 6 / 5);
      return r << 16 | g << 8 | b;
   }
}
