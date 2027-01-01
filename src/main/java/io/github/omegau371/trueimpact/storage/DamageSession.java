package io.github.omegau371.trueimpact.storage;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.*;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import java.util.*;
import java.util.concurrent.CompletionException;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Owns one world's main-thread damage tables and their binding to currently loaded plots. */
public final class DamageSession implements DamageChanges {
    private static DamageSession current;
    private final MinecraftServer server;
    private final DamageStore store;
    private final DamageLedger ledger;
    private final CrackSync sync = new CrackSync();
    private final Map<String, ServerLevel> levels = new HashMap<>();
    private final Map<SectionKey, Integer> active = new HashMap<>();
    private final Map<CellAddress, Load> loads = new HashMap<>();
    private final Set<CellAddress> replaced = new HashSet<>();
    private final Set<UUID> added = new HashSet<>();
    private final Set<SectionKey> check = new LinkedHashSet<>();
    private final boolean sable = DistInfo.isSableLoaded();
    private boolean failed;
    private final LinkedHashSet<SectionKey> maintenance = new LinkedHashSet<>();

    private record Load(SublevelDamageAccumulator.AccKey key, double ratio) {}
    public record Stats(int sections, int loaded, int records, int dirty, int pending, int peakPending,
                        long packets, int failures) {}

    public static Stats stats() {
        var s = current;
        if (s == null) return new Stats(0, 0, 0, 0, 0, 0, 0, 0);
        int count = 0;
        for (var key : s.active.keySet()) count += s.ledger.cells(key).size();
        return new Stats(s.ledger.sections().size(), s.active.size(), count, s.ledger.dirtyCount(),
                s.store.pending(), s.store.peakPending(), s.sync.packets(), s.ledger.failures() + (s.failed ? 1 : 0));
    }

    private DamageSession(MinecraftServer server) {
        this.server = server;
        for (var level : server.getAllLevels()) levels.put(dim(level), level);
        store = new DamageStore(server.getWorldPath(LevelResource.ROOT).resolve("data/true_impact"));
        ledger = new DamageLedger(store);
    }

