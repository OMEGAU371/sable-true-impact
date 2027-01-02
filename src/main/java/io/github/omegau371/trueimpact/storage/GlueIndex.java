package io.github.omegau371.trueimpact.storage;

import io.github.omegau371.trueimpact.glue.GlueRule;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.shorts.Short2ByteMaps;
import it.unimi.dsi.fastutil.shorts.Short2ByteOpenHashMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One dimension, sparse sections per persistent body UUID. The null body is terrain. */
final class GlueIndex {
    private final String dimension;
    private final Map<UUID, Long2ObjectOpenHashMap<Section>> bodies = new HashMap<>();
    private final Object2IntOpenHashMap<UUID> creative = new Object2IntOpenHashMap<>();
    private static final long[] NO_RULES = {};

    /** Most sections have no custom rules, including every pre-settings world. */
    private static final class Section {
        final Short2ByteOpenHashMap kinds = new Short2ByteOpenHashMap();
        Short2ObjectOpenHashMap<GlueRule> rules;

        GlueRule rule(short face) {
            return rules == null ? GlueRule.DEFAULT : rules.getOrDefault(face, GlueRule.DEFAULT);
        }

        void setRule(short face, GlueRule rule) {
            if (!GlueRule.DEFAULT.equals(rule)) {
                if (rules == null) rules = new Short2ObjectOpenHashMap<>();
                rules.put(face, rule);
            } else if (rules != null) {
                rules.remove(face);
                if (rules.isEmpty()) rules = null;
            }
        }

        // Low to high: face (14 bits), mask (5), unlimited flag (1), joules (40).
        // The key is independent of the iteration order of the original Faces array.
        long[] packedRules() {
            if (rules == null) return NO_RULES;
            long[] entries = new long[rules.size()];
            int i = 0;
            for (var entry : rules.short2ObjectEntrySet()) {
                var rule = entry.getValue();
                entries[i++] = entry.getShortKey() | (long) rule.mask() << 14
                        | (rule.unlimited() ? 1L << 19 : 0L) | rule.joules() << 20;
            }
            return entries;
        }

        void restoreRules(long[] entries) {
            for (long entry : entries) {
                short face = (short) (entry & 0x3fff);
                if (kinds.get(face) != 3) continue;
                int mask = (int) (entry >>> 14) & GlueRule.ALL;
                boolean unlimited = (entry & 1L << 19) != 0;
                long joules = entry >>> 20;
                if (!GlueRule.valid(unlimited, joules, mask)) continue;
                setRule(face, new GlueRule(unlimited, joules, mask));
            }
        }
    }

    GlueIndex(String dimension) {
        this.dimension = dimension;
    }

    Set<UUID> bodies() { return bodies.keySet(); }
    boolean anyCreative() { return !creative.isEmpty(); }
    boolean anyCreative(UUID body) { return creative.containsKey(body); }

    boolean destroy(UUID body) {
        if (body == null) return false;
        creative.removeInt(body);
        return bodies.remove(body) != null;
    }

    // Same signed section layout as SectionPos, without loading Minecraft in storage tests.
    private static long pack(int x, int y, int z) {
        return ((long) x << 42) | ((z & 0x3fffffL) << 20) | (y & 0xfffffL);
    }

    private SectionKey section(UUID body, long key) {
        return new SectionKey(dimension, body, (int) (key >> 42), (int) (key << 44 >> 44), (int) (key << 22 >> 42));
    }

    static CellAddress lower(CellAddress endpoint, int axis, boolean positive) {
        if (positive) return endpoint;
        return CellAddress.at(endpoint.section().dimension(), endpoint.section().body(),
                endpoint.x() - (axis == 0 ? 1 : 0), endpoint.y() - (axis == 1 ? 1 : 0), endpoint.z() - (axis == 2 ? 1 : 0));
    }

    // The stress solver calls this for every positive face. Do not construct keys here.
    private Section gridSection(UUID body, int x, int y, int z) {
        var grid = bodies.get(body);
        return grid == null ? null : grid.get(pack(x >> 4, y >> 4, z >> 4));
    }

    int get(UUID body, int x, int y, int z, int axis) {
        if (axis < 0 || axis > 2) return 0;
        var section = gridSection(body, x, y, z);
        return section == null ? 0 : section.kinds.get((short) (axis << 12 | CellAddress.offset(x, y, z)));
    }

    int get(CellAddress lower, int axis) {
        return get(lower.section().body(), lower.x(), lower.y(), lower.z(), axis);
    }

    GlueRule rule(CellAddress lower, int axis) {
        var section = gridSection(lower.section().body(), lower.x(), lower.y(), lower.z());
        if (section == null || axis < 0 || axis > 2) return GlueRule.DEFAULT;
        return section.rule((short) (axis << 12 | lower.offset()));
    }

    private boolean protects(UUID body, int x, int y, int z, int axis, int type, double energy) {
        var section = gridSection(body, x, y, z);
        if (section == null) return false;
        short face = (short) (axis << 12 | CellAddress.offset(x, y, z));
        return section.kinds.get(face) == 3 && section.rule(face).protects(type, energy);
    }

