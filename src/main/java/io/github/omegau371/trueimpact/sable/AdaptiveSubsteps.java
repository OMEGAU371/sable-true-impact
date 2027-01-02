package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;

/** Refine only ticks where Sable's discrete voxel contacts risk missing an obstacle. */
public final class AdaptiveSubsteps {
    private final Vector3d velocity = new Vector3d();
    private final Vector3d angular = new Vector3d();
    private final ImpactSweep.Motion motion = new ImpactSweep.Motion();

    public int choose(SubLevelPhysicsSystem system, ServerSubLevelContainer container, int base) {
        if (base <= 0 || base >= ImpactSweep.MAX_STEPS) return base;
        var bodies = container.getAllSubLevels();
        if (bodies.isEmpty()) return base;
        // latestLinearVelocity reflects the previous pose delta. Read the live body
        // once before stepping so a launch from rest counts on its very first tick.
        motion.reset(bodies.size());
        for (int i = 0; i < bodies.size(); i++) {
            var body = bodies.get(i);
            if (body.isRemoved()) continue;
            try {
                var handle = system.getPhysicsHandle(body);
                if (handle == null || !handle.isValid()) continue;
                handle.getLinearVelocity(velocity);
                handle.getAngularVelocity(angular);
            } catch (RuntimeException unavailable) {
                continue; // a disappearing body must not abort the dimension's physics
            }
            motion.put(i, velocity.x, velocity.y, velocity.z, tipSpeed(body, angular.length()));
        }
        if (!motion.needsSweep(base)) return base;

        int best = base;
        var sweeps = new ArrayList<ImpactSweep>(bodies.size());
        for (int i = 0; i < bodies.size(); i++) {
            var body = bodies.get(i);
            if (body.isRemoved() || !motion.valid(i)) continue;
            var b = body.boundingBox();
            var sweep = motion.sweep(i, b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
            int need = sweep.terrainSteps(best);
            if (need > best && occupied(system.getLevel(), sweep)) best = need;
            if (best == ImpactSweep.MAX_STEPS) return best;
            sweeps.add(sweep);
        }

        sweeps.sort(Comparator.comparingDouble(ImpactSweep::left));
        for (int i = 0; i < sweeps.size(); i++) {
            var a = sweeps.get(i);
            for (int j = i + 1; j < sweeps.size(); j++) {
                var b = sweeps.get(j);
                if (b.left() >= a.right()) break;
                best = a.pairSteps(best, b);
                if (best == ImpactSweep.MAX_STEPS) return best;
            }
        }
        return best;
    }

    private static double tipSpeed(ServerSubLevel body, double omega) {
        if (omega == 0) return 0;
        var b = body.boundingBox();
        var p = body.logicalPose().position();
        double x = Math.max(p.x - b.minX(), b.maxX() - p.x);
        double y = Math.max(p.y - b.minY(), b.maxY() - p.y);
        double z = Math.max(p.z - b.minZ(), b.maxZ() - p.z);
        return omega * Math.sqrt(x*x + y*y + z*z);
    }

    private static boolean occupied(ServerLevel level, ImpactSweep s) {
        int x0 = (int)Math.floor(s.left()), x1 = (int)Math.ceil(s.right()) - 1;
        int z0 = (int)Math.floor(s.back()), z1 = (int)Math.ceil(s.front()) - 1;
        int y0 = Math.max(level.getMinBuildHeight(), (int)Math.floor(s.bottom()));
        int y1 = Math.min(level.getMaxBuildHeight() - 1, (int)Math.ceil(s.top()) - 1);
        if (y0 > y1) return false;
        int sections = 128, cells = 1024;
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (--sections < 0) return true; // bound work even for pathological bounds
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int cy = y0 >> 4; cy <= y1 >> 4; cy++) {
                    var section = chunk.getSection(level.getSectionIndexFromSectionY(cy));
                    if (section.hasOnlyAir()) continue;
                    // A broad-phase hit is enough on large hulls. Small ones can often
                    // reject the entire section (e.g. flying several blocks above ground).
                    for (int x = Math.max(x0, cx*16); x <= Math.min(x1, cx*16 + 15); x++)
                        for (int z = Math.max(z0, cz*16); z <= Math.min(z1, cz*16 + 15); z++)
                            for (int y = Math.max(y0, cy*16); y <= Math.min(y1, cy*16 + 15); y++) {
                                if (--cells < 0 || section.getBlockState(x & 15, y & 15, z & 15).blocksMotion()) return true;
                            }
                }
            }
        }
        return false;
    }
}
