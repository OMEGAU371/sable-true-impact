package io.github.omegau371.trueimpact.client;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static io.github.omegau371.trueimpact.client.HardwareFragments.*;
import static org.junit.jupiter.api.Assertions.*;

class HardwareFragmentsTest {
   private static final DeviceState EMPTY = DeviceState.EMPTY;

   @Test void onlyRecognisedSourcesSelectTheirHardware() {
      var names = Map.of(
         "create", "copycat_bars copycat_base copycat_panel copycat_step andesite_bars metal_bracket metal_girder "
            + "refined_radiance_casing shadow_steel_casing weathered_iron_block wooden_bracket",
         "aeronautics", "adjustable_burner mounted_potato_cannon steam_vent",
         "offroad", "borehead_bearing rockcutting_wheel wheel_mount"
      );
      var found = new HashSet<DebrisKind>();
      for (var entry : names.entrySet()) {
         for (String path : entry.getValue().split(" ")) {
            assertSame(Family.HARDWARE, Family.identify(entry.getKey(), path), path);
            assertNull(identify("minecraft", path), path);
            assertNotNull(piece(path, EMPTY, 0));
            assertSame(piece(path, EMPTY, 0), Family.HARDWARE.piece(path, 0));
            boolean terrain = false;
            for (int i = 0; i < 10; i++) {
               var kind = piece(path, EMPTY, i);
               if (kind == null) terrain = true;
               else found.add(kind);
            }
            assertTrue(terrain, path);
         }
      }
      for (DebrisKind kind : values()) {
         if (kind.name().startsWith("HW_")) assertTrue(found.contains(kind), kind.name());
      }
      assertNull(identify("create", "steam_vent"));
      assertNull(identify("aeronautics", "wheel_mount"));
      assertNull(identify("offroad", "andesite_bars"));
   }

   @Test void distinguishFunctionalStateAndActualColour() {
      assertEquals(HW_BARREL, piece("mounted_potato_cannon", EMPTY, 0));
      assertEquals(HW_BELLOWS, piece("mounted_potato_cannon", prop("blocked", "true"), 0));
      assertNotEquals(tint("steam_vent", prop("variant", "gold"), HW_VENT, 0),
                      tint("steam_vent", prop("variant", "iron"), HW_VENT, 0));
      assertNotEquals(tint("steam_vent", EMPTY, HW_INDICATOR, 0),
                      tint("steam_vent", prop("powered", "true"), HW_INDICATOR, 0));
      assertEquals(tint("adjustable_burner", EMPTY, HW_INDICATOR, 0),
                   tint("adjustable_burner", prop("powered", "true"), HW_INDICATOR, 0));
      assertNotEquals(tint("adjustable_burner", EMPTY, HW_INDICATOR, 0),
                      tint("adjustable_burner", prop("ti_active", "true"), HW_INDICATOR, 0));
      assertNotEquals(tint("shadow_steel_casing", EMPTY, HW_INLAY, 0x2f2d35),
                      tint("refined_radiance_casing", EMPTY, HW_INLAY, 0xa2a396));
      assertEquals(0xffffff, tint("rockcutting_wheel", EMPTY, HW_TOOTH, 0x5f5e5b));
   }

   @Test void inputPinsOnlyAppearOnShaftDrivenVariants() {
      for (String path : new String[]{"mounted_potato_cannon", "borehead_bearing", "wheel_mount"}) {
         assertEquals(HW_PIN, piece(path, EMPTY, 1));
      }
      for (String path : new String[]{"rockcutting_wheel", "steam_vent", "adjustable_burner"}) {
         for (int i = 0; i < 12; i++) assertNotEquals(HW_PIN, piece(path, EMPTY, i));
      }
      assertTrue(HW_COIL.bounce > HW_YOKE.bounce);
      assertTrue(HW_TIMBER.weight < HW_ANGLE.weight);
   }

   @Test void hardwareSpritesHaveVisibleCentralPixels() throws Exception {
      var seen = new HashSet<String>();
      for (var kind : values()) {
         if (!kind.name().startsWith("HW_")) continue;
         String path = "/assets/true_impact/textures/particle/" + kind.texture + ".png";
         try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            var image = ImageIO.read(in);
            assertTrue(seen.add(Arrays.toString(image.getRGB(0, 0, 6, 6, null, 0, 6))), path);
            long centre = Arrays.stream(image.getRGB(2, 2, 2, 2, null, 0, 2)).filter(c -> c >>> 24 > 0).count();
            assertTrue(centre >= 2, path);
         }
      }
      assertTrue(seen.size() >= 22);
   }

   private static DeviceState prop(String name, String value) {
      return key -> key.equals(name) ? value : "";
   }
}
