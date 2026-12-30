package io.github.omegau371.trueimpact.client;

import org.junit.jupiter.api.Test;
import java.util.EnumSet;
import java.util.Map;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static io.github.omegau371.trueimpact.client.RedstoneFragments.*;
import static org.junit.jupiter.api.Assertions.*;

class RedstoneFragmentsTest {
   private static DeviceState state(String key, String value) {
      return name -> name.equals(key) ? value : "";
   }

   private static DeviceState state(Map<String, String> values) {
      return name -> values.getOrDefault(name, "");
   }

   private static EnumSet<DebrisKind> parts(String path, DeviceState state) {
      var parts = EnumSet.noneOf(DebrisKind.class);
      for (int i = 0; i < 12; i++) {
         var part = piece(path, state, i);
         if (part != null) parts.add(part);
      }
      return parts;
   }

   @Test
   void exactBlockNamesDoNotCaptureOtherModsOrPrefixes() {
      for (String name : new String[]{"redstone_wire", "dispenser", "calibrated_sculk_sensor", "piston_head",
            "waxed_weathered_copper_bulb", "bamboo_trapdoor", "dark_oak_fence_gate", "polished_blackstone_button",
            "sculk_catalyst"}) {
         assertTrue(matches("minecraft", name), name);
         assertFalse(matches("example", name), name);
         assertFalse(matches("create", name), name);
      }
      for (String name : new String[]{"lectern_controller", "redstone_link", "analog_lever", "content_observer",
            "light_blue_nixie_tube", "pulse_timer", "powered_latch", "controller_rail", "rose_quartz_lamp",
            "factory_gauge"}) {
         assertTrue(matches("create", name), name);
         assertFalse(matches("minecraft", name), name);
      }
      assertFalse(matches("create", "lime_green_nixie_tube"));
      assertFalse(matches("minecraft", "unwaxed_copper_bulb"));
      assertFalse(matches("minecraft", "oak_bulb"));
      assertFalse(matches("minecraft", "piston_ring"));
   }

   @Test
   void unpoweredWireAndBurntOutTorchesHaveNoGlow() {
      var off = parts("redstone_wire", state("power", "0"));
      assertEquals(EnumSet.of(RED_WIRE, RED_GRAIN), off);
      assertEquals(RED_WARM, piece("redstone_wire", state("power", "3"), 0));
      assertEquals(RED_LIVE, piece("redstone_wire", state("power", "15"), 2));
      assertEquals(RED_WARM, piece("redstone_wire", state("power", "12"), 2));
      for (String torch : new String[]{"redstone_torch", "redstone_wall_torch"}) {
         assertFalse(parts(torch, state("lit", "false")).contains(RED_TORCH));
         assertTrue(parts(torch, state("lit", "true")).contains(RED_TORCH));
      }
   }

   @Test
   void latchedLampStateAndIncomingPulseAreIndependent() {
      String bulb = "waxed_oxidized_copper_bulb";
      var latched = parts(bulb, state(Map.of("lit", "true", "powered", "false")));
      assertTrue(latched.contains(RED_FILAMENT));
      assertFalse(latched.contains(RED_MOTE));
      var off = parts(bulb, state(Map.of("lit", "false", "powered", "true")));
      assertTrue(off.contains(RED_MOTE));
      assertFalse(off.contains(RED_FILAMENT));
      assertTrue(off.contains(COPPER_CURL));
      assertFalse(parts("redstone_lamp", state("lit", "false")).contains(RED_AMBER));
      assertTrue(parts("redstone_lamp", state("lit", "true")).contains(RED_AMBER));
   }

   private static int tint(String path, DebrisKind kind, DeviceState state) {
      // Return the requested palette index, with an alpha channel as in a packed ARGB value.
      return RedstoneFragments.tint(path, kind, state, level -> 0xff000000 | level);
   }

