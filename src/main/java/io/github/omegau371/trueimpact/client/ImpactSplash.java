package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.network.ImpactBurst;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraft.world.level.material.FluidState;

/** Liquid displaced by a nearby impact. Only inspect the contact column and the damaged block. */
record ImpactSplash(DebrisKind.Family family, double y) {
   static ImpactSplash at(ClientLevel level, ImpactBurst burst, DebrisKind.Family family) {
      var source = BuiltInRegistries.BLOCK.getKey(burst.state().getBlock());
      boolean dock = source.getNamespace().equals("simulated") && (source.getPath().equals("docking_connector")
         || source.getPath().equals("paired_docking_connector"));
      if (containsFluid(family) || dock) {
         // Never infer pipe contents from a waterlogged casing or from the impact column.
         var id = burst.machine().fluid();
         if (id == null || (burst.flags() & ImpactBurst.BREAK) == 0) return null;
         var liquid = switch (id.toString()) {
            case "minecraft:lava", "minecraft:flowing_lava" -> DebrisKind.Family.LAVA;
            case "create:honey", "create:flowing_honey" -> DebrisKind.Family.HONEY;
            case "create:chocolate", "create:flowing_chocolate" -> DebrisKind.Family.CHOCOLATE;
            default -> DebrisKind.Family.WATER;
         };
         return new ImpactSplash(liquid, burst.y());
      }
      var pos = BlockPos.containing(burst.x(), burst.y(), burst.z());
      if (!level.hasChunkAt(pos)) return null;
      // The server may already have removed a waterlogged block by the time feedback arrives.
      var wet = liquid(burst.state().getFluidState());
      if (wet != null) return new ImpactSplash(wet, burst.y() + (burst.terrainBreak() ? 0.51 : 0.01));
      var state = level.getFluidState(pos);
      if (state.isEmpty() && burst.y() - pos.getY() < 0.28) {
         pos = pos.below();
         state = level.getFluidState(pos);
      }
      var fluid = liquid(state);
      if (fluid == null || !level.getFluidState(pos.above()).isEmpty()) return null;
      double surface = pos.getY() + state.getHeight(level, pos);
      return Math.abs(surface - burst.y()) <= 0.55 ? new ImpactSplash(fluid, surface + 0.01) : null;
   }

   private static boolean containsFluid(DebrisKind.Family family) {
      return switch (family) {
         case PIPE, CLEAR_PIPE, SMART_PIPE, CASED_PIPE, VALVE, PUMP, TANK, UNWINDOWED_TANK, CREATIVE_TANK,
            SPOUT, BASIN, DRAIN, HOSE, FLUID_PORT, STEAM, WHISTLE, BACKTANK, ARMOURED_TANK -> true;
         default -> false;
      };
   }

   static int tint(ResourceLocation id, int water) {
      if (id == null || id.getNamespace().equals("minecraft")) return water;
      if (id.getNamespace().equals("create") && id.getPath().endsWith("tea")) return 0xb36235;
      try {
         var fluid = BuiltInRegistries.FLUID.getOptional(id).orElse(null);
         if (fluid != null) return IClientFluidTypeExtensions.of(fluid).getTintColor() & 0xffffff;
      } catch (RuntimeException | LinkageError unavailable) {
         // Optional client fluid extensions may require a stack with components.
      }
      return 0xffffff;
   }

   private static DebrisKind.Family liquid(FluidState state) {
      if (state.isEmpty()) return null;
      if (state.is(FluidTags.WATER)) return DebrisKind.Family.WATER;
      if (state.is(FluidTags.LAVA)) return DebrisKind.Family.LAVA;
      return null;
   }
}
