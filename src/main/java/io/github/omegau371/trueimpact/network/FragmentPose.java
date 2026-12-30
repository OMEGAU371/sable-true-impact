package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.function.UnaryOperator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The physical block can wear a different material. Only its state and orientation are needed by the client. */
public record FragmentPose(BlockState shape, Vec3 right, Vec3 up) {
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0);
    public static final FragmentPose IDENTITY = new FragmentPose(null, X, Y);

    static FragmentPose capture(BlockState actual, BlockState material, UnaryOperator<Vec3> transform) {
        BlockState shape = actual == material || actual.isAir() ? null : actual;
        Vec3 x = transform.apply(X), y = transform.apply(Y);
        if (x.distanceToSqr(X) + y.distanceToSqr(Y) < 1e-12) return shape == null ? IDENTITY : new FragmentPose(shape, X, Y);
        var result = new FragmentPose(shape, x, y);
        return result.valid() ? result : IDENTITY;
    }

    public FragmentMotion rotate(FragmentMotion r) {
        if (this == IDENTITY) return r;
        var z = right.cross(up);
        return new FragmentMotion(r.x()*right.x + r.y()*up.x + r.z()*z.x,
            r.x()*right.y + r.y()*up.y + r.z()*z.y, r.x()*right.z + r.y()*up.z + r.z()*z.z);
    }

    boolean valid() {
        return this == IDENTITY || (shape == null || !shape.isAir()) && Math.abs(1 - right.lengthSqr()) < 0.001
            && Math.abs(1 - up.lengthSqr()) < 0.001 && Math.abs(right.dot(up)) < 0.001;
    }
}