   @Test
   void woodenFencesAndPanelsCannotEmitMetalOrLight() {
      for (String wood : new String[]{"oak", "birch", "dark_oak", "spruce", "jungle", "acacia",
            "mangrove", "cherry", "bamboo", "crimson", "warped"}) {
         assertEquals(Family.BOARD, Family.identify("minecraft", wood + "_fence"));
         for (String suffix : new String[]{"_door", "_fence_gate", "_trapdoor"}) {
            String path = wood + suffix;
            for (boolean open : new boolean[]{false, true}) {
               DeviceState s = state("open", Boolean.toString(open));
               assertEquals(EnumSet.of(SPLINTER), parts(path, s), path);
               int crops = 0;
               for (int i = 0; i < 4; i++) if (piece(path, s, i) == null) crops++;
               assertEquals(open ? 2 : 1, crops);
            }
         }
      }
      assertEquals(Family.BRICKWORK, Family.identify("minecraft", "nether_brick_fence"));
   }

   @Test
   void ironPanelsStayIronEvenWhenOpenAndPowered() {
      for (String path : new String[]{"iron_door", "iron_trapdoor"}) {
         assertEquals(Family.REDSTONE_DEVICE, Family.identify("minecraft", path));
         for (boolean open : new boolean[]{false, true}) {
            for (boolean powered : new boolean[]{false, true}) {
               var s = state(Map.of("open", Boolean.toString(open), "powered", Boolean.toString(powered)));
               assertEquals(EnumSet.of(open ? HW_RIVET : HW_ANGLE, HW_WEB, HW_STRIP), parts(path, s), path);
               assertNull(piece(path, s, 1), path);
            }
         }
      }
      for (int power = 0; power <= 15; power++) {
         var s = state("power", Integer.toString(power));
         String plate = "heavy_weighted_pressure_plate";
         assertEquals(EnumSet.of(power == 0 ? HW_WEB : HW_ANGLE, HW_STRIP), parts(plate, s));
         assertNull(piece(plate, s, 1));
      }
   }

   @Test
   void ironHardwareHasOnlyNeutralMasksAndOriginalBlockCrops() throws Exception {
      assertEquals(Family.WORKSTATION, Family.identify("minecraft", "iron_bars"));
      assertNull(UtilityFragments.piece("iron_bars", DeviceState.EMPTY, 1));
      for (int i = 0; i < 4; i++) {
         var part = UtilityFragments.piece("iron_bars", DeviceState.EMPTY, i);
         assertTrue(part == null || part == HW_BAR || part == HW_WEB);
      }
      for (var part : EnumSet.of(HW_RIVET, HW_ANGLE, HW_WEB, HW_STRIP, HW_BAR)) {
         assertFalse(part.devicePart, part.name());
         assertEquals(0, part.emittedLight(0), part.name());
         String path = "/assets/true_impact/textures/particle/" + part.texture + ".png";
         try (var input = getClass().getResourceAsStream(path)) {
            assertNotNull(input, path);
            var image = javax.imageio.ImageIO.read(input);
            for (int pixel : image.getRGB(0, 0, 6, 6, null, 0, 6)) {
               if ((pixel >>> 24) == 0) continue;
               assertEquals((pixel & 255) * 0x010101, pixel & 0xffffff, path);
            }
         }
      }
   }

   @Test
   void woodControlsAndCabinetsKeepTheOriginalGrain() {
      for (String path : new String[]{"dark_oak_button", "warped_pressure_plate", "jukebox", "note_block"}) {
         assertFalse(parts(path, DeviceState.EMPTY).contains(WOOD_SLIVER));
         assertTrue(java.util.stream.IntStream.range(0, 4).anyMatch(i -> piece(path, DeviceState.EMPTY, i) == null));
      }
   }

   @Test
   void dyeAndSignalTintsLeaveUnrelatedPartsAlone() {
      assertEquals(0x5391e1, tint("blue_nixie_tube", RED_FILAMENT, DeviceState.EMPTY));
      assertEquals(0x9f54ae, tint("purple_nixie_tube", RED_TUBE, DeviceState.EMPTY));
      assertEquals(0xee9246, tint("nixie_tube", RED_FILAMENT, DeviceState.EMPTY));
      assertEquals(0xffffff, tint("blue_nixie_tube", RED_COPPER_PIN, DeviceState.EMPTY));
      assertEquals(0xffeb8c, tint("redstone_contact", RED_CONTACT, DeviceState.EMPTY));
   }

