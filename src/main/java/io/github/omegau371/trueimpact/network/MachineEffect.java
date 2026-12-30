package io.github.omegau371.trueimpact.network;

import java.util.function.UnaryOperator;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** World angular velocity in radians/tick and, when known, the unit direction of flow.
 * The block's bulk motion is already carried by ImpactBurst. */
public record MachineEffect(float wx, float wy, float wz, ResourceLocation fluid, float fx, float fy, float fz, Vec3 belt) {
    public static final MachineEffect NONE = new MachineEffect(0, 0, 0, null, 0, 0, 0, Vec3.ZERO);

    public static MachineEffect world(CreateBreakState sample, Vec3 belt, UnaryOperator<Vec3> rotate) {
        boolean spinning = sample.axis() != null && sample.rpm() != 0 && Float.isFinite(sample.rpm());
        if (!spinning && sample.fluid() == null && belt == Vec3.ZERO) return NONE;
        var w = spinning ? rotate.apply(Vec3.atLowerCornerOf(Direction.fromAxisAndDirection(
            sample.axis(), Direction.AxisDirection.POSITIVE).getNormal())).scale(sample.rpm() * (Math.TAU / 1200)) : Vec3.ZERO;
        var f = sample.fluid() != null && sample.flow() != null
            ? rotate.apply(Vec3.atLowerCornerOf(sample.flow().getNormal())) : Vec3.ZERO;
        var result = new MachineEffect((float)w.x, (float)w.y, (float)w.z, sample.fluid(), (float)f.x, (float)f.y, (float)f.z,
            belt == Vec3.ZERO ? belt : rotate.apply(belt));
        return result.valid() ? result : NONE;
    }

    boolean valid() {
        return belt.lengthSqr() <= 4 && Float.isFinite(wx*wx + wy*wy + wz*wz) && fx*fx + fy*fy + fz*fz <= 1.001F;
    }
}
