package io.github.omegau371.trueimpact.client;

import java.util.HashMap;
import java.util.Map;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Public block properties and animation flags only. A container never sheds its inventory. */
final class UtilityFragments {
   @FunctionalInterface
   private interface Pattern {
      DebrisKind piece(DeviceState state, int index);
   }

   private record Rule(String namespace, int tint, Pattern pattern) {}
   private static final Map<String, Rule> RULES = new HashMap<>();
   private static final String[] SHELF_SLOTS = {
      "slot_0_occupied", "slot_1_occupied", "slot_2_occupied",
      "slot_3_occupied", "slot_4_occupied", "slot_5_occupied"
   };

   private UtilityFragments() {}

   // The five visible links each keep a one-texel wire, even on the thin crossed model.
   static final int LINKS = 5;

   static boolean matches(String namespace, String path) {
      Rule rule = RULES.get(path);
      return rule != null && rule.namespace.equals(namespace);
   }

   static DebrisKind piece(String path, DeviceState state, int index) {
      Rule rule = RULES.get(path);
      return rule == null ? null : rule.pattern.piece(state, index);
   }

   static int tint(String path, int fallback) {
      Rule rule = RULES.get(path);
      return rule == null || rule.tint == -1 ? fallback : rule.tint;
   }

   // Build cycles only once, not for each particle. Null keeps a crop from the active block texture.
   private static Pattern cycle(DebrisKind... kinds) {
      return (state, i) -> kinds[i % kinds.length];
   }

   private static Pattern when(String flag, Pattern active, Pattern idle) {
      return (state, i) -> (state.on(flag) ? active : idle).piece(state, i);
   }

   private static void register(String namespace, String path, int tint, Pattern pattern) {
      if (RULES.putIfAbsent(path, new Rule(namespace, tint, pattern)) != null) {
         throw new IllegalStateException("Duplicate utility block " + path);
      }
   }

   private static void vanilla(String path, Pattern pattern) {
      register("minecraft", path, -1, pattern);
   }

   private static void create(String path, Pattern pattern) {
      register("create", path, -1, pattern);
   }

   private static Pattern chest(DebrisKind latch) {
      return when("ti_open", cycle(UTIL_HINGE, UTIL_LID, UTIL_STAVE, latch, UTIL_LID),
         cycle(latch, UTIL_STAVE, UTIL_LID, UTIL_HINGE, UTIL_STAVE));
   }

   private static DebrisKind shelf(DeviceState state, int index) {
      int slot = index % 6;
      if (state.on(SHELF_SLOTS[slot])) return (slot & 1) == 0 ? UTIL_BOOK : UTIL_PAGE;
      return slot % 3 == 0 ? UTIL_STAVE : WOOD_SLIVER;
   }

   private static DebrisKind brewing(DeviceState state, int index) {
      return switch (index % 6) {
         case 0 -> state.on("ti_active") ? UTIL_BUBBLE : UTIL_ROD;
         case 1 -> state.on("has_bottle_0") ? UTIL_VIAL : UTIL_GRATE;
         case 2 -> UTIL_ROD;
         case 3 -> state.on("has_bottle_1") ? UTIL_VIAL : STONE_CHIP;
         case 4 -> UTIL_GRATE;
         default -> state.on("has_bottle_2") ? UTIL_VIAL : STONE_CHIP;
      };
   }

   private static Pattern cauldron(DebrisKind content) {
      return (state, i) -> switch (i % 6) {
         case 0 -> UTIL_RIM;
         case 2 -> UTIL_FOOT;
         case 4 -> UTIL_SCALE;
         default -> state.number("level") > (i % 6) / 2 ? content : UTIL_SCALE;
      };
   }

   private static DebrisKind hive(DeviceState state, int index) {
      return switch (index % 5) {
         case 0 -> state.number("honey_level") == 5 ? HONEY_BEAD : UTIL_COMB;
         case 1, 4 -> UTIL_STAVE;
         case 2 -> UTIL_COMB;
         default -> null;
      };
   }

