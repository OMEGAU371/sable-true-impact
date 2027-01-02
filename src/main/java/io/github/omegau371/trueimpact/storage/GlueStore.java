package io.github.omegau371.trueimpact.storage;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.glue.GlueContact;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Vector3d;

/** Server-thread glue data. Only level loading and vanilla world saves touch the disk. */
public final class GlueStore {
    private static final Map<ServerLevel, Data> LEVELS = new WeakHashMap<>();
    private static final Direction[] POSITIVE = {Direction.EAST, Direction.UP, Direction.SOUTH};
    private static final Direction[] FACES = Direction.values();
    private static boolean sable;

    private GlueStore() {}
    public record Seam(BlockPos pos, Direction face, int kind, GlueRule rule) {
        public Seam(BlockPos pos, Direction face, int kind) {
            this(pos, face, kind, GlueRule.DEFAULT);
        }
    }

    public static void install() {
        sable = DistInfo.isSableLoaded();
        NeoForge.EVENT_BUS.addListener(GlueStore::load);
    }

    private static void load(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var dimension = level.dimension().location().toString();
        var factory = new SavedData.Factory<>(() -> new Data(dimension),
                (tag, registries) -> new Data(dimension).read(tag));
        LEVELS.put(level, level.getDataStorage().computeIfAbsent(factory, "true_impact_glue"));
    }

    private static Data data(ServerLevel level) {
        return level.getServer().isSameThread() ? LEVELS.get(level) : null;
    }

    public static boolean any(ServerLevel level) {
        var data = data(level);
        return data != null && !data.index.bodies().isEmpty();
    }

    public static boolean any(ServerSubLevel body) {
        var data = data(body.getLevel());
        return data != null && data.index.bodies().contains(DamageBodies.id(body));
    }

    public static boolean anyCreative(ServerSubLevel body) {
        var data = data(body.getLevel());
        return data != null && data.index.anyCreative(DamageBodies.id(body));
    }

    public static boolean anyCreative(ServerLevel level) {
        var data = data(level);
        return data != null && data.index.anyCreative();
    }

    public static int getLocal(ServerSubLevel body, int x, int y, int z, int axis) {
        var data = data(body.getLevel());
        return data == null ? 0 : data.index.get(DamageBodies.id(body), x, y, z, axis);
    }

    static void destroyBody(ServerSubLevel body) {
        var data = data(body.getLevel());
        if (data != null && data.index.destroy(DamageBodies.id(body))) data.setDirty();
    }

    private static CellAddress lower(CellAddress at, Direction face) {
        return GlueIndex.lower(at, face.getAxis().ordinal(), face.getAxisDirection() == Direction.AxisDirection.POSITIVE);
    }

    private static int kindAt(GlueIndex index, CellAddress at, Direction face) {
        int x = at.x() + Math.min(0, face.getStepX());
        int y = at.y() + Math.min(0, face.getStepY());
        int z = at.z() + Math.min(0, face.getStepZ());
        return index.get(at.section().body(), x, y, z, face.getAxis().ordinal());
    }

    public static int get(ServerLevel level, BlockPos pos, Direction face) {
        var data = data(level);
        if (data == null || data.index.bodies().isEmpty()) return 0;
        var at = data.address(level, pos);
        return kindAt(data.index, at, face);
    }

    public static GlueRule rule(ServerLevel level, BlockPos pos, Direction face) {
        var data = data(level);
        if (data == null || !data.index.anyCreative()) return GlueRule.DEFAULT;
        return data.index.rule(lower(data.address(level, pos), face), face.getAxis().ordinal());
    }

    /** Interaction code has validated both endpoints, contact, permissions and cost. */
    public static boolean set(ServerLevel level, BlockPos pos, Direction face, int kind) {
        return set(level, pos, face, kind, GlueRule.DEFAULT);
    }

