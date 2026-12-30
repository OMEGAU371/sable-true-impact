package io.github.omegau371.trueimpact.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback;
import io.github.omegau371.trueimpact.sable.PlotColliderBakery;
import io.github.omegau371.trueimpact.sable.VoxelContactCallback;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
   targets = {"dev.ryanhcode.sable.physics.impl.rapier.collider.RapierVoxelColliderBakery"},
   remap = false
)
public abstract class DiagnosticCallbackWrapperMixin {
   // Compose with other callback providers. Let Sable resolve its callback once.
   @ModifyExpressionValue(
      method = {"buildPhysicsDataForBlock"},
      at = @At(
         value = "INVOKE",
         target = "Ldev/ryanhcode/sable/api/block/BlockWithSubLevelCollisionCallback;sable$getCallback(Lnet/minecraft/world/level/block/state/BlockState;)Ldev/ryanhcode/sable/api/physics/callback/BlockSubLevelCollisionCallback;",
         remap = false
      ),
      require = 0,
      remap = false
   )
   private BlockSubLevelCollisionCallback trueImpact$wrapCallback(BlockSubLevelCollisionCallback original, BlockState state) {
      // The terrain half already identifies both voxels. Keep every provider's own callback.
      if (original == null && (Object)this instanceof PlotColliderBakery) return null;
      return new VoxelContactCallback(original, state, this);
   }
}
