package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.network.ImpactBurst;
import io.github.omegau371.trueimpact.network.ImpactFeedback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Record only numeric contact data in the solver. Resolve blocks on the server thread. */
public final class SableFeedback {
    private SableFeedback() {}
    public static void emitSlides(MinecraftServer server) {
        if (ContactMotion.scrapes.isEmpty()) return;
        for (ServerLevel level : server.getAllLevels()) {
            String dimension = level.dimension().location().toString();
            for (var entry : ContactMotion.scrapes.entrySet()) {
                if (!dimension.equals(entry.getKey().level())) continue;
                var body = DamageBodies.get(level, entry.getKey().id());
                var s = entry.getValue();
                BlockPos pos = new BlockPos(s.bx(), s.by(), s.bz());
                if (body == null || body.isRemoved()) continue;
                BlockState state = DamageBodies.state(body, pos);
                if (state == null || state.isAir()) continue;
                state = DisguisedMaterialResolver.resolve(level, pos, state);
                ImpactFeedback.offer(level, state, new Vec3(s.x(), s.y(), s.z()), s.motion(), s.nx(), s.ny(), s.nz(), 16, ImpactBurst.SCRAPE);
            }
        }
    }

    public static void finishFragile() { FragileContacts.apply(); }

    public static void clear() {
        ContactMotion.clear();
        FragileContacts.clear();
    }

    public static boolean destroy(ServerLevel level, ServerSubLevel body, BlockPos abs, BlockState material,
                                  DeferredSublevelDamageEvent hit, double energy, int flags) {
        return destroy(level, body, abs, material, hit, energy, flags, GlueRule.DIRECT, energy);
    }

    public static boolean destroy(ServerLevel level, ServerSubLevel body, BlockPos abs, BlockState material,
                                  DeferredSublevelDamageEvent hit, double energy, int flags, int type, double incidentJ) {
        if (hit != null && hit.fastImpact() && (flags & ImpactBurst.SHEAR) == 0) flags |= ImpactBurst.FAST_IMPACT;
        boolean removed = io.github.omegau371.trueimpact.network.ImpactBreak.destroy(level, abs, material,
            DamageBodies.worldCenter(body, abs), hit == null ? null : hit.motion(),
            hit == null ? 0 : -hit.impactDirX(), hit == null ? 1 : -hit.impactDirY(),
            hit == null ? 0 : -hit.impactDirZ(), energy, flags, type, incidentJ, local -> {
                var v = body.logicalPose().transformNormal(new org.joml.Vector3d(local.x, local.y, local.z));
                return new Vec3(v.x(), v.y(), v.z());
            });
        if (removed) {
            SplitMotion.remember(level,body,hit);
            FractureRepair.changed(level,body);
        }
        return removed;
    }

    public static void cell(ServerLevel level, ServerSubLevel body, BlockPos pos, BlockState material,
                            DeferredSublevelDamageEvent hit, double energy, int flags) {
        if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK || level.players().isEmpty()) return;
        var world = DamageBodies.worldCenter(body, pos);
        if (hit == null) {
            ImpactFeedback.offer(level, material, world, null, 0, 1, 0, energy, flags);
        } else {
            if ((flags & ImpactBurst.BREAK) == 0 && Double.isFinite(hit.visX()) &&
                    Double.isFinite(hit.visY()) && Double.isFinite(hit.visZ())) {
                world = new Vec3(hit.visX(), hit.visY(), hit.visZ());
            }
            ImpactFeedback.offer(level, material, world, hit.motion(), -hit.impactDirX(),
                -hit.impactDirY(), -hit.impactDirZ(), energy, hit.fastImpact() ? flags | ImpactBurst.FAST_IMPACT : flags);
        }
    }
}
