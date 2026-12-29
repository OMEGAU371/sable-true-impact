package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;

/** Per-scan support lookup for near-upright Sable bodies on loaded, static terrain. */
public final class TerrainSupport {
    private static final double MIN_UP = Math.cos(Math.toRadians(5));
    private static final double MAX_TERRAIN_HEIGHT = 1.5; // fences and walls
    private final ServerLevel level;
    private final ServerLevelPlot plot;
    private final SubLevelContainer container;
    private final BlockPos center;
    private final Vector3d origin, right, up, forward;
    private final double projectedArea;
    private final SupportPatch patch = new SupportPatch();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private boolean complete = true;
    private LevelChunk lastChunk;
    private int boxesLeft = 32768;

    private TerrainSupport(ServerLevel level, ServerSubLevel sl) {
        this.level = level;
        this.plot = sl.getPlot();
        this.container = SubLevelContainer.getContainer(level);
        this.center = plot.getCenterBlock();
        var pose = sl.logicalPose();
        // Sable subtracts the rotation point in plot space before rotating. Do this
        // once in double precision; only small local offsets enter the inner loop.
        origin = pose.transformPosition(new Vector3d(center.getX(), center.getY(), center.getZ()));
        right = pose.transformNormal(new Vector3d(1, 0, 0));
        up = pose.transformNormal(new Vector3d(0, 1, 0));
        forward = pose.transformNormal(new Vector3d(0, 0, 1));
        projectedArea = Math.abs(right.x * forward.z - right.z * forward.x);
    }

    public static TerrainSupport capture(ServerLevel level, ServerSubLevel sl) {
        if (sl.isRemoved() || sl.getLevel() != level) return null;
        var scan = new TerrainSupport(level, sl);
        if (scan.container == null || !scan.origin.isFinite() || !(scan.up.y / scan.up.length() >= MIN_UP)
                || !(scan.projectedArea > 0.01) || !(scan.right.lengthSquared() <= 16)
                || !(scan.forward.lengthSquared() <= 16) || !(scan.up.lengthSquared() <= 16)) return null;
        return scan;
    }

    /** Incomplete observations must never be interpreted as removal of a support. */
    public boolean complete() {
        return complete;
    }

    public boolean supported(int x, int y, int z) {
        return supportFraction(x, y, z) > 0;
    }

    public double supportFraction(int x, int y, int z) {
        BlockPos pos = center.offset(x, y, z);
        var chunk = plot.getChunk(plot.toLocal(new ChunkPos(pos)));
        if (chunk == null) {
            complete = false;
            return 0;
        }
        return supportFraction(x, y, z, chunk.getBlockState(pos).getCollisionShape(level, pos));
    }

    /** Shape is block-local, with (x,y,z) relative to the plot's centre block. */
    public double supportFraction(int x, int y, int z, VoxelShape shape) {
        if (!complete || shape.isEmpty()) return 0;
        double area = 0;
        if (shape == Shapes.block()) {
            area = lowerFace(x, y, z, 1, 1);
        } else {
            for (var box : shape.toAabbs()) {
                area += lowerFace(x + box.minX, y + box.minY, z + box.minZ,
                    box.maxX - box.minX, box.maxZ - box.minZ);
                if (!complete) return 0;
            }
        }
        return SupportPatch.fraction(area, projectedArea);
    }

    private double lowerFace(double x, double y, double z, double width, double depth) {
        if (--boxesLeft < 0 || !(width > 0 && width <= 4 && depth > 0 && depth <= 4)) {
            complete = false;
            return 0;
        }
        patch.set(origin.x + x * right.x + y * up.x + z * forward.x,
                  origin.y + x * right.y + y * up.y + z * forward.y,
                  origin.z + x * right.z + y * up.z + z * forward.z,
                  right.x * width, right.y * width, right.z * width,
                  forward.x * depth, forward.y * depth, forward.z * depth);

        // Bound coordinates before narrowing to int, including malformed collision boxes.
        if (!(patch.minX >= -30_000_000 && patch.maxX <= 30_000_000
                && patch.minZ >= -30_000_000 && patch.maxZ <= 30_000_000
                && patch.minY >= -30_000_000 && patch.maxY <= 30_000_000)) {
            complete = false;
            return 0;
        }
        if (patch.minY > level.getMaxBuildHeight() + 1 || patch.maxY < level.getMinBuildHeight() - 1) return 0;
        int bottom = (int)Math.ceil(patch.minY - SupportPatch.GAP - MAX_TERRAIN_HEIGHT);
        int top = (int)Math.floor(patch.maxY + SupportPatch.PENETRATION);
        double area = 0;
        for (int bx = (int)Math.floor(patch.minX); bx < patch.maxX; bx++) {
            for (int bz = (int)Math.floor(patch.minZ); bz < patch.maxZ; bz++) {
                int cx = bx >> 4, cz = bz >> 4;
                if (lastChunk == null || lastChunk.getPos().x != cx || lastChunk.getPos().z != cz) {
                    // Never treat the hidden storage plot of a moving body as static terrain.
                    if (container.inBounds(cx, cz) && container.getPlot(cx, cz) != null) {
                        complete = false;
                        return 0;
                    }
                    lastChunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (lastChunk == null) {
                        complete = false;
                        return 0;
                    }
                }
                for (int by = bottom; by <= top; by++) {
                    cursor.set(bx, by, bz);
                    var state = lastChunk.getBlockState(cursor);
                    if (state.isAir()) continue;
                    var terrain = state.getCollisionShape(level, cursor);
                    if (terrain.isEmpty()) continue; // includes uncontained fluids
                    if (terrain == Shapes.block()) {
                        area += patch.areaOn(bx, by + 1, bz, bx + 1, bz + 1);
                    } else {
                        for (var box : terrain.toAabbs()) {
                            if (--boxesLeft < 0) {
                                complete = false;
                                return 0;
                            }
                            area += patch.areaOn(bx + box.minX, by + box.maxY, bz + box.minZ,
                                                 bx + box.maxX, bz + box.maxZ);
                        }
                    }
                }
            }
        }
        return Math.min(area, projectedArea * width * depth);
    }
}
