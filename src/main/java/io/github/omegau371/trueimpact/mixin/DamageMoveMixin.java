package io.github.omegau371.trueimpact.mixin;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import io.github.omegau371.trueimpact.storage.DamageSession;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
public abstract class DamageMoveMixin {
    // Sable moves all destination blocks, then clears the source. Both plots still
    // exist at RETURN. Reuse the exact transform and block set from that operation.
    @Inject(method = "moveBlocks", at = @At("RETURN"), require = 1)
    private static void trueImpact$moveDamage(ServerLevel source, SubLevelAssemblyHelper.AssemblyTransform transform,
                                               Iterable<BlockPos> blocks, CallbackInfo ci) {
        DamageSession.moved(source, transform.getLevel(), blocks, transform::apply);
    }

    @Inject(method = "assembleBlocks", at = @At("RETURN"), require = 1)
    private static void trueImpact$trackSplit(ServerLevel level, BlockPos anchor, Iterable<BlockPos> blocks,
            dev.ryanhcode.sable.companion.math.BoundingBox3ic bounds,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<dev.ryanhcode.sable.sublevel.ServerSubLevel> result) {
        io.github.omegau371.trueimpact.sable.SplitMotion.assembled(level,anchor,result.getReturnValue());
    }
}
