package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.glue.GlueRule;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.stress.BondStrength;
import io.github.omegau371.trueimpact.stress.SubLevelReinforcement;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;


/** Re-read live plots after native splitting. Never recreate a block from a cached snapshot. */
public final class FractureRepair {
    private FractureRepair() {}

    private static final RepairQueue<ServerLevel> pending = new RepairQueue<>();
    private static final Direction[] SIDES = Direction.values();
    private static final int LIMIT = 32768;

    private record Loose(ServerLevel level, UUID id, BlockPos pos, BlockState state, double ratio, DeferredSublevelDamageEvent hit) {}
    private static final Map<UUID, Loose> loose = new LinkedHashMap<>();
    private static final int MAX_MOVES = 8;
    private static final int MAX_PIECE = 32;
    private static int separated;

    public static void clear() { pending.clear(); loose.clear(); separated = 0; SplitMotion.clear(); }

    public static boolean preferPieces() {
        // Reserve at least two moves for unrelated disconnected plots and loose cells.
        return ImpactRuntimeConfig.PREFER_FRACTURE && enabled() && separated < MAX_MOVES - 2;
    }

    /** Direct failures only need a single neighbour check, even under sustained contact. */
    public static ServerSubLevel separateCell(ServerLevel level, ServerSubLevel body, BlockPos pos, BlockState state,
                                              DeferredSublevelDamageEvent hit) {
        return separateCell(level,body,pos,state,hit,hit == null ? GlueRule.WEIGHT : GlueRule.DIRECT,0);
    }

    public static ServerSubLevel separateCell(ServerLevel level, ServerSubLevel body, BlockPos pos, BlockState state,
                                              DeferredSublevelDamageEvent hit, int type, double incidentJ) {
        if (!preferPieces() || GlueStore.protectedAt(level,pos,type,incidentJ) || !eligible(level, body, pos, state)) return null;
        for (var side : SIDES) {
            if (solid(DamageBodies.state(body, pos.relative(side)))) {
                return sever(level, body, List.of(pos), hit);
            }
        }
        return null;
    }

    private static boolean eligible(ServerLevel level, ServerSubLevel body, BlockPos pos, BlockState state) {
        // Separating only half of a door can break its other half and duplicate drops.
        if (!solid(state) || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || DamageBodies.state(body, pos) != state || state.getCollisionShape(level, pos).isEmpty()) return false;
        float hardness = state.getDestroySpeed(level, pos);
        if (!Float.isFinite(hardness) || hardness < 0) return false;
        var material = MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        return material != MaterialThresholdProfile.MaterialClass.BRITTLE
            && material != MaterialThresholdProfile.MaterialClass.SOFT_SOIL;
    }

    /** Only already overloaded cells may leave the parent. Sable moves the live blocks,
     * so the normal break pass skips them without paying drops or break work a second time. */
    public static int separate(ServerLevel level, ServerSubLevel body, Map<BlockPos, BlockState> failed,
                               DeferredSublevelDamageEvent hit) {
        return separate(level,body,failed,hit,Map.of());
    }

