package io.github.omegau371.trueimpact.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.physics.impl.rapier.collider.RapierVoxelColliderBakery;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.util.LevelAccelerator;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import io.github.omegau371.trueimpact.sable.PlotColliderBakery;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "dev.ryanhcode.sable.physics.impl.rapier.RapierPhysicsPipeline", remap = false)
public abstract class PlotColliderMixin {
   @Unique private static final String TI_BAKERY =
      "Ldev/ryanhcode/sable/physics/impl/rapier/RapierPhysicsPipeline;colliderBakery:Ldev/ryanhcode/sable/physics/impl/rapier/collider/RapierVoxelColliderBakery;";
   @Shadow @Final private ServerLevel level;
   @Shadow @Final private LevelAccelerator accelerator;
   @Unique private PlotColliderBakery trueImpact$plotBakery;

   // Resolve ownership once per upload, including negative lookups. Never cache
   // ownership across calls because a plot can be freed and reassigned.
   @ModifyExpressionValue(method = "handleChunkSectionAddition",
      at = @At(value = "FIELD", target = TI_BAKERY, remap = false), require = 0, remap = false)
   private RapierVoxelColliderBakery trueImpact$sectionBakery(RapierVoxelColliderBakery original,
         LevelChunkSection section, int x, int y, int z, @Share("tiSection") LocalRef<RapierVoxelColliderBakery> cache) {
      RapierVoxelColliderBakery selected = cache.get();
      if (selected == null) {
         selected = trueImpact$selectBakery(original, x, z, 0, 0);
         cache.set(selected);
      }
      return selected;
   }

   @ModifyExpressionValue(method = "handleBlockChange",
      at = @At(value = "FIELD", target = TI_BAKERY, remap = false), require = 0, remap = false)
   private RapierVoxelColliderBakery trueImpact$changeBakery(RapierVoxelColliderBakery original,
         SectionPos pos, LevelChunkSection section, int x, int y, int z,
         @Share("tiChange") LocalRef<RapierVoxelColliderBakery> cache) {
      RapierVoxelColliderBakery selected = cache.get();
      if (selected == null) {
         // Sable also refreshes the six neighbours. The low four bits survive
         // conversion from section-relative to absolute block coordinates.
         selected = trueImpact$selectBakery(original, pos.x(), pos.z(),
            trueImpact$edgeOffset(x), trueImpact$edgeOffset(z));
         cache.set(selected);
      }
      return selected;
   }

   @Unique
   private static int trueImpact$edgeOffset(int coordinate) {
      return switch (coordinate & 15) {
         case 0 -> -1;
         case 15 -> 1;
         default -> 0;
      };
   }

   @Unique
   private RapierVoxelColliderBakery trueImpact$selectBakery(RapierVoxelColliderBakery original,
         int x, int z, int dx, int dz) {
      if (original.getClass() != RapierVoxelColliderBakery.class || !ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED
            || ImpactRuntimeConfig.LOG_BLOCK_CALLBACK || DiagnosticConfig.ENABLED || !level.getServer().isSameThread()) {
         return original;
      }
      SubLevelContainer container = SubLevelContainer.getContainer(level);
      if (container == null) return original;
      LevelPlot plot = container.getPlot(x, z);
      if (plot == null || plot.getSubLevel().isRemoved()
            || (dx != 0 && container.getPlot(x + dx, z) != plot)
            || (dz != 0 && container.getPlot(x, z + dz) != plot)) {
         return original;
      }
      if (trueImpact$plotBakery == null) trueImpact$plotBakery = new PlotColliderBakery(accelerator, original);
      return trueImpact$plotBakery;
   }
}