   @Test
   void everyDustShapeUsesTheVanillaPowerIndexAtBreakTime() {
      for (int power = 0; power <= 15; power++) {
         String value = Integer.toString(power);
         var s = state("power", value);
         for (int i = 0; i < 4; i++) {
            assertEquals(power, tint("redstone_wire", piece("redstone_wire", s, i), s));
         }
         assertEquals(power, tint("daylight_detector", piece("daylight_detector", s, 0), s));
         var analog = state("ti_level", value);
         for (String path : new String[]{"comparator", "analog_lever", "stockpile_switch", "redstone_link"}) {
            assertEquals(power, tint(path, piece(path, analog, 0), analog));
         }
      }
      assertEquals(15, tint("repeater", RED_LIVE, state("powered", "true")));
      assertEquals(0xffffff, tint("repeater", RED_WAFER, state("powered", "true")));
      assertEquals(0xff85b3, tint("rose_quartz_lamp", RED_MOTE, state("powering", "true")));
   }

   @Test
   void roseQuartzOnlyGlowsWithTheLatchedLampModel() {
      for (int mask = 0; mask < 8; mask++) {
         boolean input = (mask & 1) != 0, pending = (mask & 2) != 0, output = (mask & 4) != 0;
         var lamp = parts("rose_quartz_lamp", state(Map.of("powered", Boolean.toString(input),
            "activate", Boolean.toString(pending), "powering", Boolean.toString(output))));
         assertTrue(lamp.containsAll(EnumSet.of(ROSE_POINT, ROSE_CHIP)));
         assertEquals(input, lamp.contains(RED_CONTACT));
         assertEquals(pending, lamp.contains(RED_LATCH));
         assertEquals(output, lamp.stream().anyMatch(kind -> kind.emittedLight(0) > 0));
      }
   }

   @Test
   void factoryGaugeKeepsItsDialWhenOutputChanges() {
      for (boolean powered : new boolean[]{false, true}) {
         var gauge = parts("factory_gauge", state("powered", Boolean.toString(powered)));
         assertTrue(gauge.containsAll(EnumSet.of(DIAL_NEEDLE, BRASS_BEZEL, SHARD)));
         assertEquals(powered, gauge.contains(RED_LIVE));
      }
   }

   @Test
   void aCatalystOnlyShedsSoulsWhileBlooming() {
      var idle = parts("sculk_catalyst", state("bloom", "false"));
      assertFalse(idle.contains(SOUL));
      assertFalse(idle.contains(RED_ECHO));
      var bloom = parts("sculk_catalyst", state("bloom", "true"));
      assertTrue(bloom.containsAll(EnumSet.of(SOUL, RED_ECHO, RED_TENDRIL)));
   }

   @Test
   void repeaterLockComparatorModeAndActualOutputAreSeparate() {
      assertTrue(parts("repeater", state("locked", "true")).contains(RED_LOCK));
      var subtract = parts("comparator", state(Map.of("mode", "subtract", "ti_level", "0")));
      assertTrue(subtract.contains(RED_TORCH));
      assertFalse(subtract.contains(RED_LIVE));
      var compare = parts("comparator", state(Map.of("mode", "compare", "ti_level", "15")));
      assertTrue(compare.contains(RED_LIVE));
      assertFalse(compare.contains(RED_TORCH));
   }

   @Test
   void anExtendedPistonCannotHaveTwoSlimePads() {
      assertTrue(parts("sticky_piston", state("extended", "false")).contains(GEL_BIT));
      assertFalse(parts("sticky_piston", state("extended", "true")).contains(GEL_BIT));
      assertTrue(parts("piston_head", state("type", "sticky")).contains(GEL_BIT));
      assertFalse(parts("piston_head", state("type", "normal")).contains(GEL_BIT));
      assertFalse(parts("piston", DeviceState.EMPTY).contains(GEL_BIT));
   }