   private static DebrisKind compost(DeviceState state, int index) {
      // The slatted wooden box has no barrel hoops. A full box is about half wood by volume.
      int fill = state.number("level");
      int slot = index % 12;
      if (fill == 8 && slot == 1) return UTIL_MEAL;
      if ((slot & 1) != 0 && fill >= switch (slot) {
         case 1 -> 1;
         case 7 -> 2;
         case 5 -> 4;
         case 11 -> 5;
         case 3 -> 6;
         default -> 7;
      }) return UTIL_COMPOST;
      return switch (slot % 6) {
         case 0, 3 -> SPLINTER;
         case 2 -> GENERIC_2;
         case 5 -> GENERIC_4;
         default -> null;
      };
   }

   private static DebrisKind trial(boolean vault, DeviceState state, int index) {
      if (index % 5 == 0) {
         boolean live = vault ? switch (state.value("vault_state")) {
            case "active", "unlocking", "ejecting" -> true;
            default -> false;
         } : switch (state.value("trial_spawner_state")) {
            case "active", "waiting_for_reward_ejection", "ejecting_reward" -> true;
            default -> false;
         };
         if (live) return state.on("ominous") ? UTIL_SOUL_CINDER : UTIL_CINDER;
      }
      return switch (index % 5) {
         case 1, 4 -> vault ? UTIL_LOCK : UTIL_CAGE;
         case 2 -> state.on("ominous") ? UTIL_CORE : ANDESITE_RIVET;
         case 3 -> STEEL_CHIP;
         default -> UTIL_CAGE;
      };
   }

   private static DebrisKind anchor(DeviceState state, int index) {
      int slot = index % 8;
      if ((slot & 1) == 0) return state.number("charges") > slot / 2 ? UTIL_CHARGE : UTIL_OBSIDIAN;
      return slot == 3 ? UTIL_END_CHIP : null;
   }

   private static DebrisKind candle(DeviceState state, int index) {
      return switch (index % 5) {
         case 0 -> state.on("lit") && !state.on("waterlogged") ? UTIL_CINDER : UTIL_WAX;
         case 2 -> UTIL_WICK;
         case 3 -> state.number("candles") >= 3 ? UTIL_WICK : UTIL_WAX;
         default -> UTIL_WAX;
      };
   }

   private static Pattern campfire(DebrisKind fire) {
      return (state, i) -> switch (i % 5) {
         case 0 -> state.on("lit") && !state.on("waterlogged") ? fire : UTIL_CHAR;
         case 1, 4 -> WOOD_SLIVER;
         case 2 -> UTIL_CHAR;
         default -> null;
      };
   }

   private static Pattern bell(DebrisKind rim, DebrisKind glint) {
      return (state, i) -> switch (i % 5) {
         case 0 -> state.on("ti_active") || state.on("powered") ? glint : rim;
         case 1 -> UTIL_CLAPPER;
         case 2, 4 -> rim;
         default -> "ceiling".equals(state.value("attachment")) ? UTIL_HINGE : WOOD_SLIVER;
      };
   }

   private static Pattern lantern(DebrisKind glass) {
      return (state, i) -> switch (i % 4) {
         case 0, 3 -> glass;
         case 1 -> UTIL_LANTERN;
         default -> state.on("hanging") ? CHAIN_LINK : UTIL_SCALE;
      };
   }

