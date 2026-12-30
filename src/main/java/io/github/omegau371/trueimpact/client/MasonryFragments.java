package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.HashMap;
import java.util.Map;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Break patterns for shaped stone, earth, block minerals and milled timber. */
final class MasonryFragments {
   private MasonryFragments() {}

   // Every cycle keeps a slot for a crop of the actual block. The first slot survives a one-chip budget.
   private enum Cut {
      STONE(MAS_BROKEN, MAS_FACET, null, MAS_BROKEN, null),
      DRESSED(MAS_PRESSED, MAS_FACET, null, MAS_TILE),
      POLISHED(MAS_FACET, MAS_TILE, null, MAS_GLINT),
      PILLAR(MAS_RIB, MAS_PRESSED, null, MAS_RIB),
      BEDDED(MAS_PLATE, MAS_TILE, null, MAS_PLATE),
      POROUS(MAS_PUMICE, MAS_FINES, null, MAS_BROKEN),
      SANDSTONE(MAS_BROKEN, MAS_SAND, null, MAS_FINES),
      VEINED(MAS_FISSURE, MAS_FACET, null, MAS_GLINT),
      CRYSTALLINE(MAS_CLEAVAGE, MAS_PRISM, null, MAS_GLINT),
      PRISMARINE(MAS_PRISM, MAS_TILE, null, MAS_FACET),
      SPIKE(MAS_SPIRE, MAS_FACET, null, MAS_FINES),
      LAVA_ROCK(MAS_FISSURE, MAS_MOLTEN, null, MAS_BROKEN, null),
      GLASSY(MAS_CLEAVAGE, MAS_FACET, null, MAS_PLATE),
      WEEPING(MAS_CLEAVAGE, MAS_TEAR, null, MAS_FACET, null),
      CEMENT(MAS_PRESSED, MAS_BROKEN, null, MAS_FINES),
      COAL(COAL_CHUNK, MAS_FISSURE, null, MAS_FINES),
      LAPIS(LAPIS_CHIP, MAS_FACET, null, MAS_GLINT),
      POWDER(MAS_FINES, MAS_SAND, null, MAS_FINES, MAS_FINES),
      SAND(MAS_SAND, MAS_FINES, null, MAS_SAND),
      EARTH(MAS_CLOD, MAS_FINES, null, MAS_CLOD),
      GRAVELLY(MAS_CLOD, PEBBLE, null, MAS_FINES),
      ROOTED(MAS_ROOT, MAS_CLOD, null, MAS_ROOT),
      TURF(MAS_TURF, MAS_CLOD, null, MAS_ROOT, MAS_CLOD),
      NYLIUM(MAS_TURF, MAS_FISSURE, null, MAS_TURF, MAS_PUMICE),
      MUD(MAS_MUD, MAS_CLOD, null, MAS_MUD),
      PACKED(MAS_CLAY, MAS_ROOT, null, MAS_CLOD),
      CLAY(MAS_CLAY, MAS_CLOD, null, MAS_CLAY),
      STALK(MAS_NODE, MAS_REED, null, MAS_REED),
      SPLIT(MAS_REED, MAS_NODE, null, MAS_REED),
      MOSAIC(MAS_REED, MAS_TILE, null, MAS_NODE);

      final DebrisKind[] cycle;

      Cut(DebrisKind... cycle) {
         this.cycle = cycle;
      }
   }

   // Exact IDs keep cut copper, unrelated modded walls and actual brick families on their own routes.
   private record Entry(String namespace, Family family, Cut cut) {}
   private static final Map<String, Entry> BLOCKS;

