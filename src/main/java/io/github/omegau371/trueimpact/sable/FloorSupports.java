package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.physics.LoadCell;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** After clearCollisions returns, verify a horizontal support plane on the server thread.
 * The solver may represent an entire slab with just four corner manifolds. */
public final class FloorSupports implements SableImpactCapture.FloorLookup {
    private final ServerLevel level;
    // Enough for 64 simultaneous 39x13 hulls. Bound even malformed / sparse plots.
    private int remaining = 32768;
    private FlatPatch spare;

    public FloorSupports(ServerLevel level) {
        this.level = level;
    }

    @Override
    public FlatPatch sample(BodySnapshot body, int floorY) {
        return sample(body, floorY, false);
    }

    @Override
    public FlatPatch.Loads resolve(BodySnapshot body, int floorY, double[] before, int limit) {
        var patch = sample(body, floorY, true);
        if (patch == null) return null;
        var loads = patch.resolve(body, before, limit);
        // Only immutable loads escape this path. Keep at most one completed
        // buffer per collision batch, never a public sample or an aborted scan.
        spare = patch;
        return loads;
    }

    private FlatPatch sample(BodySnapshot body, int floorY, boolean reuse) {
        if (!level.getServer().isSameThread() || remaining < 4) return null;
        var sl = DamageBodies.get(level, body.runtimeId());
        if (sl == null) return null;
        var plot = sl.getPlot();
        var box = plot.getBoundingBox();
        int width = 1 + box.maxX() - box.minX(), depth = 1 + box.maxZ() - box.minZ();
        if (width < 2 || depth < 2 || width > 256 || depth > 256
                || width * depth > Math.min(2048, remaining)) return null;
        int py = (int)Math.round(body.comY() + (floorY + 1 - body.posY()));
        if (py < box.minY() || py > box.maxY()) return null;
        double[] axis = SableImpactCapture.rotateVec(body, 1, 0, 0);
        double[] zAxis = SableImpactCapture.rotateVec(body, 0, 0, 1);
        if (width * Math.abs(axis[1]) + depth * Math.abs(zAxis[1]) > .12) return null;
        double length = Math.hypot(axis[0], axis[2]);
        if (!(length > .99 && length < 1.01)) return null;
        double cos = axis[0] / length, sin = axis[2] / length;
        double half = .5 * (Math.abs(cos) + Math.abs(sin));
        var container = SubLevelContainer.getContainer(level);
        var pos = new BlockPos.MutableBlockPos();
        FlatPatch patch = reuse ? spare : null;
        if (reuse) spare = null;
        if (patch == null || !patch.resetFor(width * depth)) {
            patch = new FlatPatch(width * depth, this::recordSelected);
        }
        LevelChunk plate = null, terrain = null;
        remaining -= width * depth;
        for (int px = box.minX(); px <= box.maxX(); px++) {
            for (int pz = box.minZ(); pz <= box.maxZ(); pz++) {
                // Match DamageBodies.state's ownership checks once per chunk run.
                // Neither plot nor terrain chunk references escape this sample.
                if (sl.isRemoved()) return null;
                if (plate == null || plate.getPos().x != (px >> 4) || plate.getPos().z != (pz >> 4)) {
                    var key = new ChunkPos(px >> 4, pz >> 4);
                    if (!plot.contains(key)) return null;
                    plate = plot.getChunk(plot.toLocal(key));
                    if (plate == null) return null;
                }
                var block = plate.getBlockState(pos.set(px, py, pz));
                if (block.isAir() || !fullCube(block.getCollisionShape(level, pos))) continue;
                if (py > box.minY()) {
                    var below = plate.getBlockState(pos.set(px, py - 1, pz));
                    if (!below.isAir()) continue;
                }
                double dx = px + .5 - body.comX(), dz = pz + .5 - body.comZ();
                double x = body.posX() + cos*dx - sin*dz;
                double z = body.posZ() + sin*dx + cos*dz;
                for (int gx = (int)Math.floor(x-half+.001); gx < x+half-.001; gx++) {
                    for (int gz = (int)Math.floor(z-half+.001); gz < z+half-.001; gz++) {
                        int cx = gx >> 4, cz = gz >> 4;
                        if (terrain == null || terrain.getPos().x != cx || terrain.getPos().z != cz) {
                            if (container.inBounds(cx, cz) && container.getPlot(cx, cz) != null) return null;
                            terrain = level.getChunkSource().getChunkNow(cx, cz);
                            if (terrain == null) return null;
                        }
                        var state = terrain.getBlockState(pos.set(gx, floorY, gz));
                        if (state.isAir() || !fullCube(state.getCollisionShape(level, pos))) continue;
                        if (!terrain.getBlockState(pos.set(gx, floorY + 1, gz)).getCollisionShape(level, pos).isEmpty()) continue;
                        patch.add(px, py, pz, gx, floorY, gz, floorY+1);
                    }
                }
            }
        }
        return patch;
    }

    // The canonical cube is already known. For every other shape retain the
    // engine's geometric test, including modded cubes and position-dependent shapes.
    private static boolean fullCube(VoxelShape shape) {
        return shape == Shapes.block() || Block.isShapeFullBlock(shape);
    }

    /** Preserve native identities. Only selected terrain cells need a synthetic material
     * lookup, and an abandoned scan leaves no partial entries for a later striker. */
    private void recordSelected(List<LoadCell> cells) {
        var pos = new BlockPos.MutableBlockPos();
        for (var c : cells) {
            if (TrueImpactBlockCallbackRegistry.hasContact(c.x(), c.y(), c.z())) continue;
            var chunk = level.getChunkSource().getChunkNow(c.x() >> 4, c.z() >> 4);
            if (chunk == null) continue;
            var state = chunk.getBlockState(pos.set(c.x(), c.y(), c.z()));
            if (!state.isAir()) {
                TrueImpactBlockCallbackRegistry.record(c.x(), c.y(), c.z(),
                    BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), 0);
            }
        }
    }
}