   private static void storage() {
      vanilla("chest", chest(UTIL_LATCH));
      vanilla("trapped_chest", chest(UTIL_TRAP_LATCH));
      vanilla("ender_chest", when("ti_open", cycle(UTIL_MOTE, UTIL_END_CHIP, UTIL_END_LATCH, UTIL_OBSIDIAN),
         cycle(UTIL_END_LATCH, UTIL_END_CHIP, UTIL_OBSIDIAN, UTIL_END_CHIP)));
      vanilla("barrel", (state, i) -> switch (i % 4) {
         case 0 -> state.on("open") ? UTIL_LID : UTIL_HOOP;
         case 1 -> UTIL_STAVE;
         case 2 -> "up".equals(state.value("facing")) ? UTIL_HOOP : WOOD_SLIVER;
         default -> state.on("open") ? UTIL_HOOP : UTIL_STAVE;
      });
      register("minecraft", "shulker_box", 0xac7aac, SHELL);
      vanilla("bookshelf", cycle(UTIL_BOOK, UTIL_STAVE, UTIL_PAGE, WOOD_SLIVER, null));
      vanilla("chiseled_bookshelf", UtilityFragments::shelf);
      vanilla("lectern", when("has_book", cycle(UTIL_PAGE, UTIL_BOOK, UTIL_STAVE, UTIL_PAGE),
         cycle(UTIL_STAVE, WOOD_SLIVER, null)));
      vanilla("decorated_pot", when("cracked", cycle(UTIL_CLAY, CERAMIC, UTIL_CLAY, null),
         cycle(UTIL_CLAY, null, CERAMIC)));
      vanilla("flower_pot", cycle(UTIL_CLAY, CERAMIC, null));
      for (String plant : new String[]{"acacia_sapling", "allium", "azalea_bush", "azure_bluet", "bamboo",
            "birch_sapling", "blue_orchid", "brown_mushroom", "cactus", "cherry_sapling", "cornflower",
            "crimson_fungus", "crimson_roots", "dandelion", "dark_oak_sapling", "dead_bush", "fern",
            "flowering_azalea_bush", "jungle_sapling", "lily_of_the_valley", "mangrove_propagule",
            "oak_sapling", "orange_tulip", "oxeye_daisy", "pink_tulip", "poppy", "red_mushroom",
            "red_tulip", "spruce_sapling", "torchflower", "warped_fungus", "warped_roots", "white_tulip",
            "wither_rose"}) {
         vanilla("potted_" + plant, cycle(UTIL_CLAY, UTIL_COMPOST, CERAMIC, null));
      }
   }

   private static void workstations() {
      vanilla("crafting_table", cycle(UTIL_GRID, WOOD_SLIVER, UTIL_TOOL, UTIL_STAVE, null));
      vanilla("cartography_table", cycle(UTIL_MAP, UTIL_PAGE, UTIL_STAVE, UTIL_QUILL));
      vanilla("smithing_table", cycle(UTIL_ANVIL, UTIL_TOOL, UTIL_SCALE, UTIL_STAVE));
      vanilla("fletching_table", cycle(UTIL_QUILL, WOOD_SLIVER, UTIL_THREAD, UTIL_STAVE, null));
      vanilla("loom", cycle(UTIL_SHUTTLE, UTIL_THREAD, WOOD_SLIVER, UTIL_THREAD, null));
      vanilla("stonecutter", cycle(UTIL_BLADE, STONE_CHIP, UTIL_BLADE, WOOD_SLIVER));
      vanilla("grindstone", cycle(GRINDSTONE, UTIL_HINGE, STONE_CHIP, WOOD_SLIVER));
      vanilla("anvil", cycle(UTIL_ANVIL, UTIL_SCALE, UTIL_FOOT, UTIL_ANVIL));
      vanilla("chipped_anvil", cycle(UTIL_ANVIL, UTIL_SCALE, UTIL_FOOT, UTIL_SCALE));
      vanilla("damaged_anvil", cycle(UTIL_SCALE, UTIL_ANVIL, UTIL_SCALE, UTIL_SCALE));
      vanilla("furnace", when("lit", cycle(UTIL_CINDER, UTIL_FIREBRICK, UTIL_CHAR, STONE_CHIP),
         cycle(UTIL_FIREBRICK, STONE_CHIP, UTIL_FIREBRICK, null)));
      vanilla("blast_furnace", when("lit", cycle(UTIL_CINDER, UTIL_GRATE, UTIL_FIREBRICK, UTIL_CHAR, UTIL_SCALE),
         cycle(UTIL_GRATE, UTIL_FIREBRICK, UTIL_SCALE, STONE_CHIP)));
      vanilla("smoker", when("lit", cycle(UTIL_CINDER, UTIL_STAVE, UTIL_GRATE, UTIL_CHAR),
         cycle(UTIL_GRATE, WOOD_SLIVER, UTIL_FIREBRICK, UTIL_STAVE)));
      vanilla("campfire", campfire(UTIL_CINDER));
      vanilla("soul_campfire", campfire(UTIL_SOUL_CINDER));
      vanilla("bell", bell(UTIL_BELL_RIM, UTIL_GLINT));
      vanilla("brewing_stand", UtilityFragments::brewing);
      vanilla("cauldron", cycle(UTIL_RIM, UTIL_SCALE, UTIL_FOOT));
      vanilla("water_cauldron", cauldron(WATER_DROP));
      vanilla("powder_snow_cauldron", cauldron(UTIL_SNOW));
      vanilla("lava_cauldron", cycle(UTIL_RIM, LAVA_BEAD, UTIL_FOOT, LAVA_DROP, UTIL_SCALE));
      vanilla("composter", UtilityFragments::compost);
      vanilla("beehive", UtilityFragments::hive);
      vanilla("bee_nest", UtilityFragments::hive);
      vanilla("honeycomb_block", cycle(UTIL_COMB, null, UTIL_COMB));
   }

