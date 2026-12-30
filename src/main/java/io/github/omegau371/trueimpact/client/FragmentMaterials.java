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
         if (frame == Family.WOOD_WINDOW) vanilla.put(material + "_fence", Family.BOARD);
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
         case "shaft", "powered_shaft", "andesite_encased_shaft", "brass_encased_shaft",
            "metal_girder_encased_shaft" -> Family.AXLE;
         case "belt" -> Family.BELT;
         case "mechanical_drill" -> Family.DRILL;
         case "mechanical_saw" -> Family.SAW;
         case "encased_fan" -> Family.FAN;
         case "crushing_wheel" -> Family.CRUSHER;
         case "millstone" -> Family.MILL;
         case "mechanical_mixer" -> Family.MIXER;
         case "mechanical_press" -> Family.PRESS;
         case "mechanical_arm", "deployer" -> Family.ARM;
         case "mechanical_crafter" -> Family.CRAFTER;
         case "brass_casing" -> Family.BRASS_CASE;
         case "sail_frame" -> Family.CHASSIS;
         case "mechanical_roller" -> Family.ROLLER;
         case "mechanical_harvester", "mechanical_plough" -> Family.CUTTER;
         case "mechanical_piston", "sticky_mechanical_piston", "mechanical_piston_head",
            "piston_extension_pole" -> Family.PISTON;
         case "linear_chassis", "secondary_linear_chassis", "radial_chassis", "sticker",
            "andesite_casing" -> Family.CHASSIS;
         case "gantry_carriage" -> Family.GANTRY;
         case "gantry_shaft" -> Family.RACK;
         case "water_wheel", "large_water_wheel", "water_wheel_structure" -> Family.WHEEL;
         case "flywheel" -> Family.FLYWHEEL;
         case "mechanical_bearing", "windmill_bearing", "clockwork_bearing", "turntable" -> Family.BEARING;
         case "gearbox", "clutch", "gearshift", "sequenced_gearshift", "rotation_speed_controller" -> Family.DRIVE;
         case "creative_motor" -> Family.MOTOR;
         case "hand_crank" -> Family.CRANK;
         case "copper_valve_handle" -> Family.HANDLE;
         case "speedometer", "stressometer", "factory_gauge" -> Family.DIAL;
         case "cuckoo_clock", "mysterious_cuckoo_clock" -> Family.CLOCK;
         case "weighted_ejector" -> Family.EJECTOR;
         case "brass_belt_funnel", "brass_funnel", "brass_tunnel", "smart_chute" -> Family.BRASS_GATE;
         case "andesite_belt_funnel", "andesite_funnel", "andesite_tunnel", "chute", "depot",
            "item_hatch" -> Family.CHUTE;
         case "portable_storage_interface", "packager", "repackager", "package_frogport" -> Family.PORT;
         case "item_vault", "creative_crate" -> Family.VAULT;
         case "large_bogey", "small_bogey", "cart_assembler", "minecart_anchor" -> Family.BOGEY;
         case "track", "controller_rail" -> Family.RAIL;
         case "controls", "contraption_controls", "track_station", "track_signal",
            "track_observer", "elevator_contact", "train_door", "train_trapdoor", "railway_casing" -> Family.CONTROLS;
         case "schematicannon" -> Family.CANNON;
         case "blaze_burner", "lit_blaze_burner" -> Family.BURNER;
         case "fluid_pipe" -> Family.PIPE;
         case "glass_fluid_pipe" -> Family.CLEAR_PIPE;
         case "encased_fluid_pipe" -> Family.CASED_PIPE;
         case "smart_fluid_pipe" -> Family.SMART_PIPE;
         case "fluid_valve" -> Family.VALVE;
         case "mechanical_pump" -> Family.PUMP;
         case "fluid_tank" -> Family.TANK;
         case "copper_casing" -> Family.COPPER_CASE;
         case "creative_fluid_tank" -> Family.CREATIVE_TANK;
         case "hose_pulley" -> Family.HOSE;
         case "item_drain" -> Family.DRAIN;
         case "spout" -> Family.SPOUT;
         case "portable_fluid_interface" -> Family.FLUID_PORT;
         case "basin" -> Family.BASIN;
         case "steam_engine" -> Family.STEAM;
         case "steam_whistle", "steam_whistle_extension" -> Family.WHISTLE;
         case "copper_backtank" -> Family.BACKTANK;
         case "nozzle" -> Family.NOZZLE;
         case "elevator_pulley", "pulley_magnet" -> Family.LIFT_PULLEY;
         case "netherite_backtank" -> Family.ARMOURED_TANK;
         case "honey" -> Family.HONEY;
         case "chocolate" -> Family.CHOCOLATE;
         case "rope" -> Family.ROPE;
         case "rope_pulley" -> Family.DRUM;
         case "chain_conveyor", "encased_chain_drive", "adjustable_chain_gearshift" -> Family.CHAIN;
         case "brass_block", "brass_bars", "brass_ladder", "brass_scaffolding", "brass_door" -> Family.BRASS;
         case "copper_bars", "copper_ladder", "copper_scaffolding", "copper_door" -> Family.COPPER;
         case "zinc_block", "andesite_alloy_block", "industrial_iron_block" -> Family.ALLOY;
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
