package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;

/** Retain a bounded part of the source motion lost during contact, once per new body. */
public final class SplitMotion {
    private SplitMotion() {}
    private static final class Source {
        final RigidMotion motion;
        final long tick;
        final double work;
        double remaining;
        Source(RigidMotion motion, long tick, double work) {
            this.motion = motion;
            this.tick = tick;
            this.work = work;
            remaining = 0.08 * work;
        }
    }
    private static final Map<UUID,Source> sources = new HashMap<>();
    private static final Map<ServerSubLevel,Source> children = new LinkedHashMap<>();

    public static void remember(ServerLevel level, ServerSubLevel body, DeferredSublevelDamageEvent hit) {
        if (hit == null || hit.motion() == null || !(hit.kImpact() > 0) || !Double.isFinite(hit.kImpact())) return;
        UUID id = DamageBodies.id(body);
        long tick = level.getServer().getTickCount();
        Source old = sources.get(id);
        if (old != null && old.tick == tick && old.work >= hit.kImpact()) return;
        if (sources.size() < 512) sources.put(id,new Source(hit.motion(),tick,hit.kImpact()));
    }

    public static void assembled(ServerLevel level, BlockPos anchor, ServerSubLevel child) {
        if (child == null || sources.isEmpty() || !level.getServer().isSameThread()) return;
        ServerSubLevel parent = DamageBodies.containing(level,anchor);
        if (parent == null || parent == child) return;
        Source source = sources.get(DamageBodies.id(parent));
        if (source != null && children.size() < 512) children.putIfAbsent(child,source);
    }

    public static void clear() { sources.clear(); children.clear(); }

    public static void tick(long tick) {
        if (sources.isEmpty() && children.isEmpty()) return;
        sources.values().removeIf(s -> tick - s.tick > 6);
        children.entrySet().removeIf(e -> e.getKey().isRemoved() || tick - e.getValue().tick > 6
            || apply(e.getKey(),e.getValue()));
    }

    private static boolean apply(ServerSubLevel child, Source source) {
        var handle = RigidBodyHandle.of(child);
        if (!handle.isValid()) return false;
        var tracker = child.getMassTracker();
        double mass = tracker.getMass();
        if (!(mass > 0) || tracker.getInertiaTensor() == null) return false;
        var pos = child.logicalPose().position();
        var m = source.motion;
        var point = m.at(pos.x(),pos.y(),pos.z());
        var v = handle.getLinearVelocity(new Vector3d());
        var w = handle.getAngularVelocity(new Vector3d());
        var dv = new Vector3d(point.x(),point.y(),point.z()).sub(v);
        var dw = new Vector3d(m.wx(),m.wy(),m.wz()).sub(w);
        if (!dv.isFinite() || !dw.isFinite()) return true;
        var rot = child.logicalPose().orientation();
        var localW = rot.transformInverse(w,new Vector3d());
        var localDelta = rot.transformInverse(dw,new Vector3d());
        var inertiaDelta = tracker.getInertiaTensor().transform(localDelta,new Vector3d());
        // E(v + a*dv) - E(v) = a*linear + a*a*quadratic, including rotation.
        double linear = mass*v.dot(dv) + localW.dot(inertiaDelta);
        double quadratic = 0.5*(mass*dv.lengthSquared()+localDelta.dot(inertiaDelta));
        double a = io.github.omegau371.trueimpact.stress.ResidualMotion.fraction(linear,quadratic,source.remaining);
        if (a > 0) {
            handle.addLinearAndAngularVelocity(dv.mul(a),dw.mul(a));
            source.remaining -= Math.max(0,a*(linear+a*quadratic));
        }
        return true;
    }
}
