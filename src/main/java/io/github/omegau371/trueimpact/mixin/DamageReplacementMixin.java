package io.github.omegau371.trueimpact.mixin;

import io.github.omegau371.trueimpact.storage.DamageSession;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Covers commands, explosions and machines as well as player replacements. */
@Mixin(LevelChunk.class)
public abstract class DamageReplacementMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void trueImpact$replace(BlockPos pos, BlockState state, boolean moving,
                                    CallbackInfoReturnable<BlockState> result) {
        var old = result.getReturnValue();
        if (old != null && !old.is(state.getBlock())
                && ((LevelChunk)(Object)this).getLevel() instanceof ServerLevel level) {
            DamageSession.replaced(level, pos);
        }
    }
}
