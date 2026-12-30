package io.github.omegau371.trueimpact.client;

import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedFragmentsTest {
   private static final DeviceState ON = key -> switch (key) {
      case "ti_active", "ti_stored", "ti_open", "ti_rope", "powered", "lit", "extended", "assembled",
           "left_powered" -> "true";
      case "ti_level" -> "12";
      case "size" -> "large";
      default -> "";
   };

   private static Set<DebrisKind> pieces(String path, DeviceState state) {
      var set = EnumSet.noneOf(DebrisKind.class);
      for (int i = 0; i < 12; i++) {
         var piece = SimulatedFragments.piece(path, state, i);
         assertNotNull(piece, path);
         set.add(piece);
      }
      return set;
   }

   @Test
   void allNinetyFiveRegisteredBlocksHaveBothIdleAndActiveCycles() {
      var ids = new HashSet<>(Set.of(
         "altitude_sensor", "analog_transmission", "auger_cog", "auger_shaft", "copper_handle", "iron_handle",
         "directional_gearshift", "directional_linked_receiver", "docking_connector", "gimbal_sensor",
         "laser_pointer", "laser_sensor", "linked_typewriter", "merging_glue", "modulating_linked_receiver",
         "navigation_table", "optical_sensor", "paired_docking_connector", "physics_assembler", "redstone_accumulator",
         "redstone_inductor", "redstone_magnet", "rope_connector", "rope_winch", "spring", "steering_wheel",
         "swivel_bearing", "swivel_bearing_link_block", "throttle_lever", "torsion_spring", "velocity_sensor"));
      for (String color : "black blue brown cyan gray green light_blue light_gray lime magenta orange pink purple red white yellow".split(" ")) {
         for (String part : Set.of("handle", "nameplate", "portable_engine", "symmetric_sail")) ids.add(color + "_" + part);
      }
      assertEquals(95, ids.size());
      for (String id : ids) {
         assertTrue(SimulatedFragments.matches("simulated", id), id);
         assertFalse(SimulatedFragments.matches("create", id), id);
         assertTrue(pieces(id, DeviceState.EMPTY).size() >= 2, id);
         assertTrue(pieces(id, ON).size() >= 2, id);
      }
      assertFalse(SimulatedFragments.matches("simulated", "unknown_handle"));
      assertFalse(SimulatedFragments.matches("simulated", "red_portable_engine_extra"));
      assertNull(SimulatedFragments.piece("unregistered", ON, 0));
   }

   @Test
   void neitherRopeEndpointInventsAFreeStrand() {
      DeviceState attached = key -> key.equals("ti_rope") ? "true" : "";
      DeviceState turning = key -> key.equals("ti_active") ? "true" : "";
      for (String id : Set.of("rope_connector", "rope_winch")) {
         for (var kind : pieces(id, turning)) assertFalse(Set.of(SIM_STRAND, CORD_END, CORD_FIBRE).contains(kind));
         assertTrue(pieces(id, attached).contains(SIM_STRAND));
         assertTrue(pieces(id, attached).contains(CORD_END));
      }
      assertTrue(pieces("rope_winch", DeviceState.EMPTY).contains(WINCH_RIM));
   }

   @Test
   void engineUsesBurningAndSuperheatedEvidenceSeparately() {
      String engine = "light_blue_portable_engine";
      var cold = pieces(engine, key -> key.equals("ti_stored") ? "true" : "");
      assertFalse(cold.contains(SIM_EMBER));
      assertFalse(cold.contains(SIM_BLUE_EMBER));
      var hot = pieces(engine, key -> key.equals("ti_active") ? "true" : "");
      assertTrue(hot.contains(SIM_EMBER));
      assertFalse(hot.contains(SIM_BLUE_EMBER));
      assertTrue(pieces(engine, ON).contains(SIM_BLUE_EMBER));
      assertFalse(pieces(engine, ON).contains(SIM_EMBER));
      assertTrue(SimulatedFragments.turns(engine, SHAFT_PIN));
      assertFalse(SimulatedFragments.turns(engine, SIM_CASE));
      assertFalse(SimulatedFragments.turns(engine, SIM_BLUE_EMBER));
   }

   @Test
   void dyedPanelsKeepFastenersBareAndSailsKeepCloth() {
      assertTrue(SimulatedFragments.dyed(SIM_CASE));
      assertTrue(SimulatedFragments.dyed(SIM_PLATE));
      assertTrue(SimulatedFragments.dyed(SIM_GRIP));
      assertFalse(SimulatedFragments.dyed(SIM_COPPER_GRIP));
      assertFalse(SimulatedFragments.dyed(SIM_IRON_GRIP));
      assertFalse(SimulatedFragments.dyed(SHAFT_PIN));
      var sail = pieces("green_symmetric_sail", DeviceState.EMPTY);
      assertTrue(sail.containsAll(Set.of(CANVAS_STRIP, SAIL_CORNER, SIM_SAIL_HEM)));
      assertTrue(sail.stream().allMatch(SimulatedFragments::dyed));
   }

   @Test
   void chargeIsNotGuessedFromPowerOrFromAnUnrelatedDevice() {
      for (String id : Set.of("redstone_accumulator", "redstone_inductor", "docking_connector")) {
         assertFalse(pieces(id, key -> key.equals("powered") ? "true" : "").contains(SIM_LIVE_DIODE));
         assertTrue(pieces(id, ON).contains(SIM_LIVE_DIODE));
      }
      assertFalse(pieces("directional_gearshift", key -> key.equals("powered") ? "true" : "").contains(SIM_LIVE_DIODE));
      for (String pin : Set.of("left_powered", "right_powered")) {
         assertTrue(pieces("directional_gearshift", key -> key.equals(pin) ? "true" : "").contains(SIM_LIVE_DIODE));
      }
      assertFalse(pieces("laser_pointer", DeviceState.EMPTY).contains(SIM_LASER));
      assertTrue(pieces("laser_pointer", ON).contains(SIM_LASER));
   }

   @Test
   void springSizeAndTorsionChangeTheCoilPattern() {
      assertTrue(pieces("spring", k -> k.equals("size") ? "small" : "").contains(SIM_SMALL_COIL));
      assertTrue(pieces("spring", DeviceState.EMPTY).contains(SPRING_COIL));
      assertTrue(pieces("spring", ON).contains(SIM_WIDE_COIL));
      assertTrue(pieces("torsion_spring", ON).contains(SIM_TORSION));
      assertTrue(SimulatedFragments.turns("torsion_spring", SPRING_COIL));
      assertFalse(SimulatedFragments.turns("spring", SPRING_COIL));
      assertTrue(SimulatedFragments.turns("rope_winch", WINCH_RIM));
      assertFalse(SimulatedFragments.turns("rope_winch", SIM_STRAND));
   }

   @Test
   void paintedFragmentsMatchTheMedianOfThePaintedSurface() throws IOException {
      // Handle, nameplate, engine shell and sail. Ignore texels shared by all colour variants.
      checkPaint("white", 0xcacac7, 0xebe8df, 0xcacac7, 0xcacac7);
      checkPaint("orange", 0xc37c36, 0xd08736, 0xa56736, 0xc37c36);
      checkPaint("magenta", 0xb75498, 0xd261b1, 0xb25b97, 0xb75498);
      checkPaint("light_blue", 0x3c98a9, 0x41b2c3, 0x4b919e, 0x3c98a9);
      checkPaint("yellow", 0xc09736, 0xd0a73a, 0xb99541, 0xc09736);
      checkPaint("lime", 0x529e27, 0x59a92a, 0x5a9639, 0x529e27);
      checkPaint("pink", 0xd9899d, 0xeea4b4, 0xd58ea0, 0xd9899d);
      checkPaint("gray", 0x3a4448, 0x444f54, 0x3b4447, 0x3a4448);
      checkPaint("light_gray", 0x80807b, 0x8a8a83, 0x767671, 0x80807b);
      checkPaint("cyan", 0x1b8689, 0x1fa1a2, 0x227d7f, 0x1b8689);
      checkPaint("purple", 0x8a41a0, 0x9349aa, 0x88489b, 0x81458d);
      checkPaint("blue", 0x375393, 0x3b65af, 0x3e578e, 0x375393);
      checkPaint("brown", 0x6b4b38, 0x825b43, 0x684c3c, 0x6b4b38);
      checkPaint("green", 0x1d6935, 0x207c3b, 0x236538, 0x1d6935);
      checkPaint("red", 0x902d36, 0xa93539, 0x8b353d, 0x902d36);
      checkPaint("black", 0x212125, 0x2b2b30, 0x232327, 0x212125);
      assertEquals(0xffffff, SimulatedFragments.tint("red_portable_engine", SHAFT_PIN, 0x345678));
      assertEquals(0xffffff, SimulatedFragments.tint("blue_handle", SIM_IRON_GRIP, 0x345678));
      assertEquals(0x345678, SimulatedFragments.tint("other_handle", SIM_GRIP, 0x345678));
   }

   private void checkPaint(String dye, int grip, int plate, int engine, int sail) throws IOException {
      checkTexture(dye + "_handle", SIM_GRIP, grip);
      checkTexture(dye + "_nameplate", SIM_PLATE, plate);
      checkTexture(dye + "_portable_engine", SIM_CASE, engine);
      for (var piece : Set.of(SIM_SAIL_HEM, CANVAS_STRIP, SAIL_CORNER)) {
         checkTexture(dye + "_symmetric_sail", piece, sail);
      }
   }

   private void checkTexture(String path, DebrisKind kind, int expected) throws IOException {
      int rgb = SimulatedFragments.tint(path, kind, 0);
      try (var stream = getClass().getResourceAsStream("/assets/true_impact/textures/particle/" + kind.texture + ".png")) {
         assertNotNull(stream, kind.name());
         var image = ImageIO.read(stream);
         int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
         for (int shift = 0; shift <= 16; shift += 8) {
            int[] values = new int[pixels.length];
            int count = 0;
            for (int pixel : pixels) {
               if ((pixel >>> 24) >= 128) values[count++] = pixel >> shift & 255;
            }
            assertTrue(count > 0);
            Arrays.sort(values, 0, count);
            double median = (values[(count - 1) / 2] + values[count / 2]) * .5;
            double actual = median * (rgb >> shift & 255) / 255;
            // The existing pale canvas mask clips the pink red channel by four levels.
            assertEquals(expected >> shift & 255, actual, 4.01, path + " " + kind);
         }
      }
   }
}
