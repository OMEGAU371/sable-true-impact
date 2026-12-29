package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelObserver;
import dev.ryanhcode.sable.neoforge.event.ForgeSableSubLevelContainerReadyEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.github.omegau371.trueimpact.storage.DamageSession;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3d;

/** Server-thread bridge between Sable's transient handles and persistent damage coordinates. */
public final class DamageBodies {
    // UUID values cannot retain the level when an integrated server closes.
    private static final Map<ServerSubLevelContainer, Int2ObjectOpenHashMap<UUID>> RUNTIME = new WeakHashMap<>();

    private DamageBodies() {}

    public static void install() {
        NeoForge.EVENT_BUS.addListener(DamageBodies::onReady);
    }

    private static void onReady(ForgeSableSubLevelContainerReadyEvent event) {
        if (!(event.getContainer() instanceof ServerSubLevelContainer container)) return;
        var ids = new Int2ObjectOpenHashMap<UUID>();
        if (RUNTIME.putIfAbsent(container, ids) != null) return;
        var observer = new SubLevelObserver() {
            @Override
            public void onSubLevelAdded(SubLevel subLevel) {
                if (subLevel instanceof ServerSubLevel body) {
                    ids.put(body.getRuntimeId(), id(body));
                    // Newly allocated plots can still be empty. Restore on the server tick.
                    DamageSession.bodyAdded(body);
                }
            }

            @Override
            public void onSubLevelRemoved(SubLevel subLevel, SubLevelRemovalReason reason) {
                if (subLevel instanceof ServerSubLevel body) {
                    DamageSession.bodyRemoved(body, reason == SubLevelRemovalReason.REMOVED);
                    ids.remove(body.getRuntimeId());
                }
            }
        };
        container.addObserver(observer);
        // Include bodies already present when a force-loaded container becomes ready.
        for (var body : container.getAllSubLevels()) observer.onSubLevelAdded(body);
    }

    public static ServerSubLevel get(ServerLevel level, int runtimeId) {
        var container = SubLevelContainer.getContainer(level);
        var ids = RUNTIME.get(container);
        UUID uuid = ids == null ? null : ids.get(runtimeId);
        if (uuid == null) return null;
        var body = byId(level, uuid);
        return body != null && body.getRuntimeId() == runtimeId ? body : null;
    }

    public static ServerSubLevel byId(ServerLevel level, UUID uuid) {
        var container = SubLevelContainer.getContainer(level);
        return container != null && container.getSubLevel(uuid) instanceof ServerSubLevel body && !body.isRemoved()
                ? body : null;
    }

    public static UUID id(ServerSubLevel body) {
        return body.getUniqueId();
    }

    /** Exact plot ownership, independent of the body's rotation and world-space position. */
    public static ServerSubLevel containing(ServerLevel level, BlockPos pos) {
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return null;
        var plot = container.getPlot(pos.getX() >> 4, pos.getZ() >> 4);
        return plot != null && plot.getSubLevel() instanceof ServerSubLevel body && !body.isRemoved()
                ? body : null;
    }

    public static BlockPos plotPos(ServerSubLevel body, int x, int y, int z) {
        return body.getPlot().getCenterBlock().offset(x, y, z);
    }

    public static BlockPos localPos(ServerSubLevel body, BlockPos plotPos) {
        return plotPos.subtract(body.getPlot().getCenterBlock());
    }

    /** Never allocate a missing chunk or read through a neighbouring plot. */
    public static BlockState state(ServerSubLevel body, BlockPos plotPos) {
        if (body.isRemoved()) return null;
        var plot = body.getPlot();
        var pos = new ChunkPos(plotPos);
        if (!plot.contains(pos)) return null;
        var chunk = plot.getChunk(plot.toLocal(pos));
        return chunk == null ? null : chunk.getBlockState(plotPos);
    }

    /** Only visibility needs floating point coordinates. Persistent keys always stay on the plot grid. */
    public static Vec3 worldCenter(ServerSubLevel body, BlockPos plotPos) {
        var center = new Vector3d(plotPos.getX() + 0.5, plotPos.getY() + 0.5, plotPos.getZ() + 0.5);
        var world = body.logicalPose().transformPosition(center);
        return new Vec3(world.x, world.y, world.z);
    }
}
