package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import java.util.LinkedHashMap;
import java.util.Map;

/** Numeric-only capture. Never access a level from inside a solver callback. */
final class ContactMotion {
    private ContactMotion() {}
    record Key(String level, int id) {}
    record Scrape(RigidMotion motion, double x, double y, double z, int bx, int by, int bz, double nx, double ny, double nz) {}
    static final Map<Key, Scrape> scrapes = new LinkedHashMap<>();

    static RigidMotion capture(BodySnapshot s, double[] v) {
        if (v == null || v.length < 3) return null;
        return new RigidMotion(s.posX(), s.posY(), s.posZ(),
            v[0], v[1], v[2],
            v.length < 6 ? s.angVelX() : v[3], v.length < 6 ? s.angVelY() : v[4],
            v.length < 6 ? s.angVelZ() : v[5]);
    }

    static void slide(String level, BodySnapshot s, double[] v, double[] data, int base, boolean a) {
        if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK || !s.comValid() || !(data[base+2] > 0)
                || !Double.isFinite(data[base+2]) || scrapes.size() >= 32) return;
        if (v[0]*v[0]+v[1]*v[1]+v[2]*v[2] < 16 && (v.length < 6 ||
                v[3]*v[3]+v[4]*v[4]+v[5]*v[5] < .01)) return;
        Key key = new Key(level, s.runtimeId());
        if (scrapes.containsKey(key)) return;
        int cp = base + (a ? 9 : 12), wp = base + (a ? 12 : 9), n = base + (a ? 6 : 3);
        double nx = data[n], ny = data[n+1], nz = data[n+2];
        if (Math.abs(nx*nx + ny*ny + nz*nz - 1) > .01) return;
        RigidMotion motion = capture(s, v);
        var velocity = motion.at(data[wp], data[wp+1], data[wp+2]);
        double normal = nx*velocity.x() + ny*velocity.y() + nz*velocity.z();
        if (!(Math.abs(normal) < 2 && velocity.lengthSquared() - normal*normal > 16)) return;
        // A point on a voxel face belongs to the cell just inside the moving body.
        double[] local = SableImpactCapture.rotateVecInverse(s, nx, ny, nz);
        scrapes.put(key, new Scrape(motion, data[wp], data[wp+1], data[wp+2],
            (int)Math.floor(s.comX()+data[cp]+.06*local[0]), (int)Math.floor(s.comY()+data[cp+1]+.06*local[1]),
            (int)Math.floor(s.comZ()+data[cp+2]+.06*local[2]), nx, ny, nz));
    }

    static void clear() { scrapes.clear(); }
}
