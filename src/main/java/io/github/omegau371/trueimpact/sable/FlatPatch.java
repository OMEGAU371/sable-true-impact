package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.physics.FacePressure;
import io.github.omegau371.trueimpact.physics.LoadCell;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Consumer;

/** A floor hit can span many manifolds. Capture real plot/terrain voxel pairs, including
 * those omitted from the 100-point native batch. Never fill holes in a support surface. */
public final class FlatPatch {
    record Loads(List<LoadCell> plate, List<LoadCell> ground) {}
    private static final int MAX_PAIRS = 8192;
    private final LongOpenHashSet pairs;
    private final int initialTableSize;
    private final Consumer<List<LoadCell>> onSelected;
    private int px0, pz0, py, x0, z0, y;
    private boolean overflow;

    public FlatPatch() {
        this(16, null);
    }

    FlatPatch(int expectedPairs, Consumer<List<LoadCell>> onSelected) {
        pairs = new LongOpenHashSet(expectedPairs);
        initialTableSize = HashCommon.arraySize(expectedPairs, Hash.DEFAULT_LOAD_FACTOR);
        this.onSelected = onSelected;
    }

    /** Only for a private patch whose loads have been copied out. Keep precisely the
     * iteration order of a new set, including its floating-point accumulation order. */
    boolean resetFor(int expectedPairs) {
        if (initialTableSize != HashCommon.arraySize(expectedPairs, Hash.DEFAULT_LOAD_FACTOR)
                || pairs.size() > HashCommon.maxFill(initialTableSize, Hash.DEFAULT_LOAD_FACTOR)) return false;
        pairs.clear();
        overflow = false;
        // add() sets the origins and heights on the first accepted pair.
        return true;
    }

    void add(int px, int py, int pz, int x, int y, int z, double wy) {
        if (overflow || !(Math.abs(wy - (y + 1.0)) <= .12)) return;
        if (pairs.isEmpty()) {
            px0 = px; this.py = py; pz0 = pz;
            x0 = x; this.y = y; z0 = z;
        }
        if (this.py != py || this.y != y) return;
        // Relative shorts are sufficient within a 2048-cell plot. Reject an inconsistent pair.
        if (Math.abs(px-px0) > 4096 || Math.abs(pz-pz0) > 4096 || Math.abs(x-x0) > 4096 || Math.abs(z-z0) > 4096) return;
        long pair = ((long)(px-px0) << 48) | ((long)(pz-pz0 & 65535) << 32)
                  | ((long)(x-x0 & 65535) << 16) | (z-z0 & 65535L);
        if (pairs.size() == MAX_PAIRS && !pairs.contains(pair)) overflow = true;
        else pairs.add(pair);
    }

    static boolean eligible(BodySnapshot body, double[] start) {
        return body.comValid() && start != null && start.length >= 3 && start[1] < 0
                && start[0]*start[0] + start[2]*start[2] <= .25 * start[1]*start[1]
                && (start.length < 6 || start[3]*start[3] + start[5]*start[5] <= .01)
                && SableImpactCapture.rotateVec(body, 0, 1, 0)[1] > .99998;
    }

