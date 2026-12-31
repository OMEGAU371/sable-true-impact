package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.stress.BondStrength;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.LiquidBlock;


/** Re-read live plots after native splitting. Never recreate a block from a cached snapshot. */
public final class FractureRepair {
    private FractureRepair() {}
    private record Job(ServerLevel level, UUID id, long due) {}
    private static final Map<UUID, Job> pending = new LinkedHashMap<>();
    private static final Direction[] SIDES = Direction.values();
    private static final int LIMIT = 32768;

    private record Loose(ServerLevel level, UUID id, BlockPos pos, BlockState state, double ratio, DeferredSublevelDamageEvent hit) {}
    private static final Map<UUID, Loose> loose = new LinkedHashMap<>();
    public static void clear() { pending.clear(); loose.clear(); SplitMotion.clear(); }

    public static void consider(ServerLevel level, ServerSubLevel body, BlockPos pos, BlockState state, double ratio, DeferredSublevelDamageEvent hit) {
        if (!enabled() || !(ratio > 0.25 && ratio < 1) || !solid(state) || state.hasBlockEntity()
            || !state.getFluidState().isEmpty() || state.getDestroySpeed(level,pos) < 0
            || state.getCollisionShape(level,pos).isEmpty() || loose.size() >= 256) return;
        // An interior contact must not displace a weaker but exposed candidate.
        int mask = 0;
        for (Direction side : SIDES) {
            if (solid(DamageBodies.state(body,pos.relative(side)))) mask |= 1 << side.ordinal();
            if (Integer.bitCount(mask) > 2) return;
        }
        if (mask == 0 || opposed(mask)) return;
        UUID id = DamageBodies.id(body);
        Loose old = loose.get(id);
        if (old == null || ratio > old.ratio) loose.put(id,new Loose(level,id,pos.immutable(),state,ratio,hit));
    }

    private static boolean opposed(int mask) {
        return mask == 3 || mask == 12 || mask == 48;
    }

    private static final java.lang.reflect.Field HEAT_STATE = resolveHeatState();

    private static java.lang.reflect.Field resolveHeatState() {
        try {
            var f = dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager.class.getDeclaredField("state");
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isHeatMapBusy(ServerSubLevel body) {
        if (HEAT_STATE == null || body == null || body.isRemoved()) return false;
        try {
            Object st = HEAT_STATE.get(body.getHeatMapManager());
            return st != null && st != dev.ryanhcode.sable.sublevel.plot.heat.HeatMapPropagationState.IDLE;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean detach(Loose hit) {
        var level = hit.level;
        var body = DamageBodies.byId(level,hit.id);
        if (body == null || isHeatMapBusy(body) || DamageBodies.state(body,hit.pos) != hit.state) return false;
        var material = DisguisedMaterialResolver.resolve(level,hit.pos,hit.state).getBlock();
        int faces = 0, matching = 0, mask = 0;
        for (Direction side : SIDES) {
            BlockPos pos = hit.pos.relative(side);
            var neighbor = DamageBodies.state(body,pos);
            if (!solid(neighbor)) continue;
            if (++faces > 2) return false;
            mask |= 1 << side.ordinal();
            if (DisguisedMaterialResolver.resolve(level,pos,neighbor).is(material)) matching++;
        }
        double chance = BondStrength.chance(hit.ratio,faces,matching,opposed(mask),(mask & 1) != 0);
        if (chance <= 0 || level.random.nextDouble() >= chance) return false;
        SplitMotion.remember(level,body,hit.hit);
        if (!move(level,body,List.of(hit.pos))) return false;
        changed(level,body);
        return true;
    }

    public static void changed(ServerLevel level, ServerSubLevel body) {
        if (!enabled() || body.isRemoved() || pending.size() >= 512) return;
        UUID id = DamageBodies.id(body);
        // Give Sable's native SubLevelHeatMapManager time to finish its own splits before repairing.
        pending.put(id, new Job(level, id, level.getGameTime() + 8));
    }

    private static boolean enabled() {
        return ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING
            && ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE;
    }

    public static void tick() {
        if (pending.isEmpty() && loose.isEmpty()) return;
        if (!enabled()) { clear(); return; }
        int scans = 0, moves = 8;
        if (!loose.isEmpty()) {
            var attempts = List.copyOf(loose.values());
            loose.clear();
            for (Loose hit : attempts) if (detach(hit) && --moves == 0) return;
        }
        for (Job job : List.copyOf(pending.values())) {
            if (job.due > job.level.getGameTime()) continue;
            pending.remove(job.id);
            ServerSubLevel body = DamageBodies.byId(job.level, job.id);
            if (body == null) continue;
            if (isHeatMapBusy(body)) {
                pending.put(job.id, new Job(job.level, job.id, job.level.getGameTime() + 4));
                continue;
            }
            moves -= repair(job.level, body, moves);
            if (++scans >= 4 || moves == 0) break;
        }
    }

    private static boolean solid(BlockState state) {
        return state != null && !state.isAir() && !(state.getBlock() instanceof LiquidBlock);
    }

    public static int repair(ServerLevel level, ServerSubLevel body, int budget) {
        if (body.isRemoved() || budget <= 0) return 0;
        var box = body.getPlot().getBoundingBox();
        long volume = 1;
        for (long side : new long[]{1L+box.maxX()-box.minX(),1L+box.maxY()-box.minY(),1L+box.maxZ()-box.minZ()}) {
            if (side <= 0 || side > LIMIT / volume) return 0;
            volume *= side;
        }
        Set<BlockPos> remaining = new LinkedHashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ())) {
            BlockState state = DamageBodies.state(body,p);
            if (state == null) return 0;
            if (solid(state)) remaining.add(p.immutable());
        }
        List<List<BlockPos>> groups = new ArrayList<>();
        for (BlockPos start : List.copyOf(remaining)) {
            if (!remaining.remove(start)) continue;
            List<BlockPos> group = new ArrayList<>();
            group.add(start);
            for (int i=0; i<group.size(); i++) {
                for (Direction side : SIDES) {
                    BlockPos next = group.get(i).relative(side);
                    if (remaining.remove(next)) group.add(next);
                }
            }
            groups.add(group);
        }
        groups.sort(Comparator.comparingInt(List<BlockPos>::size).reversed());
        int moved = 0;
        for (int i=1; i<groups.size() && !body.isRemoved(); i++) {
            if (moved >= budget) { changed(level,body); break; }
            if (move(level,body,groups.get(i))) moved++;
        }
        return moved;
    }

    private static boolean move(ServerLevel level, ServerSubLevel body, List<BlockPos> group) {
        if (body.isRemoved()) return false;
        for (var pos : group) if (!solid(DamageBodies.state(body,pos))) return false;
        try {
            var child = SubLevelAssemblyHelper.assembleBlocks(level,group.getFirst(),group,BoundingBox3i.from(group));
            if (child == null) return false;
            child.setSplitFrom(body,body.lastNetworkedPose());
            return true;
        } catch (RuntimeException ex) {
            TrueImpactMod.LOGGER.warn("Unable to separate {} blocks from {}", group.size(), DamageBodies.id(body), ex);
            return false;
        }
    }
}
