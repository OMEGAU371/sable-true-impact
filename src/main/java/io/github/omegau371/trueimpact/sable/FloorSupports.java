package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

/** After clearCollisions returns, verify a horizontal support plane on the server thread.
 * The solver may represent an entire slab with just four corner manifolds. */
public final class FloorSupports implements SableImpactCapture.FloorLookup {
    private final ServerLevel level;
    // Enough for 64 simultaneous 39x13 hulls. Bound even malformed / sparse plots.
    private int remaining = 32768;

    public FloorSupports(ServerLevel level) {
        this.level = level;
    }

    @Override
    public FlatPatch sample(BodySnapshot body, int floorY) {
        if (!level.getServer().isSameThread() || remaining < 4) return null;
        var sl = DamageBodies.get(level, body.runtimeId());
        if (sl == null) return null;
        var box = sl.getPlot().getBoundingBox();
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
        var patch = new FlatPatch();
        remaining -= width * depth;
        for (int px = box.minX(); px <= box.maxX(); px++) {
            for (int pz = box.minZ(); pz <= box.maxZ(); pz++) {
                var block = DamageBodies.state(sl, pos.set(px, py, pz));
                if (block == null) return null;
                if (block.isAir() || !Block.isShapeFullBlock(block.getCollisionShape(level, pos))) continue;
                if (py > box.minY()) {
                    var below = DamageBodies.state(sl, pos.set(px, py - 1, pz));
                    if (below == null || !below.isAir()) continue;
                }
                double dx = px + .5 - body.comX(), dz = pz + .5 - body.comZ();
                double x = body.posX() + cos*dx - sin*dz;
                double z = body.posZ() + sin*dx + cos*dz;
                for (int gx = (int)Math.floor(x-half+.001); gx < x+half-.001; gx++) {
                    for (int gz = (int)Math.floor(z-half+.001); gz < z+half-.001; gz++) {
                        int cx = gx >> 4, cz = gz >> 4;
                        if (container.inBounds(cx, cz) && container.getPlot(cx, cz) != null) return null;
                        var chunk = level.getChunkSource().getChunkNow(cx, cz);
                        if (chunk == null) return null;
                        var state = chunk.getBlockState(pos.set(gx, floorY, gz));
                        if (state.isAir() || !Block.isShapeFullBlock(state.getCollisionShape(level, pos))) continue;
                        if (!chunk.getBlockState(pos.set(gx, floorY + 1, gz)).getCollisionShape(level, pos).isEmpty()) continue;
                        patch.add(px, py, pz, gx, floorY, gz, floorY+1);
                        if (TrueImpactBlockCallbackRegistry.at(gx, floorY, gz) == null) {
                            TrueImpactBlockCallbackRegistry.record(gx, floorY, gz,
                                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), 0);
                        }
                    }
                }
            }
        }
        return patch;
    }
}
