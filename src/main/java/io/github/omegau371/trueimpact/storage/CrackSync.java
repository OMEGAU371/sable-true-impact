package io.github.omegau371.trueimpact.storage;

import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.DamageState;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Server-thread crack replication. New changes go out this tick. Revisit one tenth
 * of visible candidates each tick for decay, moving bodies and arriving players. */
public final class CrackSync {
    private static final int PERIOD = 10;
    record Crack(int breaker, DamageCell cell, double load) {
        int progress(long now, int halfLife) {
            double ratio = load + (cell == null ? 0 : DamageHistory.at(cell, now, halfLife) / cell.threshold());
            return CrackOverlayTracker.ratioToProgress(DamageState.of(ratio), ratio);
        }
    }
    private record Viewer(ServerPlayer player, ServerLevel level, View<BlockPos> view) {}
    private final Map<CellAddress, Crack> active = new HashMap<>();
    private final List<Set<CellAddress>> wheel = new ArrayList<>(PERIOD);
    private final Set<CellAddress> changed = new LinkedHashSet<>();
    private final Map<ServerGamePacketListenerImpl, Viewer> viewers = new IdentityHashMap<>();
    private long ticks, packets;

    public CrackSync() {
        for (int i = 0; i < PERIOD; i++) wheel.add(new LinkedHashSet<>());
    }

    public long packets() { return packets; }

    public void update(CellAddress at, int breakerId, DamageCell cell, double staticRatio) {
        if (cell == null && staticRatio <= 0 && !active.containsKey(at)) return;
        var next = new Crack(breakerId, cell, staticRatio);
        if (!next.equals(active.put(at, next))) {
            changed.add(at);
            bucket(at).add(at);
        }
    }

    private Set<CellAddress> bucket(CellAddress at) {
        return wheel.get(Math.floorMod(at.hashCode(), PERIOD));
    }

    public void tick(MinecraftServer server) {
        ticks++;
        viewers.entrySet().removeIf(entry -> {
            var listener = entry.getKey();
            var viewer = entry.getValue();
            if (!listener.isAcceptingMessages()) return true;
            // A live connection survives a dimension change or respawn, as can
            // vanilla's client-side breaker map. Clear before showing new IDs.
            if (active.isEmpty() || listener.player != viewer.player || viewer.player.isRemoved()
                    || viewer.level != listener.player.serverLevel()
                    || server.getPlayerList().getPlayer(viewer.player.getUUID()) != viewer.player) {
                viewer.view.clearAll();
                return true;
            }
            return false;
        });
        if (active.isEmpty()) return;
        changed.addAll(wheel.get((int) (ticks % PERIOD)));
        if (changed.isEmpty()) return;
        Map<String, ServerLevel> levels = new HashMap<>();
        for (var level : server.getAllLevels()) levels.put(level.dimension().location().toString(), level);
        for (var at : changed) {
            var crack = active.get(at);
            var level = levels.get(at.section().dimension());
            int stage = level == null ? -1 : crack.progress(level.getGameTime(),
                    ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS);
            if (level != null && !level.players().isEmpty()) broadcast(level, at, crack.breaker, stage);
            if (stage < 0) {
                active.remove(at);
                bucket(at).remove(at);
            }
        }
        changed.clear();
    }

    private void broadcast(ServerLevel level, CellAddress at, int breaker, int stage) {
        Target target = stage < 0 ? null : Target.resolve(level, at);
        for (var player : level.players()) {
            if (player.isRemoved() || player.connection == null || !player.connection.isAcceptingMessages()) continue;
            if (target == null || !target.visibleTo(player)) {
                var viewer = viewers.get(player.connection);
                if (viewer != null) viewer.view.clear(at);
                continue;
            }
            var viewer = viewers.computeIfAbsent(player.connection, listener -> new Viewer(player, level, new View<>((id, pos, value) -> {
                listener.send(new ClientboundBlockDestructionPacket(id, pos, value));
                packets++;
            })));
            viewer.view.show(at, breaker, target.pos, stage, ticks);
        }
    }

    private record Target(BlockPos pos, Vec3 center, Collection<UUID> tracking) {
        static Target resolve(ServerLevel level, CellAddress at) {
            if (at.section().body() == null) {
                var pos = new BlockPos(at.x(), at.y(), at.z());
                return new Target(pos, pos.getCenter(), null);
            }
            if (!DistInfo.isSableLoaded()) return null;
            var body = DamageBodies.byId(level, at.section().body());
            if (body == null) return null;
            var pos = DamageBodies.plotPos(body, at.x(), at.y(), at.z());
            return new Target(pos, DamageBodies.worldCenter(body, pos), body.getTrackingPlayers());
        }

        boolean visibleTo(ServerPlayer player) {
            if (!(player.position().distanceToSqr(center) < 32 * 32)) return false;
            if (tracking != null) return tracking.contains(player.getUUID());
            int x = pos.getX() >> 4, z = pos.getZ() >> 4;
            return player.getChunkTrackingView().contains(x, z)
                    && !player.connection.chunkSender.isPending(ChunkPos.asLong(x, z));
        }
    }

    interface Sender<P> { void send(int breaker, P pos, int stage); }

    static final class View<P> {
        private record Sent<P>(int id, int requested, P pos, int stage, long tick) {}
        private final Sender<P> sender;
        private final Map<CellAddress, Sent<P>> sent = new HashMap<>();
        private final IntOpenHashSet used = new IntOpenHashSet();

        View(Sender<P> sender) { this.sender = sender; }

        void clearAll() {
            for (var old : sent.values()) sender.send(old.id, old.pos, -1);
            sent.clear();
            used.clear();
        }

        void clear(CellAddress at) {
            var old = sent.remove(at);
            if (old == null) return;
            used.remove(old.id);
            sender.send(old.id, old.pos, -1);
        }

        void show(CellAddress at, int breaker, P pos, int stage, long now) {
            var old = sent.get(at);
            if (old != null && (old.requested != breaker || !pos.equals(old.pos))) {
                clear(at);
                old = null;
            }
            // Vanilla expires a crack after 400 ticks. Refresh long-lived loads before that.
            if (old != null && old.stage == stage && now - old.tick < 300) return;
            int id = old == null ? breaker : old.id;
            // Two hash-derived fake breakers can collide. Vanilla tracks exactly one block per ID.
            if (old == null) while (!used.add(id)) id = id == -1 ? Integer.MIN_VALUE : id + 1;
            sender.send(id, pos, stage);
            sent.put(at, new Sent<>(id, breaker, pos, stage, now));
        }
    }
}
