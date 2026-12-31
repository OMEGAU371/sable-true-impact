package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;

/** Retain a bounded part of the source motion lost during contact, once per new body. */
public final class SplitMotion {
    private SplitMotion() {}
    private static final class Source {
        RigidMotion motion;
        final long tick;
        double peakBudget;
        double remaining;
        Source(RigidMotion motion, long tick, double budget) {
            this.motion = motion;
            this.tick = tick;
            this.peakBudget = budget;
            this.remaining = budget;
        }
    }
    private static final Map<UUID,Source> sources = new HashMap<>();
    private static final Map<ServerSubLevel,Source> children = new LinkedHashMap<>();

    // Reservations live only until the end of the contact tick. A hit that never
    // fractures anything cannot overwrite an earlier, still pending split.
    private static final Map<DeferredSublevelDamageEvent, Double> reserved = new IdentityHashMap<>();

    public static void reserve(ServerLevel level, ServerSubLevel body, DeferredSublevelDamageEvent hit, double budget) {
        if (hit == null || hit.motion() == null || !(budget > 0) || !Double.isFinite(budget)) return;
        if (reserved.size() < 2048) reserved.putIfAbsent(hit,budget);
    }

    public static void remember(ServerLevel level, ServerSubLevel body, DeferredSublevelDamageEvent hit) {
        Double budget = reserved.remove(hit);
        if (budget == null) return;
        UUID id = DamageBodies.id(body);
        long tick = level.getServer().getTickCount();
        Source old = sources.get(id);
        if (old != null && old.tick == tick) {
            old.remaining += budget;
            if (budget > old.peakBudget) {
                old.peakBudget = budget;
                old.motion = hit.motion();
            }
            return;
        }
        if (old != null || sources.size() < 512) sources.put(id, new Source(hit.motion(), tick, budget));
    }

    public static void assembled(ServerLevel level, BlockPos anchor, ServerSubLevel child) {
        if (child == null || sources.isEmpty() || !level.getServer().isSameThread()) return;
        ServerSubLevel parent = DamageBodies.containing(level,anchor);
        if (parent == null || parent == child) return;
        Source source = sources.get(DamageBodies.id(parent));
        // Sable may split a newly created island again before this tick's velocity pass.
        // Such grandchildren have not inherited a correction yet. Reuse the same mutable
        // allowance, never a copy. Later splits inherit their parent's actual velocity.
        if (source == null) source = children.get(parent);
        if (source != null && children.size() < 512) children.putIfAbsent(child,source);
    }

    public static void clear() { sources.clear(); children.clear(); reserved.clear(); }

    public static void tick(long tick) {
        reserved.clear();
        if (sources.isEmpty() && children.isEmpty()) return;
        sources.values().removeIf(s -> tick - s.tick > 16);
        children.entrySet().removeIf(e -> e.getKey().isRemoved() || tick - e.getValue().tick > 16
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
            double before = source.remaining;
            double delta = a*(linear+a*quadratic);
            source.remaining = Math.max(0, before - Math.max(0,delta));
            if (ImpactRuntimeConfig.LOG_PHASE3A) {
                TrueImpactMod.LOGGER.info("[TI-INHERIT] child={} mass={} input={} delta={} remaining={} fraction={} targetWy={}",
                    child.getRuntimeId(),mass,before,delta,source.remaining,a,m.wy());
            }
        }
        return true;
    }
}
