package io.github.omegau371.trueimpact.physics;

/** World-space centre, and velocities before the solver stopped the body. SI units. */
public record RigidMotion(double x, double y, double z, double vx, double vy, double vz,
                          double wx, double wy, double wz) {
    public FragmentMotion at(double px, double py, double pz) {
        // Subtract in double precision before converting a velocity to wire floats.
        double rx = px - x, ry = py - y, rz = pz - z;
        return new FragmentMotion(vx + wy * rz - wz * ry, vy + wz * rx - wx * rz, vz + wx * ry - wy * rx);
    }
}
