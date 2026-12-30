package io.github.omegau371.trueimpact.mixin;

import io.github.omegau371.trueimpact.network.ImpactBreak;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ImpactBreakMixin {
    @Inject(method = "levelEvent(Lnet/minecraft/world/entity/player/Player;ILnet/minecraft/core/BlockPos;I)V",
            at = @At("HEAD"), cancellable = true)
    private void trueImpact$replaceOwnDebris(Player except, int event, BlockPos pos, int data, CallbackInfo ci) {
        if (event == 2001 && except == null && ImpactBreak.onBreakEvent((ServerLevel)(Object)this, pos, data)) ci.cancel();
    }
}
