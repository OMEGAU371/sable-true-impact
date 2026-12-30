package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.physics.RigidMotion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Keep vanilla removal, neighbour updates, fluids and game events. Only replace this
 * invocation's combined vanilla sound + unbudgeted 2001 debris with a bounded effect. */
public final class ImpactBreak {
    private ImpactBreak() {}
    private record Target(ServerLevel level, BlockPos pos) {}
    private static final ThreadLocal<Target> active = new ThreadLocal<>();

    public static boolean replaces(ServerLevel level, BlockPos pos) {
        var target = active.get();
        return target != null && target.level == level && target.pos.equals(pos);
    }

    public static boolean destroy(ServerLevel level, BlockPos absolute, BlockState material, Vec3 visible,
                                  RigidMotion motion, double nx, double ny, double nz, double energy, int flags) {
        var old = active.get();
        var sound = material.getSoundType(level, absolute, null);
        active.set(new Target(level, absolute.immutable()));
        try {
            if (!level.destroyBlock(absolute, false, null, 512)) return false;
        } finally {
            if (old == null) active.remove();
            else active.set(old);
        }
        if (ImpactFeedback.allowSound(level, visible)) {
            level.playSound(null, visible.x, visible.y, visible.z, sound.getBreakSound(),
                SoundSource.BLOCKS, (sound.getVolume()+1)/2, sound.getPitch()*.8f);
        }
        ImpactFeedback.offer(level, material, visible, motion, nx, ny, nz, energy, flags | ImpactBurst.BREAK);
        return true;
    }
}
