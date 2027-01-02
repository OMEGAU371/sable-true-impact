package io.github.omegau371.trueimpact.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SculkBloomTest {
   @Test void deviceFragmentsKeepBoneAndAmethystSeparateFromTheirSculkBase() {
      for (String path : new String[]{"sculk_sensor", "calibrated_sculk_sensor", "sculk_catalyst", "sculk_shrieker"}) {
         assertEquals(DebrisKind.Family.REDSTONE_DEVICE, DebrisKind.Family.identify("minecraft", path));
         for (boolean active : new boolean[]{false, true}) {
            DeviceState state = key -> key.equals("sculk_sensor_phase") ? (active ? "active" : "inactive") : Boolean.toString(active);
            var pieces = java.util.EnumSet.noneOf(DebrisKind.class);
            for (int i = 0; i < 8; ++i) {
               var part = RedstoneFragments.piece(path, state, i);
               if (part != null) pieces.add(part);
            }
            boolean bone = path.equals("sculk_shrieker") || path.equals("sculk_catalyst");
            assertEquals(bone, pieces.contains(DebrisKind.RED_SCULK_RIB));
            assertEquals(bone, pieces.contains(DebrisKind.RED_SCULK_BONE));
            assertEquals(path.startsWith("calibrated"), pieces.contains(DebrisKind.RED_AMETHYST_TIP));
            assertEquals(path.startsWith("calibrated"), pieces.contains(DebrisKind.RED_AMETHYST_FLAKE));
            assertEquals(active, pieces.contains(DebrisKind.SOUL));
            assertEquals(active, pieces.contains(DebrisKind.RED_ECHO));
            assertTrue(pieces.contains(DebrisKind.RED_TENDRIL));
         }
      }
   }

   @Test void includesRedstoneDevicesButNotSoulSoilOrOtherMods() {
      for (var path : new String[]{"sculk", "sculk_vein", "sculk_sensor", "calibrated_sculk_sensor",
              "sculk_shrieker", "sculk_catalyst"}) {
         assertTrue(SculkBloom.matches("minecraft", path));
         assertFalse(SculkBloom.matches("example", path));
      }
      assertFalse(SculkBloom.matches("minecraft", "soul_soil"));
      assertFalse(SculkBloom.matches("minecraft", "sculk_fake"));
   }

   @Test void motesSpendExistingSlotsAndKeepTheDeviceCycle() {
      assertEquals(0, SculkBloom.motes(4, 0, true));
      assertEquals(1, SculkBloom.motes(3, 0, false));
      assertEquals(28, SculkBloom.motes(80, 0, false));
      int used = 0;
      for (int i = 0; i < 100; ++i) {
         int count = SculkBloom.motes(10, used, true);
         assertTrue(count >= 0 && count <= 6);
         used += count;
      }
      assertEquals(96, used);
   }

   @Test void bothBoneAndSculkHaveDarkCyanDust() {
      for (var color : new int[]{0x041a22, 0xefe4d8, 0x000000}) {
         int c = SculkBloom.mist(color);
         assertTrue((c >> 16) < (c >> 8 & 255));
         assertTrue((c >> 8 & 255) < (c & 255));
         assertTrue((c & 255) <= 110);
      }
   }
}
