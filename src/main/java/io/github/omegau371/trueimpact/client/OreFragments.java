package io.github.omegau371.trueimpact.client;

import java.util.HashMap;
import java.util.Map;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** The vein and the host rock have separate palettes, even on a two-particle budget. */
final class OreFragments {
   private record Ore(String namespace, DebrisKind... cycle) {}
   private static final Map<String, Ore> ORES;

   static {
      var ores = new HashMap<String, Ore>();
      pair(ores, "minecraft", "coal", COAL_CHUNK, COAL_CHUNK);
      pair(ores, "minecraft", "iron", IRON_NODULE, IRON_GRIT);
      pair(ores, "minecraft", "copper", COPPER_NODULE, COPPER_GRIT);
      pair(ores, "minecraft", "gold", GOLD_NUGGET, GOLD_GRIT);
      pair(ores, "minecraft", "lapis", LAPIS_CHIP, LAPIS_CHIP);
      pair(ores, "minecraft", "redstone", REDSTONE_CHIP, REDSTONE_CHIP);
      pair(ores, "minecraft", "diamond", DIAMOND, DIAMOND_CHIP);
      pair(ores, "minecraft", "emerald", EMERALD, EMERALD_CHIP);
      pair(ores, "create", "zinc", ZINC_NODULE, ZINC_GRIT);
      ores.put("nether_quartz_ore", vein("minecraft", QUARTZ_POINT, NETHERRACK_CHIP, QUARTZ_POINT));
      ores.put("nether_gold_ore", vein("minecraft", GOLD_GRIT, NETHERRACK_CHIP, GOLD_GRIT));
      ores.put("gilded_blackstone", vein("minecraft", GOLD_GRIT, BLACKSTONE_CHIP, GOLD_GRIT));

      // Solid ore blocks have no host. Raw gold already has its own RAW_GOLD cycle.
      ores.put("raw_iron_block", new Ore("minecraft", IRON_NODULE, IRON_GRIT, null, IRON_GRIT));
      ores.put("raw_copper_block", new Ore("minecraft", COPPER_NODULE, COPPER_GRIT, null, COPPER_GRIT));
      ores.put("raw_zinc_block", new Ore("create", ZINC_NODULE, ZINC_GRIT, null, ZINC_GRIT));
      ores.put("ancient_debris", new Ore("minecraft", ANCIENT_PLATE, ANCIENT_CHIP, null, ANCIENT_CHIP));
      ORES = Map.copyOf(ores);
   }

   private OreFragments() {}

   private static void pair(Map<String, Ore> ores, String namespace, String name, DebrisKind main, DebrisKind fine) {
      ores.put(name + "_ore", vein(namespace, main, STONE_CHIP, fine));
      ores.put("deepslate_" + name + "_ore", vein(namespace, main, SHALE_CHIP, fine));
   }

   private static Ore vein(String namespace, DebrisKind main, DebrisKind host, DebrisKind fine) {
      // Null slots keep the original TerrainParticle crop, including the active resource pack.
      return new Ore(namespace, main, host, null, fine, host, null);
   }

   static boolean matches(String namespace, String path) {
      Ore ore = ORES.get(path);
      return ore != null && ore.namespace.equals(namespace);
   }

   static DebrisKind piece(String path, int index) {
      Ore ore = ORES.get(path);
      return ore == null ? null : ore.cycle[index % ore.cycle.length];
   }
}
