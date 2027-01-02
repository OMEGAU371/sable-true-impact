package io.github.omegau371.trueimpact.client;

import java.util.HashSet;
import java.util.Set;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Select small parts from the pre-break state. A powered input can differ from a lamp,
 * latched output, extended head or loaded mechanism. No particle consumes the inventory. */
final class RedstoneFragments {
   private static final Set<String> VANILLA;
   private static final Set<String> CREATE;

   static {
      var vanilla = new HashSet<>(Set.of(
         "redstone_wire", "redstone_block", "redstone_ore", "deepslate_redstone_ore", "redstone_torch",
         "redstone_wall_torch", "redstone_lamp", "repeater", "comparator", "observer", "lever",
         "daylight_detector", "target", "tripwire", "tripwire_hook", "lightning_rod", "piston",
         "sticky_piston", "piston_head", "moving_piston", "dispenser", "dropper", "hopper", "crafter",
         "note_block", "jukebox", "tnt", "sculk_sensor", "calibrated_sculk_sensor", "sculk_shrieker", "sculk_catalyst",
         "rail", "powered_rail", "detector_rail", "activator_rail", "iron_door", "iron_trapdoor",
         "stone_button", "stone_pressure_plate", "polished_blackstone_button",
         "polished_blackstone_pressure_plate", "light_weighted_pressure_plate", "heavy_weighted_pressure_plate"));
      for (String wood : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove",
         "cherry", "bamboo", "crimson", "warped"}) {
         for (String part : new String[]{"_button", "_pressure_plate", "_door", "_trapdoor", "_fence_gate"}) {
            vanilla.add(wood + part);
         }
      }
      for (String wax : new String[]{"", "waxed_"}) {
         for (String stage : new String[]{"", "exposed_", "weathered_", "oxidized_"}) {
            for (String part : new String[]{"bulb", "door", "trapdoor"}) vanilla.add(wax + stage + "copper_" + part);
         }
      }
      VANILLA = Set.copyOf(vanilla);
      var create = new HashSet<>(Set.of(
         "analog_lever", "content_observer", "lectern_controller", "powered_latch", "powered_toggle_latch",
         "pulse_extender", "pulse_repeater", "pulse_timer", "redstone_contact", "redstone_link",
         "redstone_requester", "stockpile_switch", "stock_link", "display_link", "display_board", "nixie_tube",
         "rose_quartz_lamp", "factory_gauge",
         "elevator_contact", "controller_rail", "track_signal", "track_observer", "andesite_door", "brass_door",
         "copper_door", "framed_glass_door", "framed_glass_trapdoor", "train_door", "train_trapdoor"));
      for (String dye : new String[]{"white", "light_gray", "gray", "black", "brown", "red", "orange",
         "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"}) {
         create.add(dye + "_nixie_tube");
      }
      CREATE = Set.copyOf(create);
   }

   private RedstoneFragments() {}

   static boolean matches(String namespace, String path) {
      return switch (namespace) {
         case "minecraft" -> VANILLA.contains(path);
         case "create" -> CREATE.contains(path);
         default -> false;
      };
   }

   static DebrisKind piece(String path, DeviceState state, int index) {
      int slot = index & 3;
      return switch (path) {
         case "redstone_wire" -> wire(state.number("power"), slot);
         case "redstone_block" -> slot == 0 ? REDSTONE_CHIP : RED_GRAIN;
         case "redstone_ore", "deepslate_redstone_ore" -> state.on("lit") && index % 6 == 3
            ? RED_MOTE : OreFragments.piece(path, index);
         case "redstone_torch", "redstone_wall_torch" -> cycle(slot, state.on("lit") ? RED_TORCH : RED_CAP,
            WOOD_SLIVER, RED_GRAIN, state.on("lit") ? RED_MOTE : RED_WIRE);
         case "redstone_lamp" -> cycle(slot, state.on("lit") ? RED_AMBER : RED_LAMP, RED_LAMP,
            state.on("lit") ? RED_GLASS_LIT : RED_LAMP, RED_WIRE);
         case "repeater" -> cycle(slot, signal(state.on("powered")), state.on("locked") ? RED_LOCK : RED_WAFER,
            state.on("powered") ? RED_TORCH : RED_CAP, state.number("delay") > 2 ? RED_CAP : RED_WAFER);
         case "comparator" -> cycle(slot, wire(state.number("ti_level"), 0), RED_WAFER,
            "subtract".equals(state.value("mode")) ? RED_TORCH : RED_CAP, QUARTZ_POINT);
         case "observer" -> cycle(slot, state.on("powered") ? RED_LIVE : RED_LENS, STONE_CHIP,
            state.on("powered") ? RED_MOTE : RED_CAP, RED_LENS);
         case "daylight_detector" -> cycle(slot, wire(state.number("power"), 0), RED_SOLAR,
            state.on("inverted") ? RED_LENS : QUARTZ_POINT, WOOD_SLIVER);
         case "lever" -> cycle(slot, RED_LEVER, STONE_CHIP, state.on("powered") ? RED_CONTACT : WOOD_SLIVER, STONE_CHIP);
         case "target" -> cycle(slot, state.number("power") > 0 ? RED_TARGET : STRAW,
            STRAW, RED_TARGET, state.number("power") >= 10 ? RED_TARGET : STRAW);
         case "tripwire", "tripwire_hook" -> wireTrap(path, state, slot);
         case "lightning_rod" -> cycle(slot, state.on("powered") ? RED_ARC : RED_COPPER_PIN,
            COPPER_CURL, RED_COPPER_PIN, COPPER_CHIP);
         case "piston", "sticky_piston", "piston_head", "moving_piston" -> piston(path, state, slot);
         case "dispenser", "dropper" -> cycle(slot, state.on("triggered") ? RED_STRIKER : RED_NOZZLE,
            STONE_CHIP, state.on("ti_stored") ? RED_LATCH : RED_NOZZLE,
            path.equals("dispenser") ? CORD_FIBRE : STEEL_CHIP);
         case "hopper" -> cycle(slot, state.on("enabled") ? RED_HOPPER : RED_LOCK,
            STEEL_CHIP, state.on("ti_stored") ? RED_HOPPER : RED_NOZZLE, RED_HOPPER);
         case "crafter" -> cycle(slot, state.on("crafting") ? RED_STRIKER : RED_LOCKPLATE, WOOD_SLIVER,
            signal(state.on("triggered")), state.on("ti_stored") ? RED_CONTACT : RED_WAFER);
         case "note_block" -> cycle(slot, state.on("powered") ? RED_VIBRATION : RED_SPEAKER,
            RED_SPEAKER, state.number("note") >= 12 ? SPLINTER : RED_SPEAKER, null);
         case "jukebox" -> cycle(slot, state.on("has_record") ? RED_DISC : RED_SPEAKER, null,
            state.on("has_record") && state.on("ti_active") ? RED_VIBRATION : RED_NEEDLE, RED_SPEAKER);
         // UNSTABLE is a break rule. It does not mean a TNT entity has a lit fuse.
         case "tnt" -> cycle(slot, RED_WRAP, RED_FUSE, RED_WRAP, RED_WRAP);
         case "sculk_sensor", "calibrated_sculk_sensor", "sculk_shrieker" -> sensor(path, state, index);
         case "sculk_catalyst" -> state.on("bloom")
            ? cycle(slot, SOUL, RED_ECHO, bone(index), RED_TENDRIL)
            : cycle(slot, null, RED_TENDRIL, bone(index), null);
         case "rail", "powered_rail", "detector_rail", "activator_rail", "controller_rail" -> rail(path, state, slot);
         case "light_weighted_pressure_plate" -> state.number("power") > 0 && slot == 0 ? GOLD_CURL : GOLD_FLAKE;
         // Power moves the iron, but does not add a redstone contact or a brass latch.
         // These neutral hardware masks take their colour from the active block icon.
         case "heavy_weighted_pressure_plate" -> cycle(slot, state.number("power") > 0 ? HW_ANGLE : HW_WEB,
            null, HW_STRIP, null);
         case "iron_door", "iron_trapdoor" -> cycle(slot, state.on("open") ? HW_RIVET : HW_ANGLE,
            null, HW_WEB, HW_STRIP);
         case "stone_pressure_plate", "stone_button" -> state.on("powered") && slot == 0 ? PEBBLE : STONE_CHIP;
         case "polished_blackstone_button", "polished_blackstone_pressure_plate" ->
            state.on("powered") && slot == 0 ? FLINT : BLACKSTONE_CHIP;
         case "analog_lever" -> cycle(slot, wire(state.number("ti_level"), 0), RED_LEVER, RED_CONTACT, HINGE_PIN);
         // Create's lit model follows the latched output. The input and pending activation can both precede it.
         case "rose_quartz_lamp" -> switch (index % 5) {
            case 0 -> state.on("powering") ? RED_MOTE : ROSE_CHIP;
            case 1 -> ROSE_POINT;
            case 2 -> state.on("powered") ? RED_CONTACT : ROSE_CHIP;
            case 3 -> state.on("activate") ? RED_LATCH : ROSE_POINT;
            default -> ROSE_CHIP;
         };
         case "factory_gauge" -> cycle(slot, DIAL_NEEDLE, BRASS_BEZEL,
            state.on("powered") ? RED_LIVE : SHAFT_PIN, SHARD);
         case "powered_latch", "powered_toggle_latch", "pulse_extender", "pulse_repeater", "pulse_timer" ->
            diode(path, state, slot);
         case "redstone_link" -> cycle(slot, signal(state.on("powered") || state.number("ti_level") > 0), RED_AERIAL,
            state.on("receiver") ? RED_COIL : RED_CONTACT, BRASS_SWARF);
         case "redstone_contact", "elevator_contact" -> cycle(slot, signal(state.on("powering") || state.on("powered")),
            RED_CONTACT, state.on("calling") ? RED_MOTE : RED_COPPER_PIN, ANDESITE_RIVET);
         case "content_observer", "track_observer" -> cycle(slot, signal(state.on("powered")),
            RED_LENS, BRASS_BEZEL, RED_CONTACT);
         case "stockpile_switch" -> cycle(slot, wire(state.number("ti_level"), 0), RED_CONTACT,
            state.number("level") > 0 ? RED_LATCH : RED_LENS, BRASS_BEZEL);
         case "lectern_controller" -> cycle(slot, signal(state.on("powered")),
            state.on("has_book") ? RED_LEVER : WOOD_SLIVER, WOOD_SLIVER, RED_CONTACT);
         case "stock_link", "display_link", "redstone_requester" -> cycle(slot, signal(state.on("powered")),
            RED_AERIAL, BRASS_BEZEL, RED_COIL);
         case "display_board" -> cycle(slot, state.on("ti_active") ? RED_STRIKER : RED_FLAP,
            RED_FLAP, ANDESITE_RIVET, RED_FLAP);
         case "track_signal" -> cycle(slot, state.on("powered") ? RED_GLASS_LIT : RED_LENS,
            RED_LENS, RED_LOCKPLATE, STEEL_CHIP);
         default -> panelsAndControls(path, state, slot);
      };
   }

   static int tint(String path, DebrisKind kind, DeviceState state, java.util.function.IntUnaryOperator wireColor) {
      // Tint only the dust mask. Contacts, glass and torch cores keep their own material.
      if (kind == RED_LIVE || kind == RED_MOTE || kind == RED_WARM || kind == RED_WIRE || kind == RED_GRAIN) {
         if (path.equals("rose_quartz_lamp")) return 0xff85b3;
         int power = switch (path) {
            case "redstone_wire", "daylight_detector" -> state.number("power");
            case "comparator", "analog_lever", "stockpile_switch" -> state.number("ti_level");
            case "redstone_link" -> state.number("ti_level") > 0 ? state.number("ti_level") : state.on("powered") ? 15 : 0;
            default -> kind == RED_LIVE || kind == RED_MOTE ? 15 : -1;
         };
         if (power >= 0) return wireColor.applyAsInt(Math.min(power, 15)) & 0xffffff;
         return 0x670404;
      }
      if ((kind == RED_FILAMENT || kind == RED_TUBE) && path.endsWith("nixie_tube")) {
         return nixieColor(path);
      }
      return switch (kind) {
         case RED_FILAMENT -> 0xffce73;
         case RED_CONTACT -> switch (path) {
            case "redstone_contact", "elevator_contact", "redstone_link", "stockpile_switch",
                 "content_observer", "track_observer" -> 0xffeb8c;
            case "rose_quartz_lamp" -> 0xd67b5b;
            default -> 0xb4c1b8;
         };
         default -> 0xffffff;
      };
   }

   // Create 6.0.10 DyeHelper's bright endpoints. The unpainted tube uses orange.
   private static int nixieColor(String path) {
      return switch (path) {
         case "white_nixie_tube" -> 0xedeae5;
         case "black_nixie_tube" -> 0x45403b;
         case "red_nixie_tube" -> 0xb13937;
         case "green_nixie_tube" -> 0x208a46;
         case "brown_nixie_tube" -> 0xac855c;
         case "blue_nixie_tube" -> 0x5391e1;
         case "gray_nixie_tube" -> 0x5d666f;
         case "light_gray_nixie_tube" -> 0x95969b;
         case "purple_nixie_tube" -> 0x9f54ae;
         case "cyan_nixie_tube" -> 0x3eabb4;
         case "pink_nixie_tube" -> 0xd5a8cb;
         case "lime_nixie_tube" -> 0xa3df55;
         case "yellow_nixie_tube" -> 0xe6d756;
         case "light_blue_nixie_tube" -> 0x69ced2;
         case "magenta_nixie_tube" -> 0xf062b0;
         default -> 0xee9246;
      };
   }

   private static DebrisKind panelsAndControls(String path, DeviceState state, int slot) {
      if (!VANILLA.contains(path) && !CREATE.contains(path)) return null;
      if (path.endsWith("nixie_tube")) {
         return cycle(slot, state.on("ti_active") ? RED_FILAMENT : RED_TUBE, RED_TUBE, RED_COPPER_PIN, SLIVER);
      }
      if (path.endsWith("copper_bulb")) {
         // Bulbs can stay lit when power is removed or be dark during a later pulse.
         return cycle(slot, state.on("lit") ? RED_FILAMENT : RED_LAMP, COPPER_CURL,
            state.on("powered") ? RED_MOTE : COPPER_CHIP, COPPER_CHIP);
      }
      if (path.endsWith("_button") || path.endsWith("_pressure_plate")) {
         // The remaining controls are wooden. Their icon follows the actual plank species.
         return slot == 3 || (slot == 1 && state.on("powered")) ? null : SPLINTER;
      }
      boolean open = state.on("open");
      DebrisKind joint = open ? HINGE_PIN : RED_LATCH;
      if (path.contains("copper_")) return cycle(slot, joint, COPPER_CURL, COPPER_CHIP, COPPER_CURL);
      if (path.startsWith("framed_glass_")) return cycle(slot, joint, SHARD, SLIVER, SHARD);
      if (path.startsWith("train_")) return cycle(slot, joint, STEEL_CHIP, RED_LOCK, STEEL_CHIP);
      if (path.equals("brass_door")) return cycle(slot, joint, BRASS_SWARF, BRASS_BEZEL, BRASS_SWARF);
      if (path.equals("andesite_door")) return cycle(slot, joint, ANDESITE_RIVET, WOOD_SLIVER, STEEL_CHIP);
      // Wooden gates have no brass hardware. Keep more of the original grain on an open panel.
      return cycle(slot, SPLINTER, open ? null : SPLINTER, null, SPLINTER);
   }

   private static DebrisKind wireTrap(String path, DeviceState state, int slot) {
      if (path.equals("tripwire_hook")) {
         return cycle(slot, state.on("powered") ? RED_STRIKER : RED_HOOK, RED_HOOK,
            state.on("attached") ? CORD_FIBRE : STEEL_CHIP, WOOD_SLIVER);
      }
      return state.on("attached") && !state.on("disarmed") && slot == 0 ? CORD_END : CORD_FIBRE;
   }

   private static DebrisKind piston(String path, DeviceState state, int slot) {
      // An extended base has already moved its head (and slime pad) into another cell.
      boolean base = path.equals("piston") || path.equals("sticky_piston");
      if (base && state.on("extended")) return cycle(slot, RED_PISTON_ROD, STONE_CHIP, PISTON_COLLAR, RED_WIRE);
      boolean sticky = path.equals("sticky_piston") || "sticky".equals(state.value("type"));
      return cycle(slot, sticky ? GEL_BIT : RED_PISTON_PAD, RED_PISTON_PAD,
         state.on("short") ? STEEL_CHIP : RED_PISTON_ROD, base ? STONE_CHIP : STEEL_CHIP);
   }

   private static DebrisKind bone(int index) {
      return (index & 4) == 0 ? RED_SCULK_RIB : RED_SCULK_BONE;
   }

   private static DebrisKind sensor(String path, DeviceState state, int index) {
      boolean active = state.on("shrieking") || "active".equals(state.value("sculk_sensor_phase"));
      // Put the accented material near the front. Low-volume sensors may only get
      // one cycle before the remaining slots go to wisps and dust.
      boolean calibrated = path.equals("calibrated_sculk_sensor");
      boolean shrieker = path.equals("sculk_shrieker");
      var part = calibrated ? ((index & 4) == 0 ? RED_AMETHYST_TIP : RED_AMETHYST_FLAKE)
         : shrieker ? bone(index) : RED_TENDRIL;
      return cycle(index & 3, active ? RED_ECHO : RED_TENDRIL, part,
         active ? RED_TENDRIL : calibrated ? RED_AMETHYST_FLAKE : null, active ? SOUL : null);
   }

   private static DebrisKind rail(String path, DeviceState state, int slot) {
      boolean powered = state.on("powered") || state.number("power") > 0;
      if (path.equals("rail")) return cycle(slot, RED_RAIL_CLIP, WOOD_SLIVER, STEEL_CHIP, RED_RAIL_CLIP);
      return cycle(slot, signal(powered), RED_RAIL_CLIP, path.equals("powered_rail") ? GOLD_FLAKE : STEEL_CHIP,
         path.equals("detector_rail") ? RED_CONTACT : WOOD_SLIVER);
   }

   private static DebrisKind diode(String path, DeviceState state, int slot) {
      // Create's BrassDiodeBlock.getOutputSignal XORs the stored output with the inversion setting.
      boolean output = state.on("powering") ^ state.on("inverted");
      return cycle(slot, signal(output), path.startsWith("pulse_") ? RED_DIODE : RED_LATCH,
         state.on("powered_side") ? RED_LOCK : BRASS_BEZEL, signal(state.on("powered")));
   }

   private static DebrisKind signal(boolean active) {
      return active ? RED_LIVE : RED_WIRE;
   }

   private static DebrisKind wire(int power, int slot) {
      if (power <= 0) return slot % 2 == 0 ? RED_WIRE : RED_GRAIN;
      if (power < 8) return slot % 2 == 0 ? RED_WARM : RED_GRAIN;
      return slot == 0 || (power == 15 && slot == 2) ? RED_LIVE : slot == 1 ? RED_MOTE : RED_WARM;
   }

   private static DebrisKind cycle(int slot, DebrisKind first, DebrisKind second, DebrisKind third, DebrisKind last) {
      return switch (slot) {
         case 0 -> first;
         case 1 -> second;
         case 2 -> third;
         default -> last;
      };
   }
}