   static {
      var blocks = new HashMap<String, Entry>();
      for (String wood : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry",
         "crimson", "warped"}) {
         add(blocks, new Entry("minecraft", Family.BOARD, null), wood + "_slab", wood + "_stairs");
      }
      add(blocks, new Entry("minecraft", Family.METAL, null), "iron_block", "netherite_block");
      add(blocks, new Entry("minecraft", Family.BAMBOO, Cut.STALK), "bamboo_block");
      add(blocks, new Entry("minecraft", Family.BAMBOO, Cut.SPLIT), "bamboo_slab", "bamboo_stairs");
      add(blocks, new Entry("minecraft", Family.BAMBOO, Cut.MOSAIC), "bamboo_mosaic", "bamboo_mosaic_slab", "bamboo_mosaic_stairs");
      for (String colour : new String[]{"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
         "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"}) {
         rock(blocks, Cut.CEMENT, colour + "_concrete");
         soil(blocks, Cut.POWDER, colour + "_concrete_powder");
      }
      soil(blocks, Cut.SAND, "sand", "suspicious_sand", "red_sand", "soul_sand");
      soil(blocks, Cut.EARTH, "dirt", "dirt_path", "farmland", "soul_soil");
      soil(blocks, Cut.GRAVELLY, "coarse_dirt");
      soil(blocks, Cut.ROOTED, "rooted_dirt");
      soil(blocks, Cut.TURF, "grass_block", "podzol", "mycelium");
      soil(blocks, Cut.MUD, "mud");
      soil(blocks, Cut.PACKED, "packed_mud");
      soil(blocks, Cut.CLAY, "clay");
      rock(blocks, Cut.NYLIUM, "crimson_nylium", "warped_nylium");
      rock(blocks, Cut.COAL, "coal_block");
      rock(blocks, Cut.LAPIS, "lapis_block");
      rock(blocks, Cut.STONE, "infested_stone", "infested_cobblestone", "petrified_oak_slab");
      rock(blocks, Cut.POROUS, "end_stone", "netherrack");
      rock(blocks, Cut.BEDDED, "infested_deepslate", "smooth_basalt");
      rock(blocks, Cut.PILLAR, "polished_basalt", "purpur_pillar");
      rock(blocks, Cut.SPIKE, "pointed_dripstone", "dripstone_block");
      rock(blocks, Cut.CRYSTALLINE, "calcite");
      rock(blocks, Cut.GLASSY, "obsidian");
      rock(blocks, Cut.WEEPING, "crying_obsidian");
      rock(blocks, Cut.LAVA_ROCK, "magma_block");
      rock(blocks, Cut.DRESSED, "purpur_block", "chiseled_tuff", "chiseled_polished_blackstone", "chiseled_sandstone",
         "chiseled_red_sandstone", "cut_sandstone", "cut_sandstone_slab", "cut_red_sandstone", "cut_red_sandstone_slab");
      rock(blocks, Cut.POLISHED, "smooth_stone", "smooth_stone_slab");
      variants(blocks, Cut.STONE, false, false, "stone");
      variants(blocks, Cut.STONE, false, true, "andesite", "granite", "diorite", "blackstone");
      variants(blocks, Cut.POROUS, false, true, "tuff");
      variants(blocks, Cut.BEDDED, false, true, "polished_deepslate", "deepslate_tile");
      variants(blocks, Cut.DRESSED, false, false, "purpur");
      variants(blocks, Cut.CRYSTALLINE, false, false, "quartz", "smooth_quartz");
      variants(blocks, Cut.SANDSTONE, true, true, "sandstone", "red_sandstone");
      variants(blocks, Cut.POLISHED, true, false, "polished_andesite", "polished_diorite", "polished_granite",
         "smooth_sandstone", "smooth_red_sandstone");
      variants(blocks, Cut.POLISHED, true, true, "polished_tuff", "polished_blackstone");
      variants(blocks, Cut.PRISMARINE, true, true, "prismarine");
      variants(blocks, Cut.PRISMARINE, true, false, "dark_prismarine");

