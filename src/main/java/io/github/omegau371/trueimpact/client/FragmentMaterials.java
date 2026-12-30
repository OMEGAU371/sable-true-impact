package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.HashMap;
import java.util.Map;

/** Registered block names only. Optional integrations need no access to mod classes or block entities. */
final class FragmentMaterials {
   private static final Map<String, Family> VANILLA;
   private static final Map<String, Family> CREATE;

   static {
      var vanilla = new HashMap<String, Family>();
      var create = new HashMap<String, Family>();
      for (String wax : new String[]{"", "waxed_"}) {
         for (String patina : new String[]{"", "exposed_", "weathered_", "oxidized_"}) {
            String prefix = wax + patina;
            vanilla.put(prefix + (patina.isEmpty() ? "copper_block" : "copper"), Family.COPPER);
            for (String type : new String[]{"cut_copper", "cut_copper_stairs", "cut_copper_slab", "chiseled_copper",
                  "copper_grate", "copper_bulb", "copper_door", "copper_trapdoor"}) {
               vanilla.put(prefix + type, Family.COPPER);
            }
            for (String type : new String[]{"copper_shingles", "copper_shingle_slab", "copper_shingle_stairs",
                  "copper_tiles", "copper_tile_slab", "copper_tile_stairs"}) {
               create.put(prefix + type, Family.COPPER);
            }
         }
      }
      for (String material : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove",
            "cherry", "bamboo", "crimson", "warped", "industrial_iron", "ornate_iron", "weathered_iron"}) {
         Family frame = material.endsWith("_iron") ? Family.IRON_WINDOW : Family.WOOD_WINDOW;
         create.put(material + "_window", frame);
         create.put(material + "_window_pane", frame);
      }
      VANILLA = Map.copyOf(vanilla);
      CREATE = Map.copyOf(create);
   }

   private FragmentMaterials() {}

   static Family vanilla(String path) {
      return switch (path) {
         case "water" -> Family.WATER;
         case "lava" -> Family.LAVA;
         case "gold_block" -> Family.GOLD;
         case "raw_gold_block" -> Family.RAW_GOLD;
         case "honey_block" -> Family.HONEY;
         case "slime_block" -> Family.SLIME;
         default -> VANILLA.getOrDefault(path, Family.DEFAULT);
      };
   }

   static Family create(String path) {
      return switch (path) {
         case "cogwheel", "large_cogwheel" -> Family.COG;
         case "andesite_encased_cogwheel", "andesite_encased_large_cogwheel" -> Family.GEARBOX;
         case "brass_encased_cogwheel", "brass_encased_large_cogwheel" -> Family.BRASS_GEARBOX;
         case "shaft", "gantry_shaft", "powered_shaft", "andesite_encased_shaft", "brass_encased_shaft",
            "metal_girder_encased_shaft", "mechanical_bearing", "windmill_bearing", "clockwork_bearing" -> Family.AXLE;
         case "belt", "elevator_pulley", "hose_pulley" -> Family.BELT;
         case "rope" -> Family.ROPE;
         case "rope_pulley" -> Family.DRUM;
         case "chain_conveyor", "encased_chain_drive", "adjustable_chain_gearshift" -> Family.CHAIN;
         case "brass_block", "brass_bars", "brass_ladder", "brass_scaffolding", "brass_door" -> Family.BRASS;
         case "copper_bars", "copper_ladder", "copper_scaffolding", "copper_door" -> Family.COPPER;
         case "zinc_block", "raw_zinc_block", "andesite_alloy_block", "industrial_iron_block" -> Family.ALLOY;
         case "cardboard_block" -> Family.CARDBOARD;
         case "bound_cardboard_block" -> Family.BOUND_BOARD;
         case "rose_quartz_block", "rose_quartz_tiles", "small_rose_quartz_tiles", "rose_quartz_lamp" -> Family.ROSE;
         case "framed_glass_door", "framed_glass_trapdoor" -> Family.GLASS;
         default -> CREATE.getOrDefault(path, Family.DEFAULT);
      };
   }

   static Family simulated(String path) {
      return switch (path) {
         case "auger_shaft", "swivel_bearing", "rope_connector" -> Family.AXLE;
         case "rope_winch" -> Family.DRUM;
         case "spring", "torsion_spring" -> Family.COIL;
         default -> Family.DEFAULT;
      };
   }

   static Family aeronautics(String path) {
      return switch (path) {
         case "wooden_propeller" -> Family.WOOD_ROTOR;
         case "andesite_propeller" -> Family.ALLOY_ROTOR;
         case "smart_propeller" -> Family.SMART_ROTOR;
         case "propeller_bearing", "gyroscopic_propeller_bearing" -> Family.AXLE;
         case "levitite" -> Family.LIFT;
         case "pearlescent_levitite" -> Family.PEARL;
         default -> Family.DEFAULT;
      };
   }
}