    /** A single qualifying face suffices. Neighbouring finite thresholds never add up. */
    boolean protectedAt(UUID body, int x, int y, int z, int type, double energy) {
        return anyCreative(body) && (protects(body, x, y, z, 0, type, energy)
                || protects(body, x - 1, y, z, 0, type, energy)
                || protects(body, x, y, z, 1, type, energy)
                || protects(body, x, y - 1, z, 1, type, energy)
                || protects(body, x, y, z, 2, type, energy)
                || protects(body, x, y, z - 1, 2, type, energy));
    }

    boolean set(CellAddress lower, int axis, int kind) {
        return set(lower, axis, kind, GlueRule.DEFAULT);
    }

    boolean set(CellAddress lower, int axis, int kind, GlueRule requested) {
        if (axis < 0 || axis > 2 || kind < 0 || kind > 3 || requested == null) return false;
        var target = kind == 3 ? requested : GlueRule.DEFAULT;
        int before = get(lower, axis);
        if (before == kind && (kind != 3 || target.equals(rule(lower, axis)))) return false;
        var at = lower.section();
        if (before != kind) {
            if (kind == 3) creative.addTo(at.body(), 1);
            if (before == 3 && creative.addTo(at.body(), -1) == 1) creative.removeInt(at.body());
        }
        long key = pack(at.x(), at.y(), at.z());
        short face = (short) (axis << 12 | lower.offset());
        var grid = bodies.computeIfAbsent(at.body(), ignored -> new Long2ObjectOpenHashMap<>());
        var section = grid.computeIfAbsent(key, ignored -> new Section());
        section.setRule(face, target);
        if (kind == 0) {
            section.kinds.remove(face);
            if (section.kinds.isEmpty()) grid.remove(key);
            if (grid.isEmpty()) bodies.remove(at.body());
        } else {
            section.kinds.put(face, (byte) kind);
        }
        return true;
    }

    interface SectionWriter {
        void write(SectionKey key, int[] faces, long[] rules);
    }

    /** Keep the 12-bit offset, two bits of axis and two bits of type compatible with old saves. */
    void save(SectionWriter writer) {
        bodies.forEach((body, grid) -> grid.forEach((key, section) -> {
            int[] faces = new int[section.kinds.size()];
            int i = 0;
            for (var it = Short2ByteMaps.fastIterator(section.kinds); it.hasNext();) {
                var e = it.next();
                faces[i++] = (e.getByteValue() << 14) | e.getShortKey();
            }
            writer.write(section(body, key), faces, section.packedRules());
        }));
    }

    void restore(UUID body, int x, int y, int z, int[] faces, long... rules) {
        var key = section(body, pack(x, y, z));
        if (key.x() != x || key.y() != y || key.z() != z) return;
        for (int face : faces) {
            if (face >>> 14 > 3 || face >>> 14 == 0) continue;
            set(new CellAddress(key, (short) (face & 4095)), face >> 12 & 3, face >>> 14);
        }
        if (rules.length != 0) {
            var section = gridSection(body, x << 4, y << 4, z << 4);
            if (section != null) section.restoreRules(rules);
        }
    }

    interface Visitor {
        void accept(int x, int y, int z, int axis, int kind, double distanceSquared);
    }

    /** Inverse-transform the query once per body. Only visit sections in the local search cube. */
    void nearby(UUID body, double x, double y, double z, double radius, Visitor visitor) {
        var grid = bodies.get(body);
        if (grid == null) return;
        int x0 = (int) Math.floor((x - radius - 1) / 16), x1 = (int) Math.floor((x + radius) / 16);
        int y0 = (int) Math.floor((y - radius - 1) / 16), y1 = (int) Math.floor((y + radius) / 16);
        int z0 = (int) Math.floor((z - radius - 1) / 16), z1 = (int) Math.floor((z + radius) / 16);
        if ((x1 + 1.0 - x0) * (y1 + 1.0 - y0) * (z1 + 1.0 - z0) > grid.size()
                || x1 == Integer.MAX_VALUE || y1 == Integer.MAX_VALUE || z1 == Integer.MAX_VALUE) {
            for (var it = Long2ObjectMaps.fastIterator(grid); it.hasNext();) {
                var e = it.next();
                var s = section(body, e.getLongKey());
                if (s.x() < x0 || s.x() > x1 || s.y() < y0 || s.y() > y1 || s.z() < z0 || s.z() > z1) continue;
                visit(s, e.getValue().kinds, x, y, z, radius, visitor);
            }
        } else {
            for (int i = x0; i <= x1; i++) for (int j = y0; j <= y1; j++) for (int k = z0; k <= z1; k++) {
                var section = grid.get(pack(i, j, k));
                if (section != null) visit(new SectionKey(dimension, body, i, j, k), section.kinds, x, y, z, radius, visitor);
            }
        }
    }

    private static void visit(SectionKey section, Short2ByteOpenHashMap faces, double x, double y, double z,
                              double radius, Visitor visitor) {
        for (var it = Short2ByteMaps.fastIterator(faces); it.hasNext();) {
            var e = it.next();
            int axis = e.getShortKey() >> 12;
            var lower = new CellAddress(section, (short) (e.getShortKey() & 4095));
            double dx = lower.x() + (axis == 0 ? 1 : .5) - x;
            double dy = lower.y() + (axis == 1 ? 1 : .5) - y;
            double dz = lower.z() + (axis == 2 ? 1 : .5) - z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 <= radius * radius) visitor.accept(lower.x(), lower.y(), lower.z(), axis, e.getByteValue(), d2);
        }
    }
}
