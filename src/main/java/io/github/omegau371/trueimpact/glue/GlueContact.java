package io.github.omegau371.trueimpact.glue;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import io.github.omegau371.trueimpact.stress.JointShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Coordinates are always absolute terrain or plot positions. Never load a missing chunk to test a joint. */
public final class GlueContact {
    private GlueContact() {}

    public static Vec3 worldCenter(ServerLevel level, BlockPos pos) {
        var body = DistInfo.isSableLoaded() ? DamageBodies.containing(level, pos) : null;
        return body == null ? Vec3.atCenterOf(pos) : DamageBodies.worldCenter(body, pos);
    }

    public static boolean loaded(ServerLevel level, BlockPos pos) {
        return state(level, DistInfo.isSableLoaded() ? DamageBodies.containing(level, pos) : null, pos) != null;
    }

    private static BlockState state(ServerLevel level, ServerSubLevel body, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return null;
        if (body != null) return DamageBodies.state(body, pos);
        if (!level.isInWorldBounds(pos)) return null;
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    public static boolean touches(ServerLevel level, BlockPos pos, Direction face) {
        var other = pos.relative(face);
        var body = DistInfo.isSableLoaded() ? DamageBodies.containing(level, pos) : null;
        if (DistInfo.isSableLoaded() && body != DamageBodies.containing(level, other)) return false;
        var a = state(level, body, pos);
        if (a == null || a.isAir()) return false;
        var b = state(level, body, other);
        if (b == null || b.isAir()) return false;
        var first = a.getCollisionShape(level, pos);
        if (first.isEmpty()) return false;
        var second = b.getCollisionShape(level, other);
        if (second.isEmpty()) return false;
        boolean forward = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return JointShape.touches(shape(forward ? first : second), shape(forward ? second : first),
                face.getAxis().ordinal());
    }

    public static JointShape shape(VoxelShape shape) {
        if (shape == Shapes.block()) return JointShape.FULL;
        var builder = new JointShape.Builder();
        shape.forAllBoxes(builder::add);
        return builder.build();
    }
}
