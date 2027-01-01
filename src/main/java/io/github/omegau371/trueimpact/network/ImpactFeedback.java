package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Cosmetic only. Keep the damage queues independent of distance, settings and network support. */
public final class ImpactFeedback {
    private ImpactFeedback() {}
    private static final class Batch {
        final ServerLevel level;
        final ArrayList<ImpactBurst> items;
        final ArrayList<ImpactBurst> detail;
        int seen;

        Batch(ServerLevel level, ServerPlayer viewer, int limit) {
            this.level = level;
            items = new ArrayList<>(limit);
            // A low server feedback budget stays a hard opt-out of the detailed packet.
            detail = limit == BurstPacket.MAX && NetworkRegistry.hasChannel(viewer.connection, CollapsePacket.TYPE.id())
                ? new ArrayList<>() : null;
        }

        void overflow(ServerPlayer viewer, ImpactBurst b) {
            int fastBreak = ImpactBurst.FAST_IMPACT | ImpactBurst.BREAK;
            if (detail == null || b == null || (b.flags() & fastBreak) != fastBreak
                    || viewer.distanceToSqr(b.x(), b.y(), b.z()) > 24 * 24) return;
            // Uniform reservoir over discarded breaks only. This cannot duplicate
            // an anchor, reroll a drop or change the server's gameplay RNG.
            int capacity = CollapsePacket.MAX - BurstPacket.MAX;
            int i = ++seen <= capacity ? seen - 1 : java.util.concurrent.ThreadLocalRandom.current().nextInt(seen);
            if (i < detail.size()) detail.set(i, b);
            else if (i < capacity) detail.add(b);
        }
    }
    private static final Map<ServerPlayer, Batch> pending = new IdentityHashMap<>();

    public static void offer(ServerLevel level, BlockState state, Vec3 point, RigidMotion motion,
                             double nx, double ny, double nz, double energy, int flags) {
        offer(level, state, point, motion, nx, ny, nz, energy, flags, MachineEffect.NONE, FragmentPose.IDENTITY);
    }

    static void offer(ServerLevel level, BlockState state, Vec3 point, RigidMotion motion,
                      double nx, double ny, double nz, double energy, int flags, MachineEffect machine, FragmentPose pose) {
        if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK || state.isAir() || level.players().isEmpty()) return;
        var v = motion == null ? FragmentMotion.STILL : motion.at(point.x, point.y, point.z);
        if (motion != null) flags |= ImpactBurst.MOVING;
        double n = Math.sqrt(nx*nx + ny*ny + nz*nz);
        if (!(n > 0) || !Double.isFinite(n)) { nx = nz = 0; ny = n = 1; }
        var b = new ImpactBurst(state, point.x, point.y, point.z, (float)v.x(), (float)v.y(), (float)v.z(),
            (float)(nx/n), (float)(ny/n), (float)(nz/n), (float)energy, flags, machine, pose);
        if (!b.valid()) return;
        int limit = Math.min(BurstPacket.MAX, ImpactRuntimeConfig.FEEDBACK_BUDGET_PER_TICK);
        if (limit <= 0) return;
        boolean dustOnly = (flags & ImpactBurst.DUST_ONLY) != 0;
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(point) > 48 * 48) continue;
            var batch = pending.get(viewer);
            if (dustOnly && (batch != null && batch.level == level && batch.items.size() >= limit
                    || !NetworkRegistry.hasChannel(viewer.connection, BurstPacket.TYPE.id()))) continue;
            if (batch == null || batch.level != level) {
                batch = new Batch(level, viewer, limit);
                pending.put(viewer, batch);
            }
            var list = batch.items;
            double score = priority(viewer, b);
            int index = 0;
            while (index < list.size() && priority(viewer, list.get(index)) >= score) index++;
            batch.overflow(viewer, FeedbackOrder.insert(list, b, index, limit,
                ImpactBurst::terrainBreak, ImpactBurst::movingBreak, ImpactFeedback::separation));
        }
    }

    private static double separation(ImpactBurst a, ImpactBurst b) {
        double x = a.x() - b.x(), y = a.y() - b.y(), z = a.z() - b.z();
        // Keep a mix of materials at a joint, e.g. glass next to timber.
        return x*x + y*y + z*z + (a.state().getBlock() == b.state().getBlock() ? 0 : 2);
    }

    private static double priority(ServerPlayer player, ImpactBurst b) {
        return FeedbackOrder.priority(b.flags(), b.energy(), player.distanceToSqr(b.x(), b.y(), b.z()));
    }

    public static void flush() {
        try {
            for (var entry : pending.entrySet()) {
                var player = entry.getKey();
                if (player.isRemoved() || player.hasDisconnected() || player.level() != entry.getValue().level) continue;
                if (NetworkRegistry.hasChannel(player.connection, BurstPacket.TYPE.id())) {
                    var batch = new BurstPacket(player.level().dimension().location(), entry.getValue().items);
                    var detail = entry.getValue().detail;
                    if (detail != null && !detail.isEmpty()) {
                        var points = new ArrayList<>(batch.bursts());
                        points.addAll(detail);
                        PacketDistributor.sendToPlayer(player, new CollapsePacket(batch.dimension(), points));
                        continue;
                    }
                    boolean machine = false, device = false, geometry = false;
                    for (var burst : batch.bursts()) {
                        machine |= burst.machine() != MachineEffect.NONE;
                        geometry |= burst.pose() != FragmentPose.IDENTITY;
                        device |= burst.machine().hasDevice();
                    }
                    if (geometry && NetworkRegistry.hasChannel(player.connection, GeometryBurstPacket.TYPE.id())) {
                        PacketDistributor.sendToPlayer(player, new GeometryBurstPacket(batch));
                    } else if (device && NetworkRegistry.hasChannel(player.connection, DeviceBurstPacket.TYPE.id())) {
                        PacketDistributor.sendToPlayer(player, new DeviceBurstPacket(batch));
                    } else if (machine && NetworkRegistry.hasChannel(player.connection, MachineBurstPacket.TYPE.id())) {
                        PacketDistributor.sendToPlayer(player, new MachineBurstPacket(batch));
                    } else {
                        PacketDistributor.sendToPlayer(player, batch);
                    }
                } else {
                    // Older clients have no local budget. Use one small vanilla burst at most.
                    var b = entry.getValue().items.getFirst();
                    if ((b.flags() & ImpactBurst.DUST_ONLY) != 0) continue;
                    player.serverLevel().sendParticles(player, new BlockParticleOption(ParticleTypes.BLOCK, b.state()),
                        false, b.x(), b.y(), b.z(), 3, .1, .1, .1, .02);
                }
            }
        } finally {
            clear();
        }
    }

    // Group adjacent breaks in the same 4-block cell. Never retain a level over a tick boundary.
    private static final Map<ServerLevel, java.util.Set<Long>> sounds = new IdentityHashMap<>();

    static boolean allowSound(ServerLevel level, Vec3 point) {
        if (level.players().isEmpty()) return false;
        var cells = sounds.computeIfAbsent(level, ignored -> new java.util.HashSet<>());
        return cells.size() < 8 && cells.add(net.minecraft.core.BlockPos.containing(point.scale(.25)).asLong());
    }

    public static void clear() { pending.clear(); sounds.clear(); }
}
