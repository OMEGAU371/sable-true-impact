package io.github.omegau371.trueimpact.client;

/** A flame requires evidence of combustion, not just light, redstone power or a hot-looking fragment. */
record FireSource(Kind kind, boolean soul, int limit) {
   enum Kind { OPEN, CAMP, TORCH, WALL, LANTERN, CANDLE, CAKE, FURNACE, PUMPKIN, BURNER, ENGINE }
   enum Part { FLAME, SPARK, ASH }

   static FireSource select(String namespace, String path, DeviceState state) {
      FireSource source = switch (namespace) {
         case "minecraft" -> vanilla(path, state);
         case "create" -> switch (path) {
            case "lit_blaze_burner" -> burner(state.value("flame_type"), "regular", "soul");
            case "blaze_burner" -> switch (state.value("blaze")) {
               case "fading", "kindled" -> new FireSource(Kind.BURNER, false, 20);
               case "seething" -> new FireSource(Kind.BURNER, true, 20);
               default -> null;
            };
            default -> null;
         };
         case "aeronautics" -> path.equals("adjustable_burner") && state.on("ti_active")
            ? burner(state.value("variant"), "fire", "soulful") : null;
         case "simulated" -> path.endsWith("_portable_engine") && state.on("ti_active")
            ? new FireSource(Kind.ENGINE, state.on("ti_stored"), 16) : null;
         default -> null;
      };
      return source != null && !state.on("waterlogged") ? source : null;
   }

   private static FireSource burner(String variant, String ordinary, String blue) {
      if (!ordinary.equals(variant) && !blue.equals(variant)) return null;
      return new FireSource(Kind.BURNER, blue.equals(variant), 18);
   }

   private static FireSource vanilla(String path, DeviceState state) {
      boolean soul = path.startsWith("soul_");
      return switch (path) {
         case "fire", "soul_fire" -> new FireSource(Kind.OPEN, soul, 11);
         case "torch", "soul_torch" -> new FireSource(Kind.TORCH, soul, 10);
         case "wall_torch", "soul_wall_torch" -> new FireSource(Kind.WALL, soul, 10);
         case "campfire", "soul_campfire" -> state.on("lit") ? new FireSource(Kind.CAMP, soul, 24) : null;
         case "lantern", "soul_lantern" -> new FireSource(Kind.LANTERN, soul, 10);
         case "jack_o_lantern" -> new FireSource(Kind.PUMPKIN, false, 12);
         case "furnace", "blast_furnace", "smoker" -> state.on("lit") ? new FireSource(Kind.FURNACE, false, 18) : null;
         default -> {
            if (path.equals("candle") || path.endsWith("_candle")) {
               yield state.on("lit") ? new FireSource(Kind.CANDLE, false, 1 + Math.clamp(state.number("candles"), 1, 4)) : null;
            }
            if (path.equals("candle_cake") || path.endsWith("_candle_cake")) {
               yield state.on("lit") ? new FireSource(Kind.CAKE, false, 16) : null;
            }
            yield null;
         }
      };
   }

   boolean bare() {
      return kind == Kind.OPEN;
   }

   boolean burnsWood() {
      return kind == Kind.CAMP || kind == Kind.TORCH || kind == Kind.WALL || kind == Kind.FURNACE;
   }

   // Reserve solid slots for the original housing, fuel, glass or wick whenever possible.
   int airborne(int count) {
      if (bare() || count <= 1) return count;
      return switch (kind) {
         case CAKE -> 1;
         case CAMP, TORCH, WALL, BURNER -> (2 * count + 1) / 3;
         default -> count / 2;
      };
   }

   boolean small(int slot) {
      return switch (kind) {
         case CAMP, OPEN, BURNER -> slot % 2 != 0 || slot == 4;
         case FURNACE, ENGINE -> slot > 0;
         default -> true;
      };
   }

   Part part(int slot) {
      if (bare()) return slot % 3 == 0 ? Part.FLAME : Part.SPARK;
      return switch (slot % 6) {
         case 0, 4 -> Part.FLAME;
         case 2, 5 -> Part.ASH;
         default -> Part.SPARK;
      };
   }
}