    Loads resolve(BodySnapshot body, double[] start, int limit) {
        if (overflow || pairs.size() < 4 || !eligible(body, start)) return null;
        // A post-solver pose can still be embedded in the floor by a fraction of a substep.
        double gap = body.posY()+py-body.comY() - (y+1);
        if (!(gap >= -.42 && gap <= .12)) return null;
        double[] axis = SableImpactCapture.rotateVec(body, 1, 0, 0);
        double length = Math.hypot(axis[0], axis[2]);
        double cos = axis[0]/length, sin = axis[2]/length;

        // Accumulate actual overlap before choosing any budget-limited samples. Rapier may
        // report the same pair on many substeps or four vertices of a single polygon.
        var work = SCRATCH.get();
        work.clear();
        double radius2 = 0;
        int left = Integer.MAX_VALUE, right = Integer.MIN_VALUE, back = left, front = right;
        var it = pairs.iterator();
        while (it.hasNext()) {
            long packed = it.nextLong();
            int px = px0+(short)(packed >>> 48), pz = pz0+(short)(packed >>> 32);
            int x = x0+(short)(packed >>> 16), z = z0+(short)packed;
            double rx = px+.5-body.comX(), rz = pz+.5-body.comZ();
            double dx = cos*rx - sin*rz - (x+.5-body.posX());
            double dz = sin*rx + cos*rz - (z+.5-body.posZ());
            double area = FacePressure.area(dx, dz, cos, sin);
            if (!(area > 1e-5)) continue;
            long local = key(px-body.plotCenterX(), pz-body.plotCenterZ());
            work.offer(work.plate, local, area, key(x, z));
            work.offer(work.ground, key(x, z), area, key(px, pz));
            radius2 = Math.max(radius2, rx*rx+rz*rz);
            left = Math.min(left, px); right = Math.max(right, px);
            back = Math.min(back, pz); front = Math.max(front, pz);
        }
        if (work.plate.size() < 4 || work.ground.size() < 4 || left == right || back == front) return null;
        double ox = body.comX()-body.plotCenterX(), oz = body.comZ()-body.plotCenterZ();
        var top = weights(work.plate, py-body.plotCenterY(), ox, oz, radius2, limit, y);
        var bottom = weights(work.ground, y, body.posX(), body.posZ(), radius2, limit, py);
        if (onSelected != null) onSelected.accept(bottom);
        return new Loads(top, bottom);
    }

    // Numerical scratch only. No levels, blocks or emitted cells survive here. MAX_PAIRS
    // bounds the two maps and the pool, including fragmented and rotated footprints.
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class Scratch {
        final Long2ObjectOpenHashMap<Overlap> plate = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<Overlap> ground = new Long2ObjectOpenHashMap<>();
        final ArrayList<Overlap> pool = new ArrayList<>();

        void clear() {
            plate.clear();
            ground.clear();
        }

        void offer(Long2ObjectOpenHashMap<Overlap> side, long key, double area, long other) {
            Overlap cell = side.get(key);
            if (cell == null) {
                int next = plate.size() + ground.size();
                if (next == pool.size()) pool.add(new Overlap());
                cell = pool.get(next);
                cell.x = (int)(key >> 32);
                cell.z = (int)key;
                cell.total = cell.largest = 0;
                side.put(key, cell);
            }
            cell.total += area;
            if (area > cell.largest || (area == cell.largest && other < cell.partner)) {
                cell.largest = area;
                cell.partner = other;
            }
        }
    }

    private static final class Overlap {
        int x, z;
        double total, largest, weight;
        long partner;
    }

    private static long key(int x, int z) { return (long)x << 32 | (z & 0xffffffffL); }

    private static final Comparator<Overlap> FIRST = Comparator.comparingDouble((Overlap c) -> c.weight)
        .reversed().thenComparingInt(c -> c.x).thenComparingInt(c -> c.z);

    private static List<LoadCell> weights(Long2ObjectOpenHashMap<Overlap> areas, int y, double ox, double oz,
                                           double radius2, int limit, int otherY) {
        int n = Math.min(areas.size(), limit);
        if (n <= 0) return List.of();
        // Keep only the n highest loads, but normalize against *all* supports.
        // The weakest retained entry is at the head, including the exact x/z tiebreak.
        var kept = new PriorityQueue<Overlap>(n, FIRST.reversed());
        double sum = 0;
        var iterator = areas.values().iterator();
        while (iterator.hasNext()) {
            Overlap c = iterator.next();
            c.weight = Math.min(1, c.total) * FacePressure.weight(c.x+.5-ox, c.z+.5-oz, radius2);
            sum += c.weight;
            if (kept.size() == n) {
                if (FIRST.compare(c, kept.element()) >= 0) continue;
                kept.remove();
            }
            kept.add(c);
        }
        var result = new LoadCell[n];
        for (int i=n-1; i>=0; i--) {
            Overlap c = kept.remove();
            result[i] = new LoadCell(c.x, y, c.z, c.weight/sum, (int)(c.partner >> 32), otherY, (int)c.partner);
        }
        return List.of(result);
    }
}
