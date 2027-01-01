package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.GlueMotion.Box;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlueMotionTest {
    private static final Box ANCHOR = new Box(2, 3, 5, 3, 4, 6);
    private static final Box LEFT = new Box(-7, -5, -13, 3, 4, 6);
    private static final Box RIGHT = new Box(2, 3, 5, 13, 8, 12);
    private final GlueMotion motion = new GlueMotion();
    private final Object owner = new Object();

    @Test void firstSampleAndReentryAfterResetUseTheActualBounds() {
        assertEquals(LEFT, motion.chase(owner, LEFT, 1000));
        assertNotEquals(RIGHT, motion.chase(owner, RIGHT, 1016));
        motion.reset();
        assertEquals(ANCHOR, motion.chase(owner, ANCHOR, 1017));
    }

    @Test void switchingOwnersEvenWhenEqualDoesNotSweepBetweenCoordinateSpaces() {
        record Owner(int id) {}
        var first = new Owner(17);
        var second = new Owner(17);
        motion.chase(first, LEFT, 1000);
        assertNotEquals(RIGHT, motion.chase(first, RIGHT, 1016));
        assertEquals(RIGHT, motion.chase(second, RIGHT, 1032));
    }

    @Test void aLongPauseSnapsAndTheNextFrameStartsFromThatPosition() {
        motion.chase(owner, LEFT, 1000);
        assertNotEquals(ANCHOR, motion.chase(owner, ANCHOR, 1250));
        assertEquals(RIGHT, motion.chase(owner, RIGHT, 1501));
        var next = motion.chase(owner, LEFT, 1517);
        assertTrue(next.x1() > LEFT.x1() && next.x1() < RIGHT.x1());
    }

    @Test void repeatedTimestampDoesNotAdvanceAndClockRollbackResets() {
        motion.chase(owner, LEFT, 1000);
        var shown = motion.chase(owner, RIGHT, 1016);
        assertEquals(shown, motion.chase(owner, ANCHOR, 1016));
        assertEquals(ANCHOR, motion.chase(owner, ANCHOR, 1000));
    }

    @Test void allSixBoundsTravelAboutNinetyPercentInOneHundredMilliseconds() {
        motion.chase(owner, LEFT, 1000);
        var actual = motion.chase(owner, RIGHT, 1100);
        double[] from = bounds(LEFT), to = bounds(RIGHT), result = bounds(actual);
        for (int i = 0; i < 6; i++) {
            assertEquals(.9, (result[i] - from[i]) / (to[i] - from[i]), .035, "bound " + i);
        }
    }

    @Test void steadyAndUnevenFramesReachTheSameBoundsAfterEqualElapsedTime() {
        var once = sample(100);
        assertArrayEquals(once, sample(25, 50, 75, 100), 1e-8);
        assertArrayEquals(once, sample(7, 13, 29, 62, 67, 72, 94, 100), 1e-8);
    }

    @Test void crossingBackOverTheStartingBlockKeepsItsWholeCellInside() {
        motion.chase(owner, ANCHOR, 1000);
        for (int i = 1; i <= 24; i++) {
            var target = i <= 6 || i > 15 ? RIGHT : LEFT;
            var box = motion.chase(owner, target, 1000 + 16L * i);
            assertTrue(box.x0() <= ANCHOR.x0() && box.x1() >= ANCHOR.x1());
            assertTrue(box.y0() <= ANCHOR.y0() && box.y1() >= ANCHOR.y1());
            assertTrue(box.z0() <= ANCHOR.z0() && box.z1() >= ANCHOR.z1());
            assertTrue(box.x0() >= LEFT.x0() && box.x1() <= RIGHT.x1());
            assertTrue(box.y0() >= LEFT.y0() && box.y1() <= RIGHT.y1());
            assertTrue(box.z0() >= LEFT.z0() && box.z1() <= RIGHT.z1());
        }
    }

    @Test void farPlotCoordinatesKeepSubBlockMotionInBothDirections() {
        var local = new GlueMotion();
        double x = 29_900_000, z = -29_900_000;
        local.chase(owner, LEFT, 1000);
        motion.chase(owner, offset(LEFT, x, z), 1000);
        for (long time : new long[]{1016, 1033, 1066, 1100}) {
            var near = local.chase(owner, RIGHT, time);
            var far = motion.chase(owner, offset(RIGHT, x, z), time);
            assertArrayEquals(bounds(near), bounds(offset(far, -x, -z)), 1e-7);
        }
    }

    @Test void tinyResidualsEventuallySettleToExactBlockEdgesWithoutAPause() {
        var target = new Box(0, 0, 0, 3, 4, 6);
        motion.chase(owner, RIGHT, 1000);
        Box current = null;
        for (int i = 1; i <= 60; i++) current = motion.chase(owner, target, 1000 + 16L * i);
        assertEquals(target, current);
    }

    private double[] sample(int... elapsedMillis) {
        var path = new GlueMotion();
        var box = path.chase(owner, LEFT, 1000);
        for (int elapsed : elapsedMillis) box = path.chase(owner, RIGHT, 1000 + elapsed);
        return bounds(box);
    }

    private static Box offset(Box b, double dx, double dz) {
        return new Box(b.x0() + dx, b.y0(), b.z0() + dz, b.x1() + dx, b.y1(), b.z1() + dz);
    }

    private static double[] bounds(Box b) {
        return new double[]{b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1()};
    }
}
