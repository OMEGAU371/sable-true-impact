package io.github.omegau371.trueimpact.client;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Only bare copycat bases reach these recipes. The server already redirects covered blocks to their material. */
final class HardwareFragments {
   private HardwareFragments() {}

   private enum Mix {
      BARS("create", HW_BAR, HW_WEB, null, HW_RIVET),
      BASE("create", HW_TAB, HW_STRIP, null),
      PANEL("create", HW_STRIP, HW_TAB, null, HW_STRIP),
      STEP("create", HW_ANGLE, HW_TAB, null),
      BRACKET("create", HW_ANGLE, HW_RIVET, null),
      BEAM("create", HW_WEB, HW_ANGLE, HW_RIVET, null),
      WOOD("create", HW_TIMBER, HW_PEG, null, HW_TIMBER),
      CASING("create", HW_INLAY, HW_TAB, HW_RIVET, null),
      WEATHERED("create", HW_RUST, HW_STRIP, HW_RIVET, null),
      BURNER("aeronautics", HW_GRATE, HW_JET, HW_INDICATOR, null, HW_RIVET),
      CANNON("aeronautics", HW_BARREL, HW_PIN, HW_BELLOWS, null, HW_RIVET),
      VENT("aeronautics", HW_VENT, HW_BARREL, HW_INDICATOR, null),
      BEARING("offroad", HW_RACE, HW_PIN, HW_RIVET, null),
      WHEEL("offroad", HW_TOOTH, HW_TREAD, HW_RACE, null),
      MOUNT("offroad", HW_YOKE, HW_PIN, HW_COIL, null, HW_COIL);

      private final String namespace;
      private final DebrisKind[] cycle;

      Mix(String namespace, DebrisKind... cycle) {
         this.namespace = namespace;
         this.cycle = cycle;
      }
   }

   private static Mix mix(String path) {
      return switch (path) {
         case "copycat_bars", "andesite_bars" -> Mix.BARS;
         case "copycat_base" -> Mix.BASE;
         case "copycat_panel" -> Mix.PANEL;
         case "copycat_step" -> Mix.STEP;
         case "metal_bracket" -> Mix.BRACKET;
         case "metal_girder" -> Mix.BEAM;
         case "wooden_bracket" -> Mix.WOOD;
         case "refined_radiance_casing", "shadow_steel_casing" -> Mix.CASING;
         case "weathered_iron_block" -> Mix.WEATHERED;
         case "adjustable_burner" -> Mix.BURNER;
         case "mounted_potato_cannon" -> Mix.CANNON;
         case "steam_vent" -> Mix.VENT;
         case "borehead_bearing" -> Mix.BEARING;
         case "rockcutting_wheel" -> Mix.WHEEL;
         case "wheel_mount" -> Mix.MOUNT;
         default -> null;
      };
   }

   static Family identify(String namespace, String path) {
      var mix = mix(path);
      return mix != null && mix.namespace.equals(namespace) ? Family.HARDWARE : null;
   }

   static DebrisKind piece(String path, DeviceState state, int index) {
      var mix = mix(path);
      if (mix == null) return null;
      int slot = index % mix.cycle.length;
      // A retracted cannon exposes its bellows first. Never assume a loaded round or an installed wheel.
      if (mix == Mix.CANNON && state.on("blocked")) slot = slot == 0 ? 2 : slot == 2 ? 0 : slot;
      return mix.cycle[slot];
   }

   static int tint(String path, DeviceState state, DebrisKind kind, int base) {
      return switch (kind) {
         // Painted moving parts use their own materials. The wheel and its housing share one dark block icon.
         case HW_PIN, HW_PEG, HW_RUST, HW_GRATE, HW_JET, HW_BELLOWS, HW_RACE,
            HW_TOOTH, HW_TREAD, HW_COIL, HW_YOKE -> 0xffffff;
         case HW_INDICATOR -> {
            if (path.equals("adjustable_burner")) yield state.on("ti_active") ? 0xff4941 : 0x630c0a;
            yield state.on("powered") ? 0xd50604 : 0x610606;
         }
         case HW_VENT -> "gold".equals(state.value("variant")) ? 0xdaa644 : 0x454b4c;
         case HW_RIVET -> path.equals("mounted_potato_cannon") ? 0x959898 : metalOrWood(base);
         default -> metalOrWood(base);
      };
   }

   // Neutral masks have an average value near 0.82. Preserve the resource pack's source colour.
   private static int metalOrWood(int rgb) {
      int r = Math.min(255, (rgb >> 16 & 255) * 6 / 5);
      int g = Math.min(255, (rgb >> 8 & 255) * 6 / 5);
      int b = Math.min(255, (rgb & 255) * 6 / 5);
      return r << 16 | g << 8 | b;
   }
}