      create(blocks, Cut.VEINED, "asurine", "crimsite", "ochrum", "veridium");
      create(blocks, Cut.POROUS, "scoria", "scorchia");
      create(blocks, Cut.STONE, "limestone");
      for (String stone : new String[]{"andesite", "asurine", "calcite", "crimsite", "deepslate", "diorite", "dripstone",
         "granite", "limestone", "ochrum", "scorchia", "scoria", "tuff", "veridium"}) {
         create(blocks, Cut.BEDDED, "layered_" + stone);
         create(blocks, Cut.PILLAR, stone + "_pillar");
         for (String form : new String[]{"", "_slab", "_stairs", "_wall"}) {
            create(blocks, Cut.DRESSED, "cut_" + stone + form);
            create(blocks, Cut.POLISHED, "polished_cut_" + stone + form);
         }
      }
      BLOCKS = Map.copyOf(blocks);
   }

   private static void variants(Map<String, Entry> blocks, Cut cut, boolean full, boolean wall, String... names) {
      for (String name : names) {
         if (full) rock(blocks, cut, name);
         rock(blocks, cut, name + "_stairs", name + "_slab");
         if (wall) rock(blocks, cut, name + "_wall");
      }
   }

   private static void rock(Map<String, Entry> blocks, Cut cut, String... paths) {
      add(blocks, new Entry("minecraft", Family.MASONRY, cut), paths);
   }

   private static void soil(Map<String, Entry> blocks, Cut cut, String... paths) {
      add(blocks, new Entry("minecraft", Family.SEDIMENT, cut), paths);
   }

   private static void create(Map<String, Entry> blocks, Cut cut, String... paths) {
      add(blocks, new Entry("create", Family.MASONRY, cut), paths);
   }

   private static void add(Map<String, Entry> blocks, Entry entry, String... paths) {
      for (String path : paths) {
         if (blocks.put(path, entry) != null) throw new IllegalStateException("Duplicate material " + path);
      }
   }

   static Family identify(String namespace, String path) {
      var entry = BLOCKS.get(path);
      return entry != null && entry.namespace.equals(namespace) ? entry.family : null;
   }

   static DebrisKind piece(String path, DeviceState state, int index) {
      var entry = BLOCKS.get(path);
      if (entry == null || entry.cut == null) return null;
      var cycle = entry.cut.cycle;
      int slot = index % cycle.length;
      if (entry.cut == Cut.TURF && slot == 0 && state.on("snowy")) return FLAKE;
      if (path.equals("farmland") && state.number("moisture") > 0 && slot == 1) return MAS_MUD;
      return cycle[slot];
   }

   static int tint(String path, DeviceState state, DebrisKind kind, int base, int biome) {
      // Most masks are neutral. Recover their midtones from the loaded pack without washing out highlights.
      // A dirt icon has no grass tint and a nylium side has both crust and host in it.
      int colour = switch (kind) {
         case MAS_MOLTEN, MAS_TEAR, LAPIS_CHIP, COAL_CHUNK -> 0xffffff;
         case FLAKE -> 0xeef7fc;
         case MAS_ROOT -> path.equals("packed_mud") ? 0xc5a162 : 0xb88b63;
         case MAS_TURF -> switch (path) {
            case "grass_block" -> biome == -1 ? 0x709447 : biome;
            case "podzol" -> 0x704820;
            case "mycelium" -> 0x907884;
            case "warped_nylium" -> 0x328577;
            case "crimson_nylium" -> 0xac2828;
            default -> base;
         };
         default -> {
            if (path.equals("farmland") && state.number("moisture") > 0) yield scale(base, 155);
            if (path.equals("dirt_path") && kind == MAS_CLOD) yield 0x947941;
            yield base;
         }
      };
      return scale(colour, kind == MAS_GLINT ? 338 : 297);
   }

   private static int scale(int rgb, int factor) {
      int red = Math.min(255, (rgb >> 16 & 255) * factor >> 8);
      int green = Math.min(255, (rgb >> 8 & 255) * factor >> 8);
      int blue = Math.min(255, (rgb & 255) * factor >> 8);
      return red << 16 | green << 8 | blue;
   }
}