   private static void special() {
      vanilla("enchanting_table", cycle(UTIL_RUNE, UTIL_BOOK, UTIL_OBSIDIAN, DIAMOND_CHIP, UTIL_PAGE));
      vanilla("beacon", when("ti_active", cycle(UTIL_STAR, SHARD, UTIL_PRISM, UTIL_OBSIDIAN),
         cycle(UTIL_PRISM, SHARD, UTIL_OBSIDIAN, SLIVER)));
      vanilla("conduit", when("ti_active", cycle(UTIL_PEARL, UTIL_NAUTILUS, UTIL_PRISM, UTIL_NAUTILUS),
         cycle(UTIL_NAUTILUS, UTIL_PRISM, UTIL_NAUTILUS)));
      vanilla("respawn_anchor", UtilityFragments::anchor);
      vanilla("end_portal_frame", when("eye", cycle(UTIL_PEARL, UTIL_END_CHIP, UTIL_PRISM),
         cycle(UTIL_END_CHIP, UTIL_PRISM, null)));
      vanilla("lodestone", cycle(UTIL_CORE, STONE_CHIP, UTIL_SCALE, STONE_CHIP));
      vanilla("heavy_core", cycle(UTIL_CORE, UTIL_FOOT, UTIL_SCALE));
      vanilla("spawner", when("ti_active", cycle(UTIL_CINDER, UTIL_CAGE, UTIL_CAGE, STEEL_CHIP),
         cycle(UTIL_CAGE, STEEL_CHIP, UTIL_CAGE)));
      vanilla("trial_spawner", (state, i) -> trial(false, state, i));
      vanilla("vault", (state, i) -> trial(true, state, i));
   }

   private static void lighting() {
      for (String prefix : new String[]{"", "wall_"}) {
         vanilla(prefix + "torch", cycle(UTIL_CINDER, WOOD_SLIVER, UTIL_CHAR));
         vanilla("soul_" + prefix + "torch", cycle(UTIL_SOUL_CINDER, WOOD_SLIVER, UTIL_CHAR));
      }
      vanilla("lantern", lantern(UTIL_LAMP));
      vanilla("soul_lantern", lantern(UTIL_SOUL_LAMP));
      register("minecraft", "candle", 0xfef0b3, CANDLE);
      register("minecraft", "candle_cake", 0xfef0b3, CANDLE_CAKE);
      vanilla("cake", (state, i) -> CakeFragments.piece(state.number("bites"), false, i));
      vanilla("glowstone", cycle(UTIL_GLOW, UTIL_GLOW, null));
      vanilla("shroomlight", cycle(UTIL_SPORE, null, UTIL_SPORE));
      vanilla("sea_lantern", cycle(UTIL_PRISM, UTIL_PEARL, SHARD, UTIL_PRISM));
      vanilla("sea_pickle", when("waterlogged", cycle(UTIL_LICHEN, UTIL_PICKLE, UTIL_PICKLE),
         cycle(UTIL_PICKLE, null)));
      vanilla("glow_lichen", cycle(UTIL_LICHEN, null, UTIL_LICHEN));
      vanilla("jack_o_lantern", cycle(UTIL_CINDER, UTIL_RIND, UTIL_RIND, null));
      vanilla("end_rod", cycle(UTIL_END_ROD, SLIVER, UTIL_END_ROD));
      vanilla("ochre_froglight", cycle(UTIL_OCHRE, SLIVER, UTIL_OCHRE));
      vanilla("pearlescent_froglight", cycle(UTIL_PEARLY, SLIVER, UTIL_PEARLY));
      vanilla("verdant_froglight", cycle(UTIL_VERDANT, SLIVER, UTIL_VERDANT));
   }

