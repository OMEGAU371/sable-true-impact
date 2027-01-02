package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.network.DiagramRequest;
import io.github.omegau371.trueimpact.network.DiagramSnapshot;
import io.github.omegau371.trueimpact.network.DiagramSnapshot.Face;
import io.github.omegau371.trueimpact.sable.StaticStressSystem.Reading;
import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.stress.SupportStress;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Simulated 1.3.3 diagram pulls. All validation and inspection run on the server thread after physics. */
public final class DiagramServer {
    private static final ResourceLocation DIAGRAM = ResourceLocation.fromNamespaceAndPath("simulated", "contraption_diagram");
    private static final DiagramBatch<ServerPlayer, DiagramRequest> REQUESTS = new DiagramBatch<>();

    private DiagramServer() {}

    public static void request(ServerPlayer player, DiagramRequest request) {
        REQUESTS.offer(player, request);
    }

    public static void clear() {
        REQUESTS.clear();
    }

    public static void tick(MinecraftServer server) {
        if (REQUESTS.isEmpty()) return;
        int tick = server.getTickCount();
        REQUESTS.flush(tick, DiagramServer::authorize, DiagramServer::inspect, (player, request, data, last) -> {
            if (!connected(player)) return true;
            if (data == null) data = Sample.skipped("denied");
            if (!last && data.reading.status().equals("budget")) return false;
            PacketDistributor.sendToPlayer(player, data.packet(request, tick));
            return true;
        });
    }

    private static boolean connected(ServerPlayer player) {
        return !player.isRemoved() && player.connection != null && player.connection.isAcceptingMessages()
                && NetworkRegistry.hasChannel(player.connection, DiagramSnapshot.TYPE.id());
    }

    private static ServerSubLevel authorize(ServerPlayer player, DiagramRequest request) {
        if (!connected(player) || !player.isAlive() || player.isSpectator()) return null;
        var level = player.serverLevel();
        if (!request.dimension().equals(level.dimension().location())) return null;
        var diagram = level.getEntity(request.diagramId());
        if (diagram == null || !diagram.isAlive() || !DIAGRAM.equals(BuiltInRegistries.ENTITY_TYPE.getKey(diagram.getType())))
            return null;
        if (!(Sable.HELPER.getContaining(diagram) instanceof ServerSubLevel body)
                || body.isRemoved() || body.getLevel() != level || !request.body().equals(body.getUniqueId())
                || !body.getTrackingPlayers().contains(player.getUUID())) return null;

        // Find the nearest point in plot space. Test Simulated's eight-block reach in world units,
        // even if the body has been rotated or scaled.
        var pose = body.logicalPose();
        var p = pose.transformPositionInverse(player.position());
        var box = diagram.getBoundingBox();
        var nearest = new Vec3(Math.clamp(p.x, box.minX, box.maxX), Math.clamp(p.y, box.minY, box.maxY),
                Math.clamp(p.z, box.minZ, box.maxZ));
        return player.position().distanceToSqr(pose.transformPosition(nearest)) <= 64 ? body : null;
    }

    private static Sample inspect(ServerSubLevel body) {
        boolean log = ImpactRuntimeConfig.STATIC_STRESS.log();
        long start = log ? System.nanoTime() : 0;
        try {
            var materials = new IdentityHashMap<SupportStress.Cell, Block>();
            var sample = Sample.from(body, StaticStressSystem.inspectJoints(body, materials), materials);
            if (log) TrueImpactMod.LOGGER.info("[TI-DIAGRAM] tick={} sl={} status={} faces={} us={}",
                    body.getLevel().getServer().getTickCount(), body.getRuntimeId(), sample.reading.status(),
                    sample.faces.size(), (System.nanoTime() - start) / 1_000);
            return sample;
        } catch (RuntimeException error) {
            TrueImpactMod.LOGGER.warn("[TI-DIAGRAM] Cannot inspect body {}", body.getRuntimeId(), error);
            return Sample.skipped("incomplete");
        }
    }

    private record Sample(Reading reading, BlockPos peak, int critical, boolean protectedPeak, List<Face> faces) {
        static Sample skipped(String status) {
            return new Sample(new Reading(-1, status, 0, 0, 0, null), null, -1, false, List.of());
        }

        static Sample from(ServerSubLevel body, Reading reading, Map<SupportStress.Cell, Block> materials) {
            var sample = reading.sample();
            if (sample == null) return new Sample(reading, null, -1, false, List.of());
            var faces = new ArrayList<Face>(sample.joints().size());
            int critical = -1;
            boolean glued = GlueStore.any(body);
            for (var joint : sample.joints()) {
                if (joint == sample.critical()) critical = faces.size();
                var a = joint.low();
                int glue = glued ? GlueStore.getLocal(body, a.x(), a.y(), a.z(), joint.axis()) : 0;
                faces.add(new Face(local(a), joint.axis(), a.material(), joint.high().material(),
                        joint.mode(), joint.ratio(), joint.demandJ(), joint.capacityJ(), glue,
                        materials.get(a), materials.get(joint.high())));
            }
            var peak = reading.peak() == null ? null : local(reading.peak().cell());
            boolean protectedPeak = glued && peak != null && GlueStore.inspectWeightProtection(
                    body.getLevel(), body.getPlot().getCenterBlock().offset(peak));
            return new Sample(reading, peak, critical, protectedPeak, List.copyOf(faces));
        }

        private static BlockPos local(SupportStress.Cell cell) {
            return new BlockPos(cell.x(), cell.y(), cell.z());
        }

        DiagramSnapshot packet(DiagramRequest request, long tick) {
            var sample = reading.sample();
            return new DiagramSnapshot(request.diagramId(), request.body(), request.sequence(), tick,
                    reading.geometry(), reading.status(), reading.blocks(), reading.supports(),
                    sample == null ? 0 : sample.unsupportedCells(), reading.ratio(), peak, critical,
                    sample != null && StaticStressSystem.damageAllowed(), protectedPeak, faces);
        }
    }
}
