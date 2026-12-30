package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.network.ImpactBurst;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;

/** Liquid displaced by a nearby impact. Only inspect the contact column and the damaged block. */
record ImpactSplash(DebrisKind.Family family, double y) {
   static ImpactSplash at(ClientLevel level, ImpactBurst burst) {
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

   private static DebrisKind.Family liquid(FluidState state) {
      if (state.isEmpty()) return null;
      if (state.is(FluidTags.WATER)) return DebrisKind.Family.WATER;
      if (state.is(FluidTags.LAVA)) return DebrisKind.Family.LAVA;
      return null;
   }
}
