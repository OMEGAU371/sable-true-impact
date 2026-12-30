package io.github.omegau371.trueimpact.client;

import java.util.HashMap;
import java.util.Map;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;

/** Simulated 1.3.0. Cycles are shared across breaks, including the sixteen paint variants. */
final class SimulatedFragments {
   private SimulatedFragments() {}

   private record Paint(int grip, int plate, int housing, int hem, int cloth) {}
   private static final Map<String, Paint> PAINTED = paintedBlocks();

   // Per-channel multipliers for Simulated 1.3.0. Measure only texels varying across the 16 paints,
   // divide their median by each fragment mask's own median, and leave the hardware untinted.
   private static Map<String, Paint> paintedBlocks() {
      var result = new HashMap<String, Paint>();
      add(result, "white", 0xededea, 0xfcf9ef, 0xf1f1ed, 0xededea, 0xf2f3f0);
      add(result, "orange", 0xe5923f, 0xdf913a, 0xc57b40, 0xe5923f, 0xe99541);
      add(result, "magenta", 0xd763b3, 0xe168be, 0xd46cb4, 0xd763b3, 0xdb65b8);
      add(result, "light_blue", 0x47b3c7, 0x46bfd1, 0x59adbc, 0x47b3c7, 0x48b7cc);
      add(result, "yellow", 0xe2b13f, 0xdfb33e, 0xdcb24d, 0xe2b13f, 0xe6b641);
      add(result, "lime", 0x60ba2e, 0x5fb52d, 0x6bb344, 0x60ba2e, 0x62be2f);
      add(result, "pink", 0xffa1b8, 0xffb0c1, 0xfea9bf, 0xffa1b8, 0xffa5be);
      add(result, "gray", 0x445055, 0x49555a, 0x465155, 0x445055, 0x455257);
      add(result, "light_gray", 0x969691, 0x94948c, 0x8d8d87, 0x969691, 0x999a95);
      add(result, "cyan", 0x209da1, 0x21acae, 0x299597, 0x209da1, 0x20a1a6);
      add(result, "purple", 0xa24cbc, 0x9e4eb6, 0xa256b9, 0x9851a6, 0x9a53aa);
      add(result, "blue", 0x4162ad, 0x3f6cbc, 0x4a68a9, 0x4162ad, 0x4264b2);
      add(result, "brown", 0x7e5842, 0x8b6248, 0x7c5b47, 0x7e5842, 0x805a44);
      add(result, "green", 0x227b3e, 0x22853f, 0x2a7843, 0x227b3e, 0x237e40);
      add(result, "red", 0xa9353f, 0xb5393d, 0xa63f49, 0xa9353f, 0xac3641);
      add(result, "black", 0x27272b, 0x2e2e33, 0x2a2a2e, 0x27272b, 0x28282d);
      return Map.copyOf(result);
   }

   private static void add(Map<String, Paint> colors, String name, int grip, int plate, int housing,
                           int hem, int cloth) {
      var paint = new Paint(grip, plate, housing, hem, cloth);
      colors.put(name + "_handle", paint);
      colors.put(name + "_nameplate", paint);
      colors.put(name + "_portable_engine", paint);
      colors.put(name + "_symmetric_sail", paint);
   }

   static int tint(String path, DebrisKind kind, int fallback) {
      if (!dyed(kind)) return 0xffffff;
      Paint paint = PAINTED.get(path);
      if (paint == null) return fallback;
      return switch (kind) {
         case SIM_GRIP -> paint.grip;
         case SIM_PLATE -> paint.plate;
         case SIM_CASE -> paint.housing;
         case SIM_SAIL_HEM -> paint.hem;
         case SAIL_CORNER, CANVAS_STRIP -> paint.cloth;
         default -> 0xffffff;
      };
   }

   static boolean matches(String namespace, String path) {
      return namespace.equals("simulated") && select(path, DeviceState.EMPTY) != null;
   }

   static DebrisKind piece(String path, DeviceState state, int index) {
      Cycle cycle = select(path, state);
      return cycle == null ? null : cycle.parts[Math.floorMod(index, cycle.parts.length)];
   }

