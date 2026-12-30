package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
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

    /** Sample the real pulley before removal, including on a Sable plot. Covers cannot supply a rope. */
    public static boolean hasRope(ServerLevel level, BlockPos absolute, BlockState material) {
        if (!material.hasBlockEntity()) return false;
        var id = BuiltInRegistries.BLOCK.getKey(material.getBlock());
        boolean pulley = id.getNamespace().equals("create") && id.getPath().equals("rope_pulley");
        if (!pulley && !(id.getNamespace().equals("simulated") && id.getPath().equals("rope_winch"))) return false;
        if (!level.hasChunkAt(absolute) || !level.getBlockState(absolute).is(material.getBlock())) return false;
        try {
            if (pulley) {
                var below = BuiltInRegistries.BLOCK.getKey(level.getBlockState(absolute.below()).getBlock());
                if (RopeEvidence.segment(below.getNamespace(), below.getPath())) return true;
            }
            var entity = level.getBlockEntity(absolute);
            if (entity == null || entity.isRemoved() || !entity.getBlockState().is(material.getBlock())) return false;
            // Create removes the rope blocks during travel. Its update tag consumes a movement
            // sync flag, so read the save tag. Simulated's update tag omits the full strand.
            if (pulley) {
                var tag = entity.saveCustomOnly(level.registryAccess());
                return RopeEvidence.extended(tag.getBoolean("Running"), tag.getFloat("Offset"));
            }
            // Both endpoints carry the UUID. Only one owns the strand.
            return entity.getUpdateTag(level.registryAccess()).hasUUID("HasRopeAttached");
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    public static boolean destroy(ServerLevel level, BlockPos absolute, BlockState material, Vec3 visible,
                                  RigidMotion motion, double nx, double ny, double nz, double energy, int flags) {
        return destroy(level, absolute, material, visible, motion, nx, ny, nz, energy, flags, UnaryOperator.identity());
    }

    public static boolean destroy(ServerLevel level, BlockPos absolute, BlockState material, Vec3 visible,
                                  RigidMotion motion, double nx, double ny, double nz, double energy, int flags,
                                  UnaryOperator<Vec3> toWorld) {
        var old = active.get();
        var machine = MachineEffect.NONE;
        if (ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK && !level.players().isEmpty()) {
            var id = BuiltInRegistries.BLOCK.getKey(material.getBlock());
            var data = DeviceBreakState.capture(level, absolute, material, id.getNamespace(), id.getPath());
            if (id.getNamespace().equals("create")) {
                var sample = CreateBreakState.capture(level, absolute, material);
                var belt = CreateBreakState.beltVelocity(level, absolute, material);
                machine = MachineEffect.world(sample, belt, toWorld);
            } else if (data.rotation() != CreateBreakState.EMPTY) {
                machine = MachineEffect.world(data.rotation(), Vec3.ZERO, toWorld);
            }
            var direction = id.getNamespace().equals("minecraft") ? DeviceBreakState.direction(material, id.getPath()) : Vec3.ZERO;
            // A moving dust line lies on the plot floor, which need not be horizontal in the world.
            if (motion != null && material.is(net.minecraft.world.level.block.Blocks.REDSTONE_WIRE)) {
                direction = new Vec3(0, 1, 0);
            }
            machine = machine.withDevice(data.bits(), direction == Vec3.ZERO ? direction : toWorld.apply(direction));
        }
        var sound = material.getSoundType(level, absolute, null);
        flags = (flags & ~ImpactBurst.ROPE) | (hasRope(level, absolute, material) ? ImpactBurst.ROPE : 0);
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
        ImpactFeedback.offer(level, material, visible, motion, nx, ny, nz, energy, flags | ImpactBurst.BREAK, machine);
        return true;
    }
}
