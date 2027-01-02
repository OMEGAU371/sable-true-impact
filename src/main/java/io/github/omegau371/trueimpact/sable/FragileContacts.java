package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback.CollisionResult;
import dev.ryanhcode.sable.physics.callback.FragileBlockCallback;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.network.ImpactBreak;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import io.github.omegau371.trueimpact.storage.GlueStore;
import java.util.LinkedHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Only Sable's stock pass-through materials use this queue. A cancelled
 * contact must have a matching removal reserved before the solver continues. */
final class FragileContacts {
    private static final CollisionResult PASS = new CollisionResult(CollisionResult.NONE.tangentMotion(), true);
    private static final int MAX_CELLS = 2048;
    private record Cell(ServerLevel level, BlockPos pos) {}
    private record Hit(BlockState state, ServerSubLevel body, Vec3 center, RigidMotion motion, Vec3 normal, double energy) {}
    private static final LinkedHashMap<Cell, Hit> pending = new LinkedHashMap<>();

    private FragileContacts() {}

    static CollisionResult capture(BlockPos pos, Vector3d point, double speed) {
        var system = SubLevelPhysicsSystem.getCurrentlySteppingSystem();
        if (system == null || !system.getLevel().getServer().isSameThread()) return CollisionResult.NONE;
        return capture(system.getLevel(), pos, point, speed);
    }

    static CollisionResult capture(ServerLevel level, BlockPos pos, Vector3d point, double speed) {
        var stock = FragileBlockCallback.INSTANCE;
        if (!Double.isFinite(speed) || Math.abs(speed) < stock.getTriggerVelocity()) return CollisionResult.NONE;
        var key = new Cell(level, pos.immutable());
        if (pending.containsKey(key)) return PASS;
        if (pending.size() >= MAX_CELLS || !ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING) return CollisionResult.NONE;
        var body = Sable.HELPER.getContaining(level, pos) instanceof ServerSubLevel sl ? sl : null;
        var mode = ImpactRuntimeConfig.GAMEPLAY_MODE;
        if (body == null ? !mode.allowsWorldDamage() || !ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS || !level.hasChunkAt(pos)
                         : !mode.allowsStructureDamage() || !ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE)
            return CollisionResult.NONE;
        var state = body == null ? level.getBlockState(pos) : DamageBodies.state(body, pos);
        // Ice needs a real solver response and the normal TI strength/energy test,
        // not an unconditional break or an in-step ice -> water collider rebuild.
        if (state == null || state.getBlock() instanceof IceBlock || !stock.shouldTriggerFor(state)
                || state.getBlock() instanceof LeavesBlock && state.getValue(LeavesBlock.PERSISTENT)) return CollisionResult.NONE;
        double energy = .5 * speed * speed;
        if (GlueStore.protectedAt(level, pos, GlueRule.DIRECT, energy)) return CollisionResult.NONE;
        var center = body == null ? pos.getCenter() : DamageBodies.worldCenter(body, pos);
        // Sable supplies the hit point in the same space as pos (plot or world).
        // Rotate the outward vector, never subtract a plot point from a world centre.
        Vec3 normal = new Vec3(point.x, point.y, point.z).subtract(pos.getCenter());
        if (normal.lengthSqr() > 1e-8 && normal.lengthSqr() < 4) {
            normal = normal.normalize();
            if (body != null) normal = body.logicalPose().transformNormal(normal);
        } else normal = new Vec3(0, 1, 0);
        RigidMotion motion = null;
        if (body != null) {
            var v = SableEventBridge.getTickStartVels().get(body.getRuntimeId());
            var p = body.logicalPose().position();
            if (v != null) motion = new RigidMotion(p.x(), p.y(), p.z(), v[0], v[1], v[2],
                    v.length >= 6 ? v[3] : 0, v.length >= 6 ? v[4] : 0, v.length >= 6 ? v[5] : 0);
        }
        pending.put(key, new Hit(state, body, center, motion, normal, energy));
        return PASS;
    }

    static void apply() {
        for (var entry : pending.entrySet()) {
            var level = entry.getKey().level;
            var pos = entry.getKey().pos;
            var hit = entry.getValue();
            var body = hit.body;
            if (body == null ? !level.hasChunkAt(pos) || level.getBlockState(pos) != hit.state
                             : DamageBodies.state(body, pos) != hit.state) continue;
            UnaryOperator<Vec3> rotate = body == null ? UnaryOperator.identity() : body.logicalPose()::transformNormal;
            if (ImpactBreak.fragile(level, pos, hit.state, hit.center, hit.motion, hit.normal, hit.energy, rotate)
                    && body != null) FractureRepair.changed(level, body);
        }
        clear();
    }

    static void clear() { pending.clear(); }
}