   static boolean dyed(DebrisKind kind) {
      return kind == SIM_GRIP || kind == SIM_PLATE || kind == SIM_CASE || kind == SIM_SAIL_HEM
         || kind == SAIL_CORNER || kind == CANVAS_STRIP;
   }

   /** Only a part fixed to the rotating assembly gets the shaft's angular velocity. */
   static boolean turns(String path, DebrisKind kind) {
      if (kind == null) return false;
      return switch (kind) {
         case SIM_CLUTCH, SIM_AUGER, SIM_AUGER_TOOTH, SIM_SHIFT, SIM_DRUM, SIM_WHEEL, SIM_SWIVEL,
              SIM_TORSION, SIM_VANE, GEAR_TOOTH, WINCH_RIM, BEARING_RACE, SHAFT_PIN -> true;
         case BUSHING -> path.equals("auger_shaft") || path.equals("swivel_bearing");
         case SPRING_COIL -> path.equals("torsion_spring");
         default -> false;
      };
   }

   private static Cycle select(String path, DeviceState state) {
      if (PAINTED.containsKey(path)) {
         if (path.endsWith("_handle")) return Cycle.GRIP;
         if (path.endsWith("_nameplate")) return Cycle.NAME;
         if (path.endsWith("_symmetric_sail")) return Cycle.SAIL;
         // Burning and turning are independent. An externally driven engine can be cold.
         if (!state.on("ti_active")) return Cycle.ENGINE;
         return state.on("ti_stored") ? Cycle.SUPERHEATED : Cycle.HOT;
      }
      return switch (path) {
         case "altitude_sensor" -> state.on("ti_active") ? Cycle.ALTITUDE_ON : Cycle.ALTITUDE;
         case "analog_transmission" -> state.on("powered") ? Cycle.TRANSMISSION_ON : Cycle.TRANSMISSION;
         case "auger_cog" -> Cycle.AUGER_COG;
         case "auger_shaft" -> state.on("ti_active") ? Cycle.AUGER_ON : Cycle.AUGER;
         case "copper_handle" -> Cycle.COPPER;
         case "iron_handle" -> Cycle.IRON;
         case "directional_gearshift" ->
            state.on("left_powered") || state.on("right_powered") ? Cycle.SHIFT_ON : Cycle.SHIFT;
         case "modulating_linked_receiver", "directional_linked_receiver" ->
            state.on("powered") ? Cycle.RECEIVER_ON : Cycle.RECEIVER;
         case "paired_docking_connector" -> state.on("ti_stored") ? Cycle.CHARGED_DOCK : Cycle.CATCH;
         case "docking_connector" -> state.on("ti_stored") ? Cycle.CHARGED_DOCK
            : state.on("extended") || state.on("ti_open") ? Cycle.CATCH : Cycle.DOCK;
         case "gimbal_sensor" -> state.on("ti_active") ? Cycle.GYRO_ON : Cycle.GYRO;
         case "laser_pointer" -> state.on("ti_active") ? Cycle.BEAM : Cycle.POINTER;
         case "laser_sensor" -> state.on("powered") || state.on("ti_active") ? Cycle.BEAM : Cycle.SENSOR;
         case "optical_sensor" -> state.on("powered") || state.on("ti_active") ? Cycle.OPTIC_ON : Cycle.OPTIC;
         case "linked_typewriter" -> state.on("powered") ? Cycle.TYPE_ON : Cycle.TYPE;
         case "merging_glue" -> Cycle.GLUE;
         case "navigation_table" -> Cycle.NAV;
         case "physics_assembler" -> state.on("ti_active") ? Cycle.ASSEMBLER_ON : Cycle.ASSEMBLER;
         case "redstone_accumulator" -> state.on("ti_stored") ? Cycle.CAPACITOR_ON : Cycle.CAPACITOR;
         case "redstone_inductor" -> state.on("ti_stored") ? Cycle.INDUCTOR_ON : Cycle.INDUCTOR;
         case "redstone_magnet" -> state.on("powered") ? Cycle.MAGNET_ON : Cycle.MAGNET;
         case "rope_connector" -> state.on("ti_rope") || state.on("ti_stored") ? Cycle.TIED : Cycle.RING;
         case "rope_winch" -> state.on("ti_rope") || state.on("ti_stored") ? Cycle.WINCH : Cycle.DRUM;
         case "spring" -> switch (state.value("size")) {
            case "small" -> Cycle.SMALL;
            case "large" -> Cycle.LARGE;
            default -> Cycle.SPRING;
         };
         case "steering_wheel" -> Cycle.STEER;
         case "swivel_bearing" -> state.on("assembled") || state.on("ti_open") ? Cycle.LINKED : Cycle.BEARING;
         case "swivel_bearing_link_block" -> Cycle.LINKED;
         case "throttle_lever" -> state.number("ti_level") > 0 ? Cycle.LEVER_ON : Cycle.LEVER;
         case "torsion_spring" -> state.on("ti_stored") ? Cycle.WOUND : Cycle.TORSION;
         case "velocity_sensor" -> state.on("ti_active") ? Cycle.VELOCITY_ON : Cycle.VELOCITY;
         default -> null;
      };
   }

