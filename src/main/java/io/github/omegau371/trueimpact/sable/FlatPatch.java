package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.physics.FacePressure;
import io.github.omegau371.trueimpact.physics.LoadCell;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A floor hit can span many manifolds. Capture real plot/terrain voxel pairs, including
 * those omitted from the 100-point native batch. Never fill holes in a support surface. */
public final class FlatPatch {
    record Loads(List<LoadCell> plate, List<LoadCell> ground) {}
    private static final int MAX_PAIRS = 8192;
    private final LongOpenHashSet pairs = new LongOpenHashSet();
    private int px0, pz0, py, x0, z0, y;
    private boolean overflow;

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
        var plate = new Long2ObjectOpenHashMap<Overlap>();
        var ground = new Long2ObjectOpenHashMap<Overlap>();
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
            plate.computeIfAbsent(local, ignored -> new Overlap()).offer(area, key(x, z));
            ground.computeIfAbsent(key(x, z), ignored -> new Overlap()).offer(area, key(px, pz));
            radius2 = Math.max(radius2, rx*rx+rz*rz);
            left = Math.min(left, px); right = Math.max(right, px);
            back = Math.min(back, pz); front = Math.max(front, pz);
        }
        if (plate.size() < 4 || ground.size() < 4 || left == right || back == front) return null;
        double ox = body.comX()-body.plotCenterX(), oz = body.comZ()-body.plotCenterZ();
        return new Loads(weights(plate, py-body.plotCenterY(), ox, oz, radius2, limit, y),
                         weights(ground, y, body.posX(), body.posZ(), radius2, limit, py));
    }

    private static final class Overlap {
        double total, largest;
        long partner;

        void offer(double area, long other) {
            total += area;
            if (area > largest || (area == largest && other < partner)) {
                largest = area;
                partner = other;
            }
        }
    }

    private static long key(int x, int z) { return (long)x << 32 | (z & 0xffffffffL); }

    private static List<LoadCell> weights(Long2ObjectOpenHashMap<Overlap> areas, int y, double ox, double oz,
                                           double radius2, int limit, int otherY) {
        double sum = 0;
        var cells = new ArrayList<LoadCell>(areas.size());
        var iterator = areas.long2ObjectEntrySet().fastIterator();
        while (iterator.hasNext()) {
            var e = iterator.next();
            int x = (int)(e.getLongKey() >> 32), z = (int)e.getLongKey();
            double w = Math.min(1, e.getValue().total) * FacePressure.weight(x+.5-ox, z+.5-oz, radius2);
            sum += w;
            long pair = e.getValue().partner;
            cells.add(new LoadCell(x, y, z, w, (int)(pair >> 32), otherY, (int)pair));
        }
        cells.sort(Comparator.comparingDouble(LoadCell::fraction).reversed()
            .thenComparingInt(LoadCell::x).thenComparingInt(LoadCell::z));
        // Never concentrate work discarded by a budget onto the remaining cells.
        int n = Math.min(cells.size(), limit);
        var result = new ArrayList<LoadCell>(n);
        for (int i=0; i<n; i++) {
            var c = cells.get(i);
            result.add(new LoadCell(c.x(), y, c.z(), c.fraction()/sum, c.otherX(), otherY, c.otherZ()));
        }
        return List.copyOf(result);
    }
}