   private static void furnishings() {
      vanilla("ladder", cycle(UTIL_RUNG, WOOD_SLIVER, UTIL_RUNG, null));
      vanilla("scaffolding", when("bottom", cycle(UTIL_TIE, UTIL_BAMBOO, UTIL_BAMBOO),
         cycle(UTIL_BAMBOO, UTIL_BAMBOO, UTIL_TIE)));
      vanilla("chain", cycle(UTIL_LINK_SIDE, UTIL_LINK_END, UTIL_LINK_UPPER, UTIL_LINK_BASE));
      vanilla("iron_bars", cycle(HW_BAR, null, HW_WEB, HW_BAR));
      for (String wood : new String[]{"oak", "birch", "spruce", "acacia", "dark_oak", "jungle",
            "mangrove", "cherry", "bamboo", "crimson", "warped"}) {
         for (String mount : new String[]{"_", "_wall_"}) {
            vanilla(wood + mount + "sign", cycle(SPLINTER, null, SPLINTER));
            vanilla(wood + mount + "hanging_sign", cycle(CHAIN_LINK, SPLINTER, null, SPLINTER));
         }
      }
      create("stock_ticker", cycle(UTIL_TICKET, ANDESITE_RIVET, WOOD_SLIVER, UTIL_CLIP));
      create("experience_block", cycle(UTIL_XP, null, UTIL_XP));
      create("andesite_ladder", cycle(ANDESITE_RIVET, STEEL_CHIP, UTIL_GRATE));
      create("andesite_scaffolding", cycle(UTIL_GRATE, ANDESITE_RIVET, STEEL_CHIP));
      create("clipboard", when("written", cycle(UTIL_TICKET, UTIL_CLIP, UTIL_STAVE, UTIL_PAGE),
         cycle(UTIL_CLIP, UTIL_PAGE, UTIL_STAVE)));
      create("placard", cycle(UTIL_CLIP, UTIL_STAVE, UTIL_PAGE));
      create("schematic_table", cycle(UTIL_BLUEPRINT, ANDESITE_RIVET, UTIL_STAVE, UTIL_PAGE));
      create("desk_bell", bell(UTIL_BELL_RIM, UTIL_GLINT));
      create("peculiar_bell", bell(UTIL_CLAPPER, UTIL_GLINT));
      create("haunted_bell", bell(UTIL_CLAPPER, UTIL_SOUL_CINDER));
      create("andesite_table_cloth", cycle(ANDESITE_RIVET, WOOD_SLIVER, null));
      create("brass_table_cloth", cycle(BRASS_BEZEL, WOOD_SLIVER, null));
      create("copper_table_cloth", cycle(COPPER_SEAM, STEEL_CHIP, null));
   }

   private static final Pattern SHELL = when("ti_open", cycle(UTIL_SHELL_RIB, UTIL_SHULKER, UTIL_SHULKER),
      cycle(UTIL_SHULKER, null, UTIL_SHULKER));
   private static final Pattern BED = (state, i) -> switch (i % 5) {
      case 0 -> "head".equals(state.value("part")) ? UTIL_FLUFF : UTIL_LINEN;
      case 1 -> UTIL_LINEN;
      case 3 -> FIBRE;
      case 2 -> WOOD_SLIVER;
      default -> UTIL_FLUFF;
   };
   private static final Pattern CANDLE = UtilityFragments::candle;
   private static final Pattern CANDLE_CAKE = (state, i) -> CakeFragments.piece(0, true, i);
   private static final Pattern BANNER = cycle(UTIL_LINEN, UTIL_THREAD, WOOD_SLIVER, UTIL_LINEN);
   private static final Pattern TOOLBOX = when("ti_open", cycle(UTIL_DRAWER, UTIL_ENAMEL, UTIL_HINGE, UTIL_ENAMEL),
      cycle(UTIL_ENAMEL, UTIL_LATCH, UTIL_ENAMEL, WOOD_SLIVER));
   private static final Pattern POSTBOX = when("open", cycle(UTIL_HINGE, UTIL_ENAMEL, UTIL_MAIL_SLOT),
      cycle(UTIL_MAIL_SLOT, UTIL_ENAMEL, UTIL_ENAMEL));
   // Create's particle sprite is the dyed top. Keep its tiny button in the original crop.
   private static final Pattern SEAT = cycle(UTIL_LINEN, FIBRE, UTIL_FLUFF, null);
   private static final Pattern TABLE = cycle(UTIL_CANVAS, FIBRE, null, UTIL_THREAD, UTIL_CANVAS);