   @Test
   void storedAndTriggeredAreIndependent() {
      for (String launcher : new String[]{"dispenser", "dropper"}) {
         assertFalse(parts(launcher, DeviceState.EMPTY).contains(RED_LATCH));
         assertTrue(parts(launcher, state("ti_stored", "true")).contains(RED_LATCH));
         assertTrue(parts(launcher, state("triggered", "true")).contains(RED_STRIKER));
         assertFalse(parts(launcher, state("triggered", "true")).contains(RED_LATCH));
      }
      assertEquals(RED_LOCK, piece("hopper", state("enabled", "false"), 0));
      assertEquals(RED_HOPPER, piece("hopper", state("enabled", "true"), 0));
      assertFalse(parts("crafter", state("triggered", "true")).contains(RED_STRIKER));
      assertTrue(parts("crafter", state("crafting", "true")).contains(RED_STRIKER));
   }

   @Test
   void loadedJukeboxDoesNotNecessarilyPlay() {
      assertFalse(parts("jukebox", DeviceState.EMPTY).contains(RED_DISC));
      assertFalse(parts("jukebox", state("ti_active", "true")).contains(RED_VIBRATION));
      var loaded = parts("jukebox", state("has_record", "true"));
      assertTrue(loaded.contains(RED_DISC));
      assertFalse(loaded.contains(RED_VIBRATION));
      assertTrue(parts("jukebox", state(Map.of("has_record", "true", "ti_active", "true"))).contains(RED_VIBRATION));
   }

   @Test
   void sculkOnlyResonatesDuringActualActivity() {
      for (String path : new String[]{"sculk_sensor", "calibrated_sculk_sensor"}) {
         assertTrue(parts(path, state("sculk_sensor_phase", "active")).contains(RED_ECHO));
         for (String phase : new String[]{"inactive", "cooldown"}) {
            assertFalse(parts(path, state("sculk_sensor_phase", phase)).contains(RED_ECHO));
            assertFalse(parts(path, state("sculk_sensor_phase", phase)).contains(SOUL));
         }
      }
      assertTrue(parts("sculk_shrieker", state("shrieking", "true")).contains(SOUL));
      assertFalse(parts("sculk_shrieker", state("can_summon", "true")).contains(SOUL));
   }

   @Test
   void pulsesUseTheInvertedOutputAndKeepInputSeparate() {
      for (String pulse : new String[]{"pulse_timer", "pulse_repeater", "pulse_extender"}) {
         for (boolean output : new boolean[]{true, false}) {
            for (boolean inverted : new boolean[]{true, false}) {
               var s = state(Map.of("powering", "" + output, "inverted", "" + inverted, "powered", "true"));
               assertEquals(output ^ inverted ? RED_LIVE : RED_WIRE, piece(pulse, s, 0));
               assertEquals(RED_LIVE, piece(pulse, s, 3));
            }
         }
      }
      assertEquals(RED_COIL, piece("redstone_link", state("receiver", "true"), 2));
      assertEquals(RED_CONTACT, piece("redstone_link", state("receiver", "false"), 2));
      assertEquals(RED_WARM, piece("analog_lever", state("ti_level", "3"), 0));
      assertEquals(RED_LIVE, piece("analog_lever", state("ti_level", "15"), 0));
   }

   @Test
   void redstoneOreKeepsItsHostAndOnlyGlowsWhileLit() {
      for (String path : new String[]{"redstone_ore", "deepslate_redstone_ore"}) {
         var dormant = parts(path, state("lit", "false"));
         var lit = parts(path, state("lit", "true"));
         assertFalse(dormant.contains(RED_MOTE));
         assertTrue(lit.contains(RED_MOTE));
         assertTrue(lit.contains(REDSTONE_CHIP));
         assertTrue(lit.contains(path.startsWith("deep") ? SHALE_CHIP : STONE_CHIP));
      }
   }
}