    public static boolean set(ServerLevel level, BlockPos pos, Direction face, int kind, GlueRule rule) {
        var data = data(level);
        return data != null && data.change(lower(data.address(level, pos), face), face.getAxis().ordinal(), kind, rule);
    }

    /** A caller with no damage context may assume only unconditional protection. */
    public static boolean protectedAt(ServerLevel level, BlockPos pos) {
        return matches(level, pos, 0, 0, true);
    }

    public static boolean protectedLocal(ServerSubLevel body, int x, int y, int z, int type, double energy) {
        var level = body.getLevel();
        var data = data(level);
        return data != null && data.index.protectedAt(DamageBodies.id(body), x, y, z, type, energy)
                && protectedAt(level, DamageBodies.plotPos(body, x, y, z), type, energy);
    }

    public static boolean protectedAt(ServerLevel level, BlockPos pos, int type, double energy) {
        return type != 0 && matches(level, pos, type, energy, true);
    }

    /** Diagram inspection must leave even a stale coating untouched. */
    public static boolean inspectWeightProtection(ServerLevel level, BlockPos pos) {
        return matches(level, pos, GlueRule.WEIGHT, 0, false);
    }

    private static boolean matches(ServerLevel level, BlockPos pos, int type, double energy, boolean cleanStale) {
        var data = data(level);
        if (data == null || !data.index.anyCreative()) return false;
        var at = data.address(level, pos);
        if (!data.index.anyCreative(at.section().body())) return false;
        for (var face : FACES) {
            if (kindAt(data.index, at, face) != 3) continue;
            var low = lower(at, face);
            int axis = face.getAxis().ordinal();
            var rule = data.index.rule(low, axis);
            if (type == 0 ? !rule.equals(GlueRule.DEFAULT) : !rule.protects(type, energy)) continue;
            if (!separated(level, pos, face)) return true;
            if (cleanStale) data.change(low, axis, 0, GlueRule.DEFAULT);
        }
        return false;
    }

    private static boolean separated(ServerLevel level, BlockPos pos, Direction face) {
        return GlueContact.loaded(level, pos) && GlueContact.loaded(level, pos.relative(face))
                && !GlueContact.touches(level, pos, face);
    }

    /** Remove both incoming and outgoing seams immediately, including same-tick break and replace. */
    public static void changed(ServerLevel level, BlockPos pos, boolean replaced) {
        var data = data(level);
        if (data == null || data.index.bodies().isEmpty()) return;
        var at = data.address(level, pos);
        if (!data.index.bodies().contains(at.section().body())) return;
        for (var face : FACES) {
            if (kindAt(data.index, at, face) != 0 && (replaced || separated(level, pos, face))) {
                data.change(lower(at, face), face.getAxis().ordinal(), 0, GlueRule.DEFAULT);
            }
        }
    }

    /** Snapshot before Sable clears the source blocks. One-ended seams are cut by changed(). */
    public static List<Seam> capture(ServerLevel source, Iterable<BlockPos> blocks) {
        var data = data(source);
        if (data == null || data.index.bodies().isEmpty()) return List.of();
        var moved = new LongOpenHashSet();
        for (var pos : blocks) moved.add(pos.asLong());
        var seams = new ArrayList<Seam>();
        for (var pos : blocks) {
            var lower = data.address(source, pos);
            for (int axis = 0; axis < 3; axis++) {
                int kind = data.index.get(lower, axis);
                if (kind == 0) continue;
                var face = POSITIVE[axis];
                if (moved.contains(pos.relative(face).asLong()) && GlueContact.touches(source, pos, face)) {
                    seams.add(new Seam(pos.immutable(), face, kind, data.index.rule(lower, axis)));
                }
            }
        }
        return seams;
    }

    public static void restore(ServerLevel target, List<Seam> captured, UnaryOperator<BlockPos> transform) {
        for (var seam : captured) {
            var a = transform.apply(seam.pos());
            var b = transform.apply(seam.pos().relative(seam.face()));
            // Direction.fromDelta also accepts larger collinear offsets.
            if (a.distManhattan(b) != 1) continue;
            var face = Direction.fromDelta(b.getX() - a.getX(), b.getY() - a.getY(), b.getZ() - a.getZ());
            if (face != null && GlueContact.touches(target, a, face)) set(target, a, face, seam.kind(), seam.rule());
        }
    }

