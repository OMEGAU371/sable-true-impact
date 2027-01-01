package io.github.omegau371.trueimpact.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.omegau371.trueimpact.storage.DamageSession;
import io.github.omegau371.trueimpact.storage.GlueStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Covers commands, explosions and machines as well as player replacements. */
@Mixin(LevelChunk.class)
public abstract class DamageReplacementMixin {
    @ModifyReturnValue(method = "setBlockState", at = @At("RETURN"))
    private BlockState trueImpact$replace(BlockState old, BlockPos pos, BlockState state, boolean moving) {
        if (old != null && old != state && ((LevelChunk)(Object)this).getLevel() instanceof ServerLevel level) {
            boolean replaced = !old.is(state.getBlock());
            GlueStore.changed(level, pos, replaced);
            if (replaced) DamageSession.replaced(level, pos);
        }
        return old;
    }
}
