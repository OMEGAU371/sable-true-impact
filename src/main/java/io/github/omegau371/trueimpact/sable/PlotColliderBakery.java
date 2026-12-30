package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.block.BlockWithSubLevelCollisionCallback;
import dev.ryanhcode.sable.physics.impl.rapier.collider.RapierVoxelColliderBakery;
import dev.ryanhcode.sable.physics.impl.rapier.collider.RapierVoxelColliderData;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A separate Sable cache for ordinary blocks on a moving plot. The callback is
 * fixed at bake time, so sharing a plot entry with terrain would lose world hits.
 * DiagnosticCallbackWrapperMixin still wraps every callback supplied by Sable.
 */
public final class PlotColliderBakery extends RapierVoxelColliderBakery {
   // Rapier packs a collider handle into 16 bits. Keep the additional entries
   // bounded per pipeline and leave headroom for ordinary world uploads.
   private static final int MAX_PLOT_STATES = 256;
   private final Set<BlockState> cached = Collections.newSetFromMap(new IdentityHashMap<>());
   private boolean nearLimit;
   private final RapierVoxelColliderBakery original;

   public PlotColliderBakery(BlockGetter accelerator, RapierVoxelColliderBakery original) {
      super(accelerator);
      this.original = original;
   }

   @Override
   public RapierVoxelColliderData getPhysicsDataForBlock(BlockState state) {
      if (cached.contains(state)) return super.getPhysicsDataForBlock(state);
      // A provider may return a new stateful listener on every lookup. Keep its
      // original instance even when the same state appears on both sides.
      if (nearLimit || cached.size() >= MAX_PLOT_STATES || state.isAir() || !state.getFluidState().isEmpty()
            || state.getBlock() instanceof BlockWithSubLevelCollisionCallback
            || state.getBlock().hasDynamicShape() || state.hasOffsetFunction()) {
         return original.getPhysicsDataForBlock(state);
      }
      RapierVoxelColliderData data = super.getPhysicsDataForBlock(state);
      cached.add(state);
      if (data != null && data.handle() >= 0xf000) nearLimit = true;
      return data;
   }
}
