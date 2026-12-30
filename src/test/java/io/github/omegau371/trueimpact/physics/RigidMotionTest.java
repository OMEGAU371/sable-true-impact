package io.github.omegau371.trueimpact.physics;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RigidMotionTest {
    @Test void spinUsesLeverArmNotWorldPosition() {
        for (double x : new double[]{0, -27_000_000.25, 27_000_000.25}) {
            var beam = new RigidMotion(x, 60, x, 1, -1, 2, 0, 2.3, 0);
            assertEquals(-14.1, beam.at(x+7, 60, x).z(), 1e-9);
            assertEquals(18.1, beam.at(x-7, 60, x).z(), 1e-9);
            assertEquals(new FragmentMotion(1, -1, 2), beam.at(x, 60, x));
        }
    }

    @Test void rotationAddsNoRadialSpeed() {
        var spin = new RigidMotion(0, 0, 0, 0, 0, 0, -4, 5, 6);
        for (int x=-8; x<=8; x++) for (int y=-8; y<=8; y++) for (int z=-8; z<=8; z++) {
            var v = spin.at(x, y, z);
            assertEquals(0, x*v.x()+y*v.y()+z*v.z(), 1e-9);
        }
    }
}
