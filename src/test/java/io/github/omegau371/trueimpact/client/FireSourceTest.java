package io.github.omegau371.trueimpact.client;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireSourceTest {
   private static DeviceState state(String... pairs) {
      var values = new java.util.HashMap<String, String>();
      for (int i = 0; i < pairs.length; i += 2) values.put(pairs[i], pairs[i + 1]);
      return key -> values.getOrDefault(key, "");
   }

   private static FireSource vanilla(String path, String... pairs) {
      return FireSource.select("minecraft", path, state(pairs));
   }

   @Test void fireAloneNeverInventsSolidDebrisOrAsh() {
      for (String prefix : List.of("", "soul_")) {
         var fire = vanilla(prefix + "fire");
         assertTrue(fire.bare());
         assertEquals(!prefix.isEmpty(), fire.soul());
         for (int n = 1; n <= fire.limit(); n++) {
            assertEquals(n, fire.airborne(n));
            assertNotEquals(FireSource.Part.ASH, fire.part(n - 1));
         }
      }
   }

   @Test void flamesDependOnCombustionAndWater() {
      for (String path : List.of("campfire", "soul_campfire", "candle", "red_candle", "candle_cake",
         "blue_candle_cake", "furnace", "blast_furnace", "smoker")) {
         assertNull(vanilla(path, "lit", "false"));
         assertNull(vanilla(path, "lit", "true", "waterlogged", "true"));
         assertNotNull(vanilla(path, "lit", "true"));
      }
      for (String path : List.of("redstone_torch", "redstone_wall_torch", "redstone_lamp", "sea_lantern",
         "glowstone", "magma_block", "lava", "torchflower", "spawner")) {
         assertNull(vanilla(path, "lit", "true", "ti_active", "true"));
      }
      assertNull(vanilla("soul_lantern", "waterlogged", "true"));
      assertNull(FireSource.select("other", "torch", DeviceState.EMPTY));
      assertTrue(vanilla("candle", "lit", "true", "candles", "1").limit()
         < vanilla("candle", "lit", "true", "candles", "4").limit());
   }

   @Test void aCandleCakeHasOnlyOneFlameRegardlessOfCakeVolume() {
      var candle = vanilla("white_candle_cake", "lit", "true");
      assertEquals(1, candle.airborne(15));
      assertEquals(FireSource.Part.FLAME, candle.part(0));
      assertNull(vanilla("candle_cake", "lit", "false"));
   }

   @Test void preserveFuelAndHousingInASharedAllowance() {
      for (String path : List.of("campfire", "soul_campfire", "torch", "wall_torch", "soul_torch",
         "soul_wall_torch", "lantern", "soul_lantern", "jack_o_lantern", "furnace", "candle")) {
         var fire = vanilla(path, "lit", "true");
         assertEquals(path.startsWith("soul_"), fire.soul());
         assertEquals(path.endsWith("torch") || path.endsWith("campfire") || path.equals("furnace"), fire.burnsWood());
         assertEquals(0, fire.airborne(0));
         for (int n = 2; n <= fire.limit(); n++) {
            assertTrue(fire.airborne(n) >= 1 && fire.airborne(n) < n);
         }
         assertEquals(FireSource.Part.FLAME, fire.part(0));
         assertEquals(FireSource.Part.SPARK, fire.part(1));
         assertEquals(FireSource.Part.ASH, fire.part(2));
      }
   }

   @Test void distinguishDeviceHeatFromPowerColourAndRotation() {
      for (var heat : List.of("", "none", "smouldering", "unknown")) {
         assertNull(FireSource.select("create", "blaze_burner", state("blaze", heat)));
      }
      for (var heat : List.of("fading", "kindled", "seething")) {
         assertEquals(heat.equals("seething"), FireSource.select("create", "blaze_burner", state("blaze", heat)).soul());
      }
      assertTrue(FireSource.select("create", "lit_blaze_burner", state("flame_type", "soul")).soul());
      assertFalse(FireSource.select("create", "lit_blaze_burner", state("flame_type", "regular")).soul());
      assertNull(FireSource.select("aeronautics", "adjustable_burner", state("variant", "soulful", "powered", "true")));
      assertTrue(FireSource.select("aeronautics", "adjustable_burner", state("variant", "soulful", "ti_active", "true")).soul());
      assertNull(FireSource.select("simulated", "blue_portable_engine", state("ti_stored", "true")));
      assertFalse(FireSource.select("simulated", "blue_portable_engine", state("ti_active", "true")).soul());
      assertTrue(FireSource.select("simulated", "red_portable_engine", state("ti_active", "true", "ti_stored", "true")).soul());
   }

   @Test void uniquePixelFramesLoseHeatWithoutChangingResolution() throws Exception {
      var unique = new HashSet<String>();
      for (var sheet : Map.of("flame", 17, "soul", 17, "flame_small", 17, "soul_small", 17, "ash", 3, "coal", 5, "soul_coal", 5).entrySet()) {
         String name = sheet.getKey();
         int side = name.equals("ash") ? 4 : name.endsWith("coal") ? 3 : name.endsWith("_small") ? 6 : 8;
         for (int i = 0; i < sheet.getValue(); i++) {
            String path = "/assets/true_impact/textures/particle/impact/fire/" + name + "_" + i + ".png";
            var image = ImageIO.read(java.util.Objects.requireNonNull(getClass().getResource(path), path));
            assertEquals(side, image.getWidth());
            assertEquals(side, image.getHeight());
            int warm = 0, cold = 0, count = 0;
            int[] pixels = image.getRGB(0, 0, side, side, null, 0, side);
            assertTrue(unique.add(java.util.Arrays.toString(pixels)), path);
            for (int c : pixels) {
               if (c >>> 24 == 0) continue;
               count++;
               int diff = (c >> 16 & 255) - (c & 255);
               if (diff > 80) warm++;
               if (diff < -80) cold++;
            }
            assertTrue(count > 0 && count < side * side);
            if (i == 0 && side != 4) assertTrue(name.startsWith("soul") ? cold > 0 && warm == 0 : warm > 0 && cold == 0);
            if (i == sheet.getValue() - 1) assertEquals(0, warm + cold);
         }
      }
   }
}
