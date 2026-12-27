package io.github.omegau371.trueimpact.mixin;

import net.minecraft.gametest.framework.GameTestServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Dev only. Use a reproducible physics fixture origin when explicitly configured.
 * Above 2^23, single-precision physics loses the half-block offset of a block center.
 */
@Mixin(GameTestServer.class)
abstract class TestOriginMixin {
    @ModifyArg(method = "startTests", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;<init>(III)V"), index = 0, require = 1)
    private int tiTestX(int x) { return Integer.getInteger("tiTestOrigin", x); }

    @ModifyArg(method = "startTests", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;<init>(III)V"), index = 2, require = 1)
    private int tiTestZ(int z) { return Integer.getInteger("tiTestOrigin", z); }
}