   // Different materials use different ramps for the same dye. In particular, Create's toolbox
   // particle icon is always dark oak, so a sprite average would lose the entire painted shell.
   private static void colour(String dye, int shell, int bed, int banner, int wax,
                              int toolbox, int postbox, int seat, int table) {
      register("minecraft", dye + "_shulker_box", shell, SHELL);
      register("minecraft", dye + "_bed", bed, BED);
      register("minecraft", dye + "_banner", banner, BANNER);
      register("minecraft", dye + "_wall_banner", banner, BANNER);
      register("minecraft", dye + "_candle", wax, CANDLE);
      register("minecraft", dye + "_candle_cake", wax, CANDLE_CAKE);
      register("create", dye + "_toolbox", toolbox, TOOLBOX);
      register("create", dye + "_postbox", postbox, POSTBOX);
      register("create", dye + "_seat", seat, SEAT);
      register("create", dye + "_table_cloth", table, TABLE);
   }

   static {
      storage();
      workstations();
      special();
      lighting();
      furnishings();
      colour("light_blue", 0x3eceff, 0x29a8ed, 0x46d2ff, 0x2bb1fc, 0x54556e, 0x5f9fc4, 0x4ec6d9, 0xdbfeec);
      colour("light_gray", 0x9d9d91, 0x929489, 0xaaaaa1, 0x989b8f, 0x76685f, 0x8b8b84, 0xa6a69e, 0xb7baae);
      colour("black",      0x202025, 0x1d1d23, 0x191a1f, 0x302e48, 0x322b24, 0x2c2d34, 0x2f2f34, 0x36585d);
      colour("blue",       0x3739b1, 0x425abe, 0x4045bd, 0x4861ce, 0x434253, 0x435896, 0x4870c0, 0xb7d7e6);
      colour("brown",      0x86532d, 0x8b5731, 0x895631, 0x8f5932, 0x492f16, 0x724f3c, 0x90664b, 0xeecfab);
      colour("cyan",       0x1999aa, 0x129695, 0x19a5ae, 0x149f9e, 0x5a5d50, 0x3d888c, 0x27b2b3, 0xb2edd1);
      colour("gray",       0x464a4f, 0x637275, 0x4b5256, 0x67797b, 0x4a433c, 0x3f4446, 0x4d595f, 0xa9a19a);
      colour("green",      0x647f28, 0x597618, 0x668321, 0x5d7b18, 0x59623c, 0x367d4d, 0x288b44, 0xb7e1a3);
      colour("lime",       0x7ed91d, 0x79ce1a, 0x87de1f, 0x7edd1a, 0x61672f, 0x629c43, 0x6dcb35, 0xe3fcb2);
      colour("magenta",    0xdb44ce, 0xc339b9, 0xe352d8, 0xcf3ac4, 0x624043, 0xd577b5, 0xec6fc4, 0xffdaf0);
      colour("orange",     0xff860b, 0xff7e0d, 0xff8e17, 0xff8108, 0x763a0e, 0xe29453, 0xfaa343, 0xfff2a8);
      colour("pink",       0xff99c7, 0xfc7ba8, 0xffaacf, 0xff83b6, 0x6e413d, 0xffafc8, 0xffb5c9, 0xfff0e3);
      colour("purple",     0x8229c5, 0x7f28be, 0x9233cf, 0x872bcc, 0x574460, 0x9253a3, 0xb259cb, 0xffcff3);
      colour("red",        0xb12726, 0xba2d28, 0xc12f2a, 0xc5312c, 0x431a0f, 0xa03b4a, 0xbc3d43, 0xffbda3);
      colour("white",      0xffffff, 0xffffff, 0xffffff, 0xffffff, 0xb8a093, 0xdcdcd6, 0xffffff, 0xe9e4d1);
      colour("yellow",     0xffee25, 0xffd91d, 0xffed30, 0xffd43e, 0x8b5f1c, 0xebb855, 0xf9c847, 0xffffaf);
   }
}
