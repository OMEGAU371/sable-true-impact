package io.github.omegau371.trueimpact.sable;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImpactSweepTest {
    private static ImpactSweep projectile(double z, double speed) {
        return new ImpactSweep(-1.5, 2, z - 2.5, 1.5, 5, z + 2.5, 0, 0, speed / 20, 0);
    }

    @Test void launchUsesCurrentMotionAndFailedReadsNeverReuseAPreviousTick() {
        var motion = new ImpactSweep.Motion();
        motion.reset(1);
        motion.put(0, 0, 0, 0, 0);
        assertFalse(motion.needsSweep(2));
        motion.reset(1);
        motion.put(0, 0, 0, -39, 0);
        assertTrue(motion.needsSweep(2));
        assertEquals(5, motion.sweep(0, -1, 2, 0.68, 1, 5, 5.68).terrainSteps(2));
        motion.reset(1);
        assertFalse(motion.valid(0));
        motion.put(0, Double.NaN, 0, 0, 0);
        assertFalse(motion.valid(0));
        assertFalse(motion.needsSweep(2));
    }

    @Test void lowSpeedGateUsesTwoDifferentBodiesAndIncludesSpin() {
        var motion = new ImpactSweep.Motion();
        motion.reset(3);
        motion.put(0, 0, 0, 14, 0);
        motion.put(1, 0, 0, 0, 2);
        assertFalse(motion.needsSweep(2));
        motion.put(2, 0, 0, 0, 3);
        assertTrue(motion.needsSweep(2));
    }

    @Test void stampsReachOneBlockWallFromEitherDirection() {
        var forward = projectile(-3.18, 39);
        var reverse = projectile(3.18, -39);
        assertEquals(5, forward.terrainSteps(2));
        assertEquals(5, reverse.terrainSteps(2));
        assertEquals(1.27, forward.front(), 1e-9);
        assertEquals(-1.27, reverse.back(), 1e-9);
        assertTrue(projectile(-5.1, 39).front() < 0);
    }

    @Test void onlyRaiseTheConfiguredCountAndLimitExtraWork() {
        assertEquals(2, projectile(0, 0).terrainSteps(2));
        assertEquals(2, projectile(0, 16).terrainSteps(2));
        assertEquals(3, projectile(0, 16.1).terrainSteps(2));
        assertEquals(7, projectile(0, 39).terrainSteps(7));
        assertEquals(10, projectile(0, -500).terrainSteps(2));
        assertEquals(12, projectile(0, 500).terrainSteps(12));
    }

    @Test void relativeMotionFindsOpposingSlowBodiesButSkipsConvoysAndMisses() {
        var a = projectile(0, 15);
        var b = projectile(6, -15);
        assertEquals(2, a.terrainSteps(2));
        assertEquals(4, a.pairSteps(2, b));
        assertEquals(4, b.pairSteps(2, a));
        assertEquals(2, a.pairSteps(2, projectile(8, -15)));
        assertEquals(2, a.pairSteps(2, projectile(6, 40)));
        assertEquals(2, projectile(0, 39).pairSteps(2, projectile(5.1, 39)));
        assertEquals(2, a.pairSteps(2, new ImpactSweep(2, 2, 4, 5, 5, 9, 0, 0, -1, 0)));
    }

    @Test void spinningBeamExtendsReachOnAllAxesAndCanHitStationaryBody() {
        var beam = new ImpactSweep(-6, 3, -1, 6, 5, 1, 0, 0, 0, 1.5);
        assertEquals(-7.5, beam.left());
        assertEquals(7.5, beam.right());
        assertEquals(1.5, beam.bottom());
        assertEquals(6.5, beam.top());
        assertEquals(4, beam.terrainSteps(2));
        assertEquals(4, beam.pairSteps(2, projectile(4, 0)));
    }
}
