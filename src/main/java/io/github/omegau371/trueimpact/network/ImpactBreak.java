package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.glue.GlueRule;

import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Keep vanilla removal, neighbour updates, fluids and game events. Only replace this
 * invocation's combined vanilla sound + unbudgeted 2001 debris with a bounded effect. */
public final class ImpactBreak {
    private ImpactBreak() {}
    private static final ThreadLocal<Target> active = new ThreadLocal<>();

    /** Only the primary break replaces event 2001. Observe wall torches before vanilla removes them. */
    public static boolean onBreakEvent(ServerLevel level, BlockPos pos, int data) {
        var target = active.get();
        if (target == null || target.level != level) return false;
        if (target.pos.equals(pos)) return true;
        target.captureWallTorch(pos, data);
        return false;
    }

    private static boolean bareFire(BlockState state) {
        return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE);
    }

    /** One synchronous removal can dislodge a flame above and up to four wall torches. */
    private static final class Target {
        final ServerLevel level;
        final BlockPos pos;
        final UnaryOperator<Vec3> toWorld;
        SupportedFlame flames;

        Target(ServerLevel level, BlockPos support, UnaryOperator<Vec3> toWorld) {
            this.level = level;
            this.pos = support.immutable();
            this.toWorld = toWorld;
            if (toWorld == null) return;
            // Bare fire has no 2001 event. Check only the cell above in the support's own chunk.
            var above = pos.above();
            var state = level.getBlockState(above);
            if (bareFire(state) || state.is(Blocks.TORCH) || state.is(Blocks.SOUL_TORCH)) {
                flames = new SupportedFlame(above, state, toWorld.apply(new Vec3(0, 1, 0)), null);
            }
        }

        void captureWallTorch(BlockPos torch, int data) {
            if (toWorld == null || pos.getY() != torch.getY() || pos.distManhattan(torch) != 1) return;
            var state = Block.stateById(data);
            if (!state.is(Blocks.WALL_TORCH) && !state.is(Blocks.SOUL_WALL_TORCH)) return;
            var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (!pos.relative(facing).equals(torch)) return;
            for (var f = flames; f != null; f = f.next) if (f.pos.equals(torch)) return;
            if (!level.isLoaded(torch) || level.getBlockState(torch) != state) return;
            var offset = toWorld.apply(Vec3.atLowerCornerOf(facing.getNormal()));
            flames = new SupportedFlame(torch.immutable(), state, offset, flames);
        }
    }

    private record SupportedFlame(BlockPos pos, BlockState state, Vec3 offset, SupportedFlame next) {
        void emitIfGone(ServerLevel level, Vec3 center, RigidMotion motion, double energy, FragmentPose pose) {
            // Ordinary fire can keep burning on a flammable neighbour.
            if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) return;
            // The support already carries the impact. Cap the extra visual at an instant-break block's work.
            double intensity = Math.min(energy, BlockHardnessProfile.breakThresholdJ(0, 0));
            ImpactFeedback.offer(level, state, center.add(offset), motion, offset.x, offset.y, offset.z,
                intensity, ImpactBurst.BREAK, MachineEffect.NONE, pose == FragmentPose.IDENTITY
                    ? pose : new FragmentPose(null, pose.right(), pose.up()));
        }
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
        return destroy(level, absolute, material, visible, motion, nx, ny, nz, energy, flags,
                GlueRule.DIRECT, energy, toWorld);
    }

    /** Particle work can be a failure cost or visual average. Keep the actual local impulse separate. */
    public static boolean destroy(ServerLevel level, BlockPos absolute, BlockState material, Vec3 visible,
                                  RigidMotion motion, double nx, double ny, double nz, double energy, int flags,
                                  int type, double incidentJ, UnaryOperator<Vec3> toWorld) {
        return destroy(level, absolute, material, visible, motion, nx, ny, nz, energy, flags, type, incidentJ, toWorld, false);
    }

    /** A Sable fragile break has its own vanilla loot. It shares the ordinary feedback budget. */
    public static boolean fragile(ServerLevel level, BlockPos absolute, BlockState state, Vec3 center,
                                  RigidMotion motion, Vec3 normal, double energy, UnaryOperator<Vec3> toWorld) {
        return destroy(level, absolute, state, center, motion, normal.x, normal.y, normal.z, energy,
                energy >= 50 ? ImpactBurst.FAST_IMPACT : 0, GlueRule.DIRECT, energy, toWorld, true);
    }

    private static boolean destroy(ServerLevel level, BlockPos absolute, BlockState material, Vec3 visible,
                                   RigidMotion motion, double nx, double ny, double nz, double energy, int flags,
                                   int type, double incidentJ, UnaryOperator<Vec3> toWorld, boolean drops) {
        if (GlueStore.protectedAt(level, absolute, type, incidentJ)) return false;
        var old = active.get();
        var machine = MachineEffect.NONE;
        var pose = FragmentPose.IDENTITY;
        boolean feedback = ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK && !level.players().isEmpty();
        if (feedback) {
            pose = FragmentPose.capture(level.getBlockState(absolute), material, toWorld);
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
            if (motion != null && material.is(Blocks.REDSTONE_WIRE)) {
                direction = new Vec3(0, 1, 0);
            }
            machine = machine.withDevice(data.bits(), direction == Vec3.ZERO ? direction : toWorld.apply(direction));
        }
        var sound = material.getSoundType(level, absolute, null);
        flags = (flags & ~ImpactBurst.ROPE) | (hasRope(level, absolute, material) ? ImpactBurst.ROPE : 0);
        // A one-event budget belongs to the primary break.
        var target = new Target(level, absolute, feedback && ImpactRuntimeConfig.FEEDBACK_BUDGET_PER_TICK > 1 ? toWorld : null);
        active.set(target);
        try {
            if (!level.destroyBlock(absolute, drops, null, 512)) return false;
        } finally {
            if (old == null) active.remove();
            else active.set(old);
        }
        if (!bareFire(material) && ImpactFeedback.allowSound(level, visible)) {
            level.playSound(null, visible.x, visible.y, visible.z, sound.getBreakSound(),
                SoundSource.BLOCKS, (sound.getVolume()+1)/2, sound.getPitch()*.8f);
        }
        ImpactFeedback.offer(level, material, visible, motion, nx, ny, nz, energy, flags | ImpactBurst.BREAK, machine, pose);
        for (var f = target.flames; f != null; f = f.next) f.emitIfGone(level, visible, motion, energy, pose);
        return true;
    }
}
