package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings.Style;
import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;

final class ParticleStyle {
   private ParticleStyle() {}

   // Unknown namespaces can coincidentally share a vanilla path. Consult recipes before name heuristics.
   static boolean external(String namespace) {
      return switch (namespace) {
         case "minecraft", "create", "simulated", "aeronautics", "offroad" -> false;
         default -> true;
      };
   }

   static Family resolve(Style style, Family normal, boolean adaptive, ClientLevel level, BlockState state) {
      return select(style, normal, adaptive, () -> AdaptiveFragments.resolve(level, state));
   }

   static Family select(Style style, Family normal, boolean adaptive, java.util.function.Supplier<Family> lookup) {
      return switch (style) {
         case AUTO -> normal == Family.DEFAULT && adaptive ? lookup.get() : normal;
         case OFF -> Family.NO_DEBRIS;
         case ADAPTIVE -> lookup.get();
         case GENERIC, VANILLA -> Family.DEFAULT;
         case WOOD -> Family.BOARD;
         case LOG -> Family.LOG;
         case LEAVES -> Family.FOLIAGE;
         case STONE -> Family.ROCK;
         case BRICK -> Family.BRICKWORK;
         case METAL -> Family.METAL;
         case GLASS -> Family.GLASS;
         case WOOL -> Family.CLOTH;
         case GEM -> Family.GEM;
      };
   }
}