    public static int separate(ServerLevel level, ServerSubLevel body, Map<BlockPos, BlockState> failed,
                               DeferredSublevelDamageEvent hit, Map<BlockPos,Double> incident) {
        // This is the damage commit, before the next native connectivity pass.
        // Like ordinary breaks it queues removals even while Sable fills a new plot.
        // Connectivity repair below must still wait for the native split to settle.
        if (!preferPieces() || failed.isEmpty() || body.isRemoved()) return 0;
        var remaining = new HashSet<BlockPos>();
        for (var entry : failed.entrySet()) {
            var pos = entry.getKey();
            if (eligible(level, body, pos, entry.getValue())
                    && !GlueStore.protectedAt(level,pos,GlueRule.SHOCK,incident.getOrDefault(pos,0.0))) remaining.add(pos);
        }

        // Six faces only. Keep continuous members together and cut at changes of material.
        var pieces = new ArrayList<List<BlockPos>>();
        for (BlockPos p : failed.keySet()) {
            if (!remaining.remove(p)) continue;
            var block = failed.get(p).getBlock();
            var group = new ArrayList<BlockPos>();
            group.add(p);
            for (int i = 0; i < group.size() && group.size() < MAX_PIECE; i++) {
                for (Direction side : SIDES) {
                    BlockPos next = group.get(i).relative(side);
                    if (remaining.contains(next) && failed.get(next).is(block)) {
                        remaining.remove(next);
                        group.add(next);
                        if (group.size() == MAX_PIECE) break;
                    }
                }
            }
            pieces.add(group);
        }
        pieces.sort(Comparator.comparingInt(List<BlockPos>::size).reversed());
        int moved = 0;
        for (var group : pieces) {
            if (!preferPieces() || body.isRemoved()) break;
            boolean linked = false, unchanged = true;
            for (var pos : group) {
                if (DamageBodies.state(body,pos) != failed.get(pos)
                        || GlueStore.protectedAt(level,pos,GlueRule.SHOCK,incident.getOrDefault(pos,0.0))) { unchanged = false; break; }
                if (linked) continue;
                for (var side : SIDES) {
                    var other = pos.relative(side);
                    if (!group.contains(other) && solid(DamageBodies.state(body,other))) { linked = true; break; }
                }
            }
            // Do not reassemble a lone block or move the whole body into a new plot.
            if (!linked || !unchanged) continue;
            if (sever(level, body, group, hit) != null) moved += group.size();
        }
        return moved;
    }

    private static ServerSubLevel sever(ServerLevel level, ServerSubLevel body, List<BlockPos> group,
                                         DeferredSublevelDamageEvent hit) {
        BlockPos center = body.getPlot().getCenterBlock();
        int id = body.getRuntimeId();
        SplitMotion.remember(level, body, hit);
        var child = move(level, body, group);
        if (child == null) return null;
        separated++;
        String dimension = level.dimension().location().toString();
        for (var pos : group) {
            BlockPos local = pos.subtract(center);
            SublevelDamageAccumulator.resetChangedCover(dimension, id, local.getX(), local.getY(), local.getZ(),
                null, breaker -> level.destroyBlockProgress(breaker, pos, -1));
        }
        changed(level, body);
        return child;
    }