    public static void install() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(DamageSession::start);
        bus.addListener(DamageSession::stop);
        bus.addListener(DamageSession::save);
        bus.addListener(DamageSession::chunkLoad);
        bus.addListener(DamageSession::chunkUnload);
        if (DistInfo.isSableLoaded()) DamageBodies.install();
    }

    private static void start(ServerStartedEvent event) {
        current = new DamageSession(event.getServer());
        DamageChanges.Hook.listener = current;
    }

    private static void stop(ServerStoppingEvent event) {
        close(event.getServer());
    }

    public static void close(MinecraftServer server) {
        var s = current;
        if (s == null || s.server != server) return;
        DamageChanges.Hook.listener = null;
        current = null;
        s.clearReplacements();
        s.ledger.close();
        TrueImpactMod.LOGGER.info("[TI-STORE] Closed damage store. Queue peak {}, packets {}, unsaved sections {}",
                s.store.peakPending(), s.sync.packets(), s.ledger.dirtyCount());
    }

    private static void save(LevelEvent.Save event) {
        var s = current;
        if (s != null && event.getLevel() instanceof ServerLevel level && level.getServer() == s.server
                && s.server.isSameThread()) s.ledger.requestSave();
    }

    private static void chunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) chunk(level, event.getChunk().getPos(), true);
    }

    private static void chunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) chunk(level, event.getChunk().getPos(), false);
    }

    private static void chunk(ServerLevel level, ChunkPos pos, boolean load) {
        var s = current;
        if (s == null || s.server != level.getServer() || !s.server.isSameThread() || s.ledger.sections().isEmpty()) return;
        String dim = dim(level);
        for (int y = level.getMinSection(); y < level.getMaxSection(); y++) {
            var key = new SectionKey(dim, null, pos.x, y, pos.z);
            if (!s.ledger.known(key)) continue;
            if (load) s.ledger.activate(key);
            else s.unload(key);
        }
    }

    public static void bodyAdded(ServerSubLevel body) {
        var s = current;
        if (s != null && s.server == body.getLevel().getServer()) s.added.add(DamageBodies.id(body));
    }

    public static void bodyRemoved(ServerSubLevel body, boolean destroyed) {
        if (destroyed) GlueStore.destroyBody(body);
        var s = current;
        if (s == null || s.server != body.getLevel().getServer()) return;
        var id = DamageBodies.id(body);
        var dim = dim(body.getLevel());
        s.added.remove(id);
        for (var key : s.ledger.sections()) {
            if (!id.equals(key.body()) || !dim.equals(key.dimension())) continue;
            s.unload(key);
        }
        if (destroyed) s.ledger.destroy(dim, id);
        s.loads.entrySet().removeIf(entry -> {
            var at = entry.getKey();
            if (!id.equals(at.section().body()) || !dim.equals(at.section().dimension())) return false;
            SublevelDamageAccumulator.detach(entry.getValue().key());
            s.sync.update(at, 0, null, 0);
            return true;
        });
        SublevelDamageAccumulator.clearForRuntimeId(dim, body.getRuntimeId());
    }

    private static String dim(ServerLevel level) { return level.dimension().location().toString(); }
    private static int halfLife() { return ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS; }

    private CellAddress address(ServerLevel level, BlockPos pos) {
        if (sable) {
            var body = DamageBodies.containing(level, pos);
            if (body != null) {
                var local = DamageBodies.localPos(body, pos);
                return CellAddress.at(dim(level), DamageBodies.id(body), local.getX(), local.getY(), local.getZ());
            }
        }
        return CellAddress.at(dim(level), null, pos.getX(), pos.getY(), pos.getZ());
    }

    public static void replaced(ServerLevel level, BlockPos pos) {
        var s = current;
        if (s == null || level.getServer() != s.server || !s.server.isSameThread()
                || (s.ledger.ready() && s.ledger.sections().isEmpty() && s.loads.isEmpty())) return;
        var at = s.address(level, pos);
        if (s.ledger.get(at) != null || s.loads.containsKey(at) || s.ledger.reading(at.section())) s.replaced.add(at);
    }

    // Block changes from a Sable assembly must reach this hook before ordinary replacement cleanup.
    public static void moved(ServerLevel source, ServerLevel target, Iterable<BlockPos> blocks,
                             UnaryOperator<BlockPos> transform) {
        var s = current;
        if (s == null || source.getServer() != s.server || target.getServer() != s.server || !s.server.isSameThread()) return;
        if (s.ledger.ready() && s.ledger.sections().isEmpty() && s.loads.isEmpty()) return;
        Map<CellAddress, CellAddress> mapping = new HashMap<>();
        for (var pos : blocks) {
            var from = s.address(source, pos);
            if (s.ledger.get(from) == null && !s.loads.containsKey(from) && !s.ledger.reading(from.section())) continue;
            var to = s.address(target, transform.apply(pos));
            if (from.equals(to)) continue;
            s.replaced.remove(from);
            s.replaced.remove(to);
            s.detach(from);
            s.detach(to);
            mapping.put(from, to);
        }
        s.ledger.move(mapping);
    }

    private void clearReplacements() {
        for (var at : replaced) {
            detach(at);
            ledger.remove(at);
        }
        replaced.clear();
    }

    public static void beforeDamage() {
        if (current != null) current.clearReplacements();
    }

    public static void tick() {
        var s = current;
        if (s == null) return;
        int tick = s.server.getTickCount();
        s.clearReplacements();
        if (!s.failed) {
            if (tick % 600 == 0) s.ledger.requestSave();
            try {
                s.ledger.tick();
                s.restore();
            } catch (CompletionException error) {
                s.failed = true;
                TrueImpactMod.LOGGER.error("[TI-STORE] Cannot read damage, protecting existing saves", error);
            }
        }
        if (tick % 20 == 0) s.expire();
        s.sync.tick(s.server);
    }

    private void restore() {
        if (!added.isEmpty()) {
            for (var key : ledger.sections()) {
                if (key.body() != null && added.contains(key.body())) ledger.activate(key);
            }
            added.clear();
        }
        check.addAll(ledger.takeRestores());
        var it = check.iterator();
        int budget = 64;
        while (it.hasNext() && budget-- > 0) {
            var key = it.next();
            it.remove();
            if (ledger.cells(key).isEmpty()) continue;
            var level = levels.get(key.dimension());
            if (level == null || (key.body() != null && !sable)) {
                ledger.unload(key);
                continue;
            }
            var body = key.body() == null ? null : DamageBodies.byId(level, key.body());
            if (key.body() == null ? level.getChunkSource().getChunkNow(key.x(), key.z()) == null : body == null) {
                unload(key);
                continue;
            }
            int runtime = body == null ? 0 : body.getRuntimeId();
            active.put(key, runtime);
            maintenance.add(key);
            for (var cell : List.copyOf(ledger.cells(key))) {
                var at = new CellAddress(key, cell.offset());
                var pos = body == null ? new BlockPos(at.x(), at.y(), at.z()) : DamageBodies.plotPos(body, at.x(), at.y(), at.z());
                var state = body == null ? level.getBlockState(pos) : DamageBodies.state(body, pos);
                if (state == null) continue;
                double energy = DamageHistory.at(cell, level.getGameTime(), halfLife());
                MaterialClass type = type(cell);
                if (type == null || !matches(level, pos, state, cell) || negligible(energy, cell)) {
                    detach(at);
                    ledger.remove(at);
                    continue;
                }
                if (!ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) continue;
                if (body == null) {
                    BlockDamageAccumulator.restore(worldKey(at, cell), cell.materialId(), type, energy,
                            cell.threshold(), cell.raw(), cell.effective(), level.getGameTime(), cell.hits());
                } else {
                    String identity = cell.blockId().equals(cell.materialId()) ? cell.blockId() : cell.blockId() + "|" + cell.materialId();
                    SublevelDamageAccumulator.restore(bodyKey(at, runtime, type), identity, energy,
                            cell.threshold(), level.getGameTime(), cell.hits());
                }
                display(at, cell);
            }
        }
    }

    private static boolean matches(ServerLevel level, BlockPos pos, BlockState state, DamageCell cell) {
        if (state.isAir() || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(cell.blockId())) return false;
        var material = DisguisedMaterialResolver.resolve(level, pos, state);
        return BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString().equals(cell.materialId());
    }

    private static MaterialClass type(DamageCell cell) {
        try { return MaterialClass.valueOf(cell.materialClass()); }
        catch (IllegalArgumentException invalid) { return null; }
    }

    private static boolean negligible(double energy, DamageCell cell) {
        return energy < cell.threshold() * 1.0e-6;
    }

    private void expire() {
        int remaining = Math.min(32, maintenance.size());
        while (remaining-- > 0) {
            var key = maintenance.removeFirst();
            if (!active.containsKey(key)) continue;
            var level = levels.get(key.dimension());
            if (level == null) continue;
            for (var cell : List.copyOf(ledger.cells(key))) {
                var at = new CellAddress(key, cell.offset());
                if (loads.containsKey(at)) continue;
                if (negligible(DamageHistory.at(cell, level.getGameTime(), halfLife()), cell)) {
                    detach(at);
                    ledger.remove(at);
                }
            }
            if (ledger.cells(key).isEmpty()) active.remove(key);
            else maintenance.add(key);
        }
    }

    private void unload(SectionKey key) {
        for (var cell : ledger.cells(key)) detach(new CellAddress(key, cell.offset()));
        active.remove(key);
        check.remove(key);
        ledger.unload(key);
    }

    private static BlockDamageAccumulator.AccKey worldKey(CellAddress at, DamageCell cell) {
        return new BlockDamageAccumulator.AccKey(at.section().dimension(), at.x(), at.y(), at.z(), cell.blockId());
    }

    private static SublevelDamageAccumulator.AccKey bodyKey(CellAddress at, int runtime, MaterialClass type) {
        return new SublevelDamageAccumulator.AccKey(at.section().dimension(), runtime, at.x(), at.y(), at.z(), type);
    }

    private void detach(CellAddress at) {
        var cell = ledger.get(at);
        var runtime = active.get(at.section());
        if (cell != null && runtime != null) {
            if (at.section().body() == null) {
                var key = worldKey(at, cell);
                BlockDamageAccumulator.detach(key);
                MaterialResponsePlanner.forget(key);
                CrackOverlayTracker.removeEntry(key);
            } else if (type(cell) != null) SublevelDamageAccumulator.detach(bodyKey(at, runtime, type(cell)));
        }
        var load = loads.remove(at);
        if (load != null) SublevelDamageAccumulator.detach(load.key());
        sync.update(at, 0, null, 0);
    }

    private CellAddress address(SublevelDamageAccumulator.AccKey key) {
        var level = levels.get(key.levelKey());
        if (level == null || !sable) return null;
        var body = DamageBodies.get(level, key.runtimeId());
        return body == null ? null : CellAddress.at(key.levelKey(), DamageBodies.id(body), key.localX(), key.localY(), key.localZ());
    }

    private void display(CellAddress at, DamageCell cell) {
        Load load = loads.get(at);
        int breaker = 0;
        if (load != null) breaker = SublevelDamageAccumulator.fakeBreakerIdFor(load.key());
        else if (cell != null && at.section().body() == null) breaker = CrackOverlayTracker.fakeBreakerIdFor(worldKey(at, cell));
        else if (cell != null && active.containsKey(at.section()) && type(cell) != null)
            breaker = SublevelDamageAccumulator.fakeBreakerIdFor(bodyKey(at, active.get(at.section()), type(cell)));
        else cell = null;
        sync.update(at, breaker, cell, load == null ? 0 : load.ratio());
    }

    @Override public void world(BlockDamageAccumulator.Snapshot snap, String materialId) {
        var key = snap.key();
        var at = CellAddress.at(key.levelKey(), null, key.posX(), key.posY(), key.posZ());
        impact(at, 0, new DamageCell(at.offset(), key.victimBlock(), materialId, snap.materialClass().name(),
                snap.accumulatedEffectiveDamageJ(), snap.thresholdJ(), snap.lastUpdatedTick(), snap.hitCount(),
                snap.lastRawImpactJ(), snap.lastEffectiveDamageJ()));
    }

    @Override public void body(SublevelDamageAccumulator.AccKey key, String identity, double energy,
                               double threshold, long tick, int hits, double raw, double effective) {
        var at = address(key);
        if (at == null) return;
        int divider = identity.indexOf('|');
        String block = divider < 0 ? identity : identity.substring(0, divider);
        String material = divider < 0 ? identity : identity.substring(divider + 1);
        impact(at, key.runtimeId(), new DamageCell(at.offset(), block, material, key.materialClass().name(),
                energy, threshold, tick, hits, raw, effective));
    }

    private void impact(CellAddress at, int runtime, DamageCell cell) {
        if (!Double.isFinite(cell.energy()) || !Double.isFinite(cell.threshold()) || cell.threshold() <= 0
                || !Double.isFinite(cell.raw()) || cell.raw() < 0 || cell.energy() <= 0) return;
        replaced.remove(at);
        boolean live = active.put(at.section(), runtime) != null || !ledger.known(at.section());
        maintenance.add(at.section());
        if (!failed) ledger.hit(at.section(), cell, halfLife(), live);
        display(at, cell);
    }

    @Override public void removeWorld(BlockDamageAccumulator.AccKey key) {
        var at = CellAddress.at(key.levelKey(), null, key.posX(), key.posY(), key.posZ());
        var previous = ledger.get(at);
        if (previous != null && !previous.blockId().equals(key.victimBlock())) return;
        ledger.remove(at);
        sync.update(at, 0, null, 0);
    }

    @Override public void removeBody(SublevelDamageAccumulator.AccKey key) {
        var at = address(key);
        if (at == null) return;
        ledger.remove(at);
        loads.remove(at);
        sync.update(at, 0, null, 0);
    }

    @Override public void temporary(SublevelDamageAccumulator.AccKey key, double ratio) {
        var at = address(key);
        if (at == null) return;
        if (ratio > 0) loads.put(at, new Load(key, ratio));
        else loads.remove(at);
        display(at, ledger.get(at));
    }

    @Override public void clear(boolean bodies) {
        for (var key : List.copyOf(active.keySet())) {
            if ((key.body() != null) != bodies) continue;
            for (var cell : ledger.cells(key)) sync.update(new CellAddress(key, cell.offset()), 0, null, 0);
            active.remove(key);
        }
        if (bodies) {
            loads.keySet().forEach(at -> sync.update(at, 0, null, 0));
            loads.clear();
        }
        ledger.clear(bodies);
    }
}
