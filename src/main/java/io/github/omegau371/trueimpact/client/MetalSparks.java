package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;

/** A brief shower needs a sliding contact or a fast closing speed AND an exposed ferrous part.
 * The damage material alone also includes soft metals, gems and metal-framed devices. */
final class MetalSparks {
   private MetalSparks() {}

   private enum Surface { NONE, FITTINGS, FERROUS }

   static int amount(String namespace, String path, Family family, boolean scrape, boolean fast, int allowance) {
      if (allowance <= 0 || !(scrape || fast)) return 0;
      // A scrape can spend its whole two-particle allowance. On impact keep at least one real fragment.
      if (!scrape && allowance == 1) return 0;
      return switch (surface(namespace, path, family)) {
         case NONE -> 0;
         case FITTINGS -> scrape ? 1 : Math.clamp(allowance / 6, 1, 2);
         case FERROUS -> scrape ? Math.min(2, allowance) : Math.clamp(allowance / 3, 1, 3);
      };
   }

   private static Surface surface(String namespace, String path, Family family) {
      return switch (namespace) {
         case "minecraft" -> switch (path) {
            case "iron_block", "netherite_block", "iron_bars", "iron_door", "iron_trapdoor", "chain",
               "anvil", "chipped_anvil", "damaged_anvil", "heavy_weighted_pressure_plate", "hopper",
               "cauldron", "water_cauldron", "powder_snow_cauldron", "lava_cauldron", "heavy_core" -> Surface.FERROUS;
            case "rail", "activator_rail", "detector_rail", "stonecutter", "smithing_table",
               "blast_furnace", "spawner", "trial_spawner", "vault" -> Surface.FITTINGS;
            default -> Surface.NONE;
         };
         case "create" -> create(path, family);
         case "aeronautics" -> switch (family) {
            case AXLE, ALLOY_ROTOR, SMART_ROTOR -> Surface.FITTINGS;
            default -> Surface.NONE;
         };
         case "simulated" -> switch (path) {
            case "iron_handle", "spring", "torsion_spring", "auger_shaft", "auger_cog" -> Surface.FERROUS;
            case "swivel_bearing", "rope_connector", "rope_winch", "directional_gearshift", "analog_transmission",
               "physics_assembler", "docking_connector", "paired_docking_connector" -> Surface.FITTINGS;
            default -> family == Family.SIMULATED && path.endsWith("_portable_engine") ? Surface.FITTINGS : Surface.NONE;
         };
         case "offroad" -> switch (path) {
            case "rockcutting_wheel" -> Surface.FERROUS;
            case "borehead_bearing", "wheel_mount" -> Surface.FITTINGS;
            default -> Surface.NONE;
         };
         default -> Surface.NONE;
      };
   }

   private static Surface create(String path, Family family) {
      // Mixed families must be checked by ID. Industrial iron shares ALLOY with zinc, and a bracket can be wood.
      return switch (path) {
         case "industrial_iron_block", "weathered_iron_block", "shadow_steel_casing", "metal_bracket",
            "metal_girder", "metal_girder_encased_shaft", "shaft", "powered_shaft", "chain_conveyor" -> Surface.FERROUS;
         case "andesite_alloy_block", "andesite_bars", "andesite_door", "andesite_ladder", "andesite_scaffolding",
            "train_door", "train_trapdoor", "item_vault", "chute", "item_hatch" -> Surface.FITTINGS;
         default -> switch (family) {
            case DRILL, SAW, CUTTER, PRESS, RACK -> Surface.FERROUS;
            case AXLE, ARM, CHAIN, DRIVE, GANTRY, BEARING, MOTOR, FAN, MIXER, ROLLER, RAIL, BOGEY,
               DRUM, WINCH, LIFT_PULLEY, IRON_WINDOW, ARMOURED_TANK -> Surface.FITTINGS;
            default -> Surface.NONE;
         };
      };
   }
}