    public static void consider(ServerLevel level, ServerSubLevel body, BlockPos pos, BlockState state, double ratio, DeferredSublevelDamageEvent hit) {
        if (!enabled() || !(ratio > 0.25 && ratio < 1) || !solid(state) || state.hasBlockEntity()
            || !state.getFluidState().isEmpty() || state.getDestroySpeed(level,pos) < 0
            || state.getCollisionShape(level,pos).isEmpty() || loose.size() >= 256
            || GlueStore.protectedAt(level,pos,GlueRule.DETACH,0)) return;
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

    // In Sable 2.0.7 a finished scan can stay in CLEARING indefinitely. The
    // phase name alone cannot tell whether native splitting still owns a move.
    private static final List<Field> HEAT_WORK = heatWorkFields();

    private static List<Field> heatWorkFields() {
        var fields = new ArrayList<Field>(4);
        try {
            var manager = dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager.class;
            for (String name : List.of("removed", "newStarts", "floodfill", "subLevelSplits")) {
                Field field = manager.getDeclaredField(name);
                field.setAccessible(true);
                fields.add(field);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            // Keep the normal delayed live-plot check on an unknown Sable layout.
            TrueImpactMod.LOGGER.warn("Cannot inspect Sable split queues, using delayed connectivity checks", ex);
            return List.of();
        }
        return List.copyOf(fields);
    }

    private static boolean isHeatMapBusy(ServerSubLevel body) {
        var manager = body.getHeatMapManager();
        if (manager == null) return false;
        try {
            for (Field field : HEAT_WORK) {
                Object work = field.get(manager);
                if (work instanceof Collection<?> queue && !queue.isEmpty()) return true;
                if (work instanceof Map<?, ?> splits && !splits.isEmpty()) return true;
            }
        } catch (IllegalAccessException ignored) {
            return false;
        }
        return false;
    }

    private static boolean detach(Loose hit) {
        var level = hit.level;
        if (GlueStore.protectedAt(level, hit.pos, GlueRule.DETACH, 0)) return false;
        var body = DamageBodies.byId(level,hit.id);
        if (body == null || isHeatMapBusy(body) || DamageBodies.state(body,hit.pos) != hit.state) return false;
        var material = DisguisedMaterialResolver.resolve(level,hit.pos,hit.state).getBlock();
        var glue = SubLevelReinforcement.of(body);
        var center = body.getPlot().getCenterBlock();
        double addedResistance = 0;
        int faces = 0, matching = 0, mask = 0;
        for (Direction side : SIDES) {
            BlockPos pos = hit.pos.relative(side);
            var neighbor = DamageBodies.state(body,pos);
            if (!solid(neighbor)) continue;
            if (++faces > 2) return false;
            mask |= 1 << side.ordinal();
            var other = DisguisedMaterialResolver.resolve(level,pos,neighbor);
            if (other.is(material)) matching++;
            if (glue != null) {
                int direction = 2*side.getAxis().ordinal() + (side.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? 1 : 0);
                addedResistance += glue.impact(hit.pos.getX()-center.getX(),hit.pos.getY()-center.getY(),
                    hit.pos.getZ()-center.getZ(),direction,
                    MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(material).toString()),
                    MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(other.getBlock()).toString())) - 1;
            }
        }
        double chance = BondStrength.chance(hit.ratio,faces,matching,opposed(mask),(mask & 1) != 0,addedResistance);
        if (chance <= 0 || level.random.nextDouble() >= chance) return false;
        SplitMotion.remember(level,body,hit.hit);
        if (move(level,body,List.of(hit.pos)) == null) return false;
        changed(level,body);
        return true;
    }

    public static void changed(ServerLevel level, ServerSubLevel body) {
        if (!enabled() || body.isRemoved()) return;
        UUID id = DamageBodies.id(body);
        // Give Sable's native SubLevelHeatMapManager time to finish its own splits before repairing.
        pending.changed(id, level, level.getGameTime());
    }

    private static boolean enabled() {
        return ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING
            && ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE;
    }

    public static void tick() {
        int moves = MAX_MOVES - separated;
        separated = 0;
        if (pending.isEmpty() && loose.isEmpty()) return;
        if (!enabled()) { clear(); return; }
        int scans = 0;
        if (!loose.isEmpty()) {
            var attempts = List.copyOf(loose.values());
            loose.clear();
            for (Loose hit : attempts) if (detach(hit) && --moves == 0) return;
        }
        for (var job : pending.snapshot()) {
            ServerLevel level = job.level();
            if (!pending.take(job,level.getGameTime())) continue;
            ServerSubLevel body = DamageBodies.byId(level,job.id());
            if (body == null) continue;
            if (isHeatMapBusy(body)) {
                pending.busy(job,level.getGameTime());
                continue;
            }
            moves -= repair(level, body, moves);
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
            if (move(level,body,groups.get(i)) != null) moved++;
        }
        return moved;
    }

    private static ServerSubLevel move(ServerLevel level, ServerSubLevel body, List<BlockPos> group) {
        if (body.isRemoved()) return null;
        for (var pos : group) if (!solid(DamageBodies.state(body,pos))) return null;
        try {
            // Sable records the child's pose in the parent plot during assembly.
            // The client applies the parent's world transform to that pose during interpolation.
            return SubLevelAssemblyHelper.assembleBlocks(level, group.getFirst(), group, BoundingBox3i.from(group));
        } catch (RuntimeException ex) {
            TrueImpactMod.LOGGER.warn("Unable to separate {} blocks from {}", group.size(), DamageBodies.id(body), ex);
            return null;
        }
    }
}