    private record Hit(Seam seam, double distance) {}

    public static List<Seam> nearby(ServerLevel level, Vec3 worldCenter, double radius, int limit) {
        var data = data(level);
        if (data == null || data.index.bodies().isEmpty() || limit <= 0 || radius < 0 || !Double.isFinite(radius)) {
            return List.of();
        }
        var order = Comparator.comparingDouble(Hit::distance);
        var hits = new PriorityQueue<>(order.reversed());
        for (UUID id : data.index.bodies()) {
            BlockPos origin;
            Vec3 center;
            if (id == null) {
                origin = BlockPos.ZERO;
                center = worldCenter;
            } else {
                if (!sable) continue;
                var body = DamageBodies.byId(level, id);
                if (body == null) continue;
                origin = body.getPlot().getCenterBlock();
                var p = body.logicalPose().transformPositionInverse(new Vector3d(worldCenter.x, worldCenter.y, worldCenter.z));
                center = new Vec3(p.x - origin.getX(), p.y - origin.getY(), p.z - origin.getZ());
            }
            data.index.nearby(id, center.x, center.y, center.z, radius, (x, y, z, axis, kind, distance) -> {
                if (hits.size() >= limit && distance >= hits.peek().distance()) return;
                var pos = origin.offset(x, y, z);
                var face = POSITIVE[axis];
                if (!GlueContact.touches(level, pos, face)) return;
                if (hits.size() >= limit) hits.poll();
                var rule = kind == 3 ? data.index.rule(CellAddress.at(data.dimension, id, x, y, z), axis) : GlueRule.DEFAULT;
                hits.add(new Hit(new Seam(pos, face, kind, rule), distance));
            });
        }
        return hits.stream().sorted(order).map(Hit::seam).toList();
    }

    private static final class Data extends SavedData {
        final String dimension;
        final GlueIndex index;

        Data(String dimension) {
            this.dimension = dimension;
            index = new GlueIndex(dimension);
        }

        CellAddress address(ServerLevel level, BlockPos pos) {
            if (sable) {
                var body = DamageBodies.containing(level, pos);
                if (body != null) {
                    var local = DamageBodies.localPos(body, pos);
                    return CellAddress.at(dimension, DamageBodies.id(body), local.getX(), local.getY(), local.getZ());
                }
            }
            return CellAddress.at(dimension, null, pos.getX(), pos.getY(), pos.getZ());
        }

        boolean change(CellAddress lower, int axis, int kind, GlueRule rule) {
            if (!index.set(lower, axis, kind, rule)) return false;
            setDirty();
            return true;
        }

        Data read(CompoundTag tag) {
            var sections = tag.getList("Sections", Tag.TAG_COMPOUND);
            for (int i = 0; i < sections.size(); i++) {
                var section = sections.getCompound(i);
                if (section.contains("Body") && !section.hasUUID("Body")) continue;
                UUID body = section.hasUUID("Body") ? section.getUUID("Body") : null;
                index.restore(body, section.getInt("X"), section.getInt("Y"), section.getInt("Z"),
                        section.getIntArray("Faces"), section.getLongArray("Rules"));
            }
            return this;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var sections = new ListTag();
            index.save((key, faces, rules) -> {
                var section = new CompoundTag();
                if (key.body() != null) section.putUUID("Body", key.body());
                section.putInt("X", key.x());
                section.putInt("Y", key.y());
                section.putInt("Z", key.z());
                section.putIntArray("Faces", faces);
                if (rules.length != 0) section.putLongArray("Rules", rules);
                sections.add(section);
            });
            tag.put("Sections", sections);
            return tag;
        }
    }
}
