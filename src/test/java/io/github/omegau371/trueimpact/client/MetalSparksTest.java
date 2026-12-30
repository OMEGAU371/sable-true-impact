package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetalSparksTest {
   private static int amount(String id, boolean scrape, boolean fast, int slots) {
      int split = id.indexOf(':');
      String namespace = id.substring(0, split), path = id.substring(split + 1);
      return MetalSparks.amount(namespace, path, Family.identify(namespace, path), scrape, fast, slots);
   }

   @Test void ordinaryBreaksAndStationaryMachinesNeverSupplyTheirOwnContactSpeed() {
      for (String id : new String[]{"minecraft:iron_block", "minecraft:netherite_block", "minecraft:iron_door",
         "minecraft:chain", "create:mechanical_saw", "create:shaft", "simulated:spring", "offroad:rockcutting_wheel"}) {
         assertEquals(0, amount(id, false, false, 12), id);
      }
   }

   @Test void exposedMetalIncludesHardwareAndDevicesOutsideTheMetalFamily() {
      for (String id : new String[]{"minecraft:iron_block", "minecraft:netherite_block", "minecraft:iron_bars",
         "minecraft:iron_trapdoor", "minecraft:iron_door", "minecraft:chain", "minecraft:hopper", "minecraft:cauldron",
         "minecraft:heavy_weighted_pressure_plate", "minecraft:anvil", "minecraft:chipped_anvil", "minecraft:damaged_anvil",
         "create:industrial_iron_block", "create:weathered_iron_block", "create:metal_girder", "create:metal_bracket",
         "create:mechanical_saw", "create:mechanical_drill", "create:mechanical_press", "create:shaft",
         "simulated:iron_handle", "simulated:auger_shaft", "simulated:torsion_spring", "offroad:rockcutting_wheel"}) {
         assertEquals(2, amount(id, true, false, 2), id);
         assertEquals(3, amount(id, false, true, 12), id);
      }
   }

   @Test void mixedAssembliesSpendFewerSlotsOnTheirFittings() {
      for (String id : new String[]{"minecraft:rail", "minecraft:stonecutter", "minecraft:blast_furnace",
         "create:track", "create:mechanical_mixer", "create:encased_fan", "create:ornate_iron_window",
         "create:brass_encased_shaft", "create:rope_pulley", "aeronautics:propeller_bearing",
         "simulated:blue_portable_engine", "simulated:swivel_bearing", "offroad:wheel_mount"}) {
         assertEquals(1, amount(id, true, false, 2), id);
         assertEquals(2, amount(id, false, true, 12), id);
      }
   }

   @Test void softMetalsOreWoodAndIndependentEffectsStayOutOfTheSparkPath() {
      for (String id : new String[]{"minecraft:gold_block", "minecraft:light_weighted_pressure_plate", "minecraft:powered_rail",
         "minecraft:copper_block", "minecraft:waxed_oxidized_copper_grate", "minecraft:iron_ore", "minecraft:raw_iron_block",
         "minecraft:diamond_block", "minecraft:oak_door", "minecraft:oak_fence_gate", "minecraft:lightning_rod",
         "minecraft:redstone_wire", "minecraft:redstone_torch", "minecraft:campfire", "minecraft:soul_fire",
         "create:brass_block", "create:zinc_block", "create:copper_bars", "create:wooden_bracket", "create:oak_window",
         "create:cogwheel", "create:lit_blaze_burner", "simulated:iron_nameplate", "simulated:laser_pointer",
         "simulated:copper_handle", "aeronautics:wooden_propeller", "other:iron_block", "other:metal_girder"}) {
         assertEquals(0, amount(id, true, true, 12), id);
      }
   }

   @Test void aScrapeAndFastContactNeverStackOrConsumeTheLastBreakChip() {
      for (String id : new String[]{"minecraft:iron_block", "create:track"}) {
         assertEquals(0, amount(id, true, true, -1));
         assertEquals(0, amount(id, true, true, 0));
         assertEquals(0, amount(id, false, true, 1));
         assertEquals(1, amount(id, true, false, 1));
         for (int n = 2; n <= 72; n++) {
            int hit = amount(id, false, true, n), drag = amount(id, true, false, n);
            assertTrue(hit >= 1 && hit < n && hit <= 3);
            assertTrue(drag >= 1 && drag <= n && drag <= 2);
            assertEquals(drag, amount(id, true, true, n));
         }
      }
   }
}