   private enum Cycle {
      GRIP(SIM_GRIP, ANDESITE_RIVET, SIM_GRIP),
      NAME(SIM_PLATE, HINGE_PIN, SIM_PLATE, STEEL_CHIP),
      SAIL(SAIL_CORNER, CANVAS_STRIP, SIM_SAIL_HEM, CANVAS_STRIP),
      ENGINE(SIM_CASE, SIM_PISTON, SHAFT_PIN, SIM_CASE, STEEL_CHIP),
      HOT(SIM_CASE, SIM_EMBER, SIM_PISTON, SHAFT_PIN, SIM_CASE, STEEL_CHIP),
      SUPERHEATED(SIM_CASE, SIM_BLUE_EMBER, SIM_PISTON, SHAFT_PIN, SIM_CASE, STEEL_CHIP),
      ALTITUDE(SIM_DIAL, SLIVER, ANDESITE_RIVET),
      ALTITUDE_ON(SIM_DIAL, SIM_LIVE_DIODE, SLIVER, ANDESITE_RIVET),
      TRANSMISSION(SIM_CLUTCH, GEAR_TOOTH, BRASS_BEZEL, SHAFT_PIN),
      TRANSMISSION_ON(SIM_CLUTCH, SIM_LIVE_DIODE, GEAR_TOOTH, SHAFT_PIN, BRASS_BEZEL),
      AUGER_COG(SIM_AUGER_TOOTH, SHAFT_PIN, SIM_AUGER, STEEL_CHIP),
      AUGER(SIM_AUGER, BUSHING, SHAFT_PIN, STEEL_CHIP),
      AUGER_ON(SIM_AUGER, SIM_LIVE_DIODE, BUSHING, SHAFT_PIN, STEEL_CHIP),
      COPPER(SIM_COPPER_GRIP, COPPER_CHIP, COPPER_CURL),
      IRON(SIM_IRON_GRIP, ANDESITE_RIVET, STEEL_CHIP),
      SHIFT(SIM_SHIFT, GEAR_TOOTH, SHAFT_PIN, STEEL_CHIP),
      SHIFT_ON(SIM_SHIFT, SIM_LIVE_DIODE, GEAR_TOOTH, SHAFT_PIN, STEEL_CHIP),
      RECEIVER(SIM_LINK, SIM_DIODE, BRASS_BEZEL, COPPER_CHIP),
      RECEIVER_ON(SIM_LINK, SIM_LIVE_DIODE, BRASS_BEZEL, COPPER_CHIP),
      DOCK(SIM_DOCK, BRASS_BEZEL, SIM_LATCH, STEEL_CHIP),
      CATCH(SIM_CATCH, SIM_DOCK, HINGE_PIN, BRASS_BEZEL),
      CHARGED_DOCK(SIM_DOCK, SIM_LIVE_DIODE, SIM_CATCH, BRASS_BEZEL),
      GYRO(SIM_GYRO, SIM_DIAL, BRASS_SWARF, SLIVER),
      GYRO_ON(SIM_GYRO, SIM_LIVE_DIODE, SIM_DIAL, BRASS_SWARF, SLIVER),
      POINTER(SIM_LENS, STEEL_CHIP, ANDESITE_RIVET, SLIVER),
      SENSOR(SIM_LENS, SIM_DIODE, ANDESITE_RIVET, WOOD_SLIVER),
      BEAM(SIM_LASER, SIM_LENS, ANDESITE_RIVET, SLIVER),
      OPTIC(SIM_LENS, BRASS_BEZEL, SIM_DIODE, SLIVER),
      OPTIC_ON(SIM_LENS, SIM_LIVE_DIODE, BRASS_BEZEL, SLIVER),
      TYPE(SIM_KEY, SIM_LINK, SIM_KEY, BRASS_BEZEL, WOOD_SLIVER),
      TYPE_ON(SIM_KEY, SIM_LIVE_DIODE, SIM_LINK, SIM_KEY, BRASS_BEZEL),
      GLUE(SIM_GLUE, GEL_BIT, SIM_GLUE),
      NAV(SIM_COMPASS, SIM_DIAL, SLIVER, WOOD_SLIVER),
      ASSEMBLER(SIM_LATCH, ANDESITE_RIVET, HINGE_PIN, STEEL_CHIP),
      ASSEMBLER_ON(SIM_LATCH, SIM_LIVE_DIODE, ANDESITE_RIVET, HINGE_PIN),
      CAPACITOR(SIM_DIODE, BRASS_BEZEL, SIM_DIODE, STEEL_CHIP),
      CAPACITOR_ON(SIM_LIVE_DIODE, BRASS_BEZEL, SIM_DIODE, STEEL_CHIP),
      INDUCTOR(SIM_WINDING, COPPER_CURL, SIM_DIODE, BRASS_BEZEL),
      INDUCTOR_ON(SIM_WINDING, SIM_LIVE_DIODE, COPPER_CURL, BRASS_BEZEL),
      MAGNET(SIM_MAGNET, SIM_WINDING, STEEL_CHIP),
      MAGNET_ON(SIM_MAGNET, SIM_LIVE_DIODE, SIM_WINDING, STEEL_CHIP),
      RING(SIM_RING, BUSHING, STEEL_CHIP),
      TIED(SIM_RING, SIM_STRAND, CORD_END, BUSHING),
      DRUM(SIM_DRUM, STEEL_CHIP, SHAFT_PIN, WINCH_RIM),
      WINCH(SIM_STRAND, WINCH_RIM, CORD_END, SHAFT_PIN, CORD_FIBRE, SIM_DRUM),
      SMALL(SIM_SMALL_COIL, STEEL_CHIP, SIM_SMALL_COIL),
      LARGE(SIM_WIDE_COIL, STEEL_CHIP, SPRING_COIL, SIM_WIDE_COIL),
      SPRING(SPRING_COIL, STEEL_CHIP, SIM_SMALL_COIL),
      STEER(SIM_WHEEL, SHAFT_PIN, SIM_WHEEL, ANDESITE_RIVET),
      BEARING(SIM_SWIVEL, BUSHING, SHAFT_PIN, STEEL_CHIP),
      LINKED(SIM_SWIVEL, BEARING_RACE, ANDESITE_RIVET, SIM_LATCH),
      LEVER(SIM_THROTTLE, WOOD_SLIVER, HINGE_PIN),
      LEVER_ON(SIM_THROTTLE, SIM_LIVE_DIODE, WOOD_SLIVER, HINGE_PIN),
      TORSION(SIM_TORSION, STEEL_CHIP, SHAFT_PIN),
      WOUND(SIM_TORSION, SPRING_COIL, SIM_TORSION, STEEL_CHIP, SHAFT_PIN),
      VELOCITY(SIM_VANE, WOOD_SLIVER, SIM_VANE, STEEL_CHIP),
      VELOCITY_ON(SIM_VANE, SIM_LIVE_DIODE, SIM_VANE, WOOD_SLIVER, STEEL_CHIP);

      final DebrisKind[] parts;
      Cycle(DebrisKind... parts) {
         this.parts = parts;
      }
   }
}
