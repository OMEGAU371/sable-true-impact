package io.github.omegau371.trueimpact.sable;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SupportPatchTest {
    private final SupportPatch patch = new SupportPatch();
    private static final double EPS = 1.0e-9;

    private void flat(double x, double y, double z) {
        patch.set(x, y, z, 1, 0, 0, 0, 0, 1);
    }

    @Test void gapAndPenetrationRequireNearContact() {
        flat(0, 40, 0);
        assertEquals(1, patch.areaOn(0, 40, 0, 1, 1), EPS);
        assertEquals(1, patch.areaOn(0, 39.99, 0, 1, 1), EPS);
        assertEquals(1, patch.areaOn(0, 40.04, 0, 1, 1), EPS);
        assertEquals(0, patch.areaOn(0, 39.9, 0, 1, 1), EPS);
        assertEquals(0, patch.areaOn(0, 40.25, 0, 1, 1), EPS);
    }

    @Test void slabOrPostUsesActualTopAndFootprint() {
        flat(2, 40.5, 3);
        assertEquals(0, patch.areaOn(2, 40, 3, 3, 4), EPS);
        assertEquals(1, patch.areaOn(2, 40.5, 3, 3, 4), EPS);
        assertEquals(0.0625, patch.areaOn(2.375, 40.5, 3.375, 2.625, 3.625), EPS);
        patch.set(2.25, 40.5, 3, 0.5, 0, 0, 0, 0, 1);
        assertEquals(0.5, patch.areaOn(2, 40.5, 3, 3, 4), EPS);
    }

    @Test void sideWallAndEdgeTouchDoNotCarryWeight() {
        flat(0, 40, 0);
        assertEquals(0, patch.areaOn(1, 40, 0, 2, 1), EPS);
        assertEquals(0, patch.areaOn(-1, 40, -1, 0, 0), EPS);
        assertEquals(0, patch.areaOn(0.98, 41, 0, 2, 1), EPS);
        assertEquals(0, SupportPatch.fraction(patch.areaOn(0.999, 40, 0, 2, 1), 1), EPS);
        assertEquals(1.0 / 256, SupportPatch.fraction(1.0 / 256, 1), EPS);
    }

    @Test void yawRejectsEmptyCornerOfTheBoundingBox() {
        double s = Math.sqrt(0.5);
        patch.set(0, 40, -s, s, 0, s, -s, 0, s);
        assertEquals(0, patch.areaOn(0.4, 40, 0.4, 1, 1), EPS);
        assertEquals(0.25, patch.areaOn(0, 40, 0, 1, 1), EPS);
        assertEquals(1, patch.areaOn(-1, 40, -1, 1, 1), EPS);
    }

    @Test void tiltedFaceOnlyCountsThePortionThatCanTouch() {
        patch.set(0, 10, 0, 1, 0.0625, 0, 0, 0, 1);
        assertEquals(0.5, patch.areaOn(0, 10, 0, 1, 1), EPS);
        assertEquals(0, patch.areaOn(0.5, 10, 0, 1, 1), EPS);
        assertEquals(0.25, patch.areaOn(0.25, 10, 0, 1, 1), EPS);
    }

    @Test void farCoordinatesPreserveContactAreaAcrossCellBoundaries() {
        double x = 29_900_000, z = -29_900_000;
        flat(x + 0.25, -10, z + 0.5);
        assertEquals(0.375, patch.areaOn(x, -10, z, x + 1, z + 1), EPS);
        assertEquals(0.125, patch.areaOn(x + 1, -10, z, x + 2, z + 1), EPS);
        assertEquals(0.5, patch.areaOn(x, -10, z + 1, x + 2, z + 2), EPS);
    }

    @Test void adjacentSupportsConserveAreaAtEveryYaw() {
        for (int degree = 0; degree < 360; degree++) {
            double sin = Math.sin(Math.toRadians(degree)), cos = Math.cos(Math.toRadians(degree));
            patch.set(0.21, 0, -0.37, cos, 0, sin, -sin, 0, cos);
            double total = 0;
            for (int x = -2; x <= 1; x++) {
                for (int z = -2; z <= 1; z++) total += patch.areaOn(x, 0, z, x + 1, z + 1);
            }
            assertEquals(1.0, total, EPS, "yaw=" + degree);
        }
    }

    @Test void contactDoesNotPersistAcrossSamples() {
        flat(0, 2, 0);
        assertEquals(1, patch.areaOn(0, 2, 0, 1, 1), EPS);
        flat(0, 4, 0);
        assertEquals(0, patch.areaOn(0, 2, 0, 1, 1), EPS);
        assertEquals(1, patch.areaOn(0, 4, 0, 1, 1), EPS);
        assertEquals(1, SupportPatch.fraction(1.001, 1), EPS);
        assertEquals(0, SupportPatch.fraction(Double.NaN, 1), EPS);
    }
}
