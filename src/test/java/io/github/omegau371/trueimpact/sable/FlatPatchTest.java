package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.observation.BodyType;
import io.github.omegau371.trueimpact.observation.SnapshotPhase;
import io.github.omegau371.trueimpact.physics.LoadCell;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlatPatchTest {
    private static final int PX = 20481032, PZ = 20675592;
    private static final double[] FALL = {0, -10, 0, 0, 0, 0};
    private static final double EPS = 1e-12;

    private static BodySnapshot body(double x, double z, double yaw, double tilt, double bias) {
        // Moving the local mass centre also moves its world pose, leaving the plate in place.
        return new BodySnapshot(42, 3, SnapshotPhase.POST_STEP, BodyType.ACTIVE_SUBLEVEL, 1,
            500, true, PX + 0.5 + bias, 128.5, PZ + 0.5,
            x + 0.5 + bias, 50.5, z + 0.5,
            Math.sin(tilt / 2), Math.sin(yaw / 2), 0, Math.cos(tilt / 2) * Math.cos(yaw / 2),
            0, 0, 0, PX, 128, PZ, true, 0, 0, 0, 0, 0, 0);
    }

    private record Pair(int u, int v, int x, int z) {
        void addTo(FlatPatch patch) {
            patch.add(PX + u, 128, PZ + v, x, 49, z, 50);
        }
    }

    private static List<Pair> grid(int x, int z, int radius) {
        var cells = new ArrayList<Pair>();
        for (int u = -radius; u <= radius; u++) for (int v = -radius; v <= radius; v++) {
            cells.add(new Pair(u, v, x + u, z + v));
        }
        return cells;
    }

    private static FlatPatch patch(List<Pair> pairs) {
        var patch = new FlatPatch();
        pairs.forEach(p -> p.addTo(patch));
        return patch;
    }

    private static double sum(List<LoadCell> cells) {
        return cells.stream().mapToDouble(LoadCell::fraction).sum();
    }

    private static void same(List<LoadCell> a, List<LoadCell> b, int dx, int dz) {
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            var left = a.get(i);
            var right = b.get(i);
            assertEquals(left.x() + dx, right.x());
            assertEquals(left.y(), right.y());
            assertEquals(left.z() + dz, right.z());
            assertEquals(left.fraction(), right.fraction(), EPS);
        }
    }

    private static void centred(List<LoadCell> cells, int x, int y, int z) {
        assertEquals(25, cells.size());
        assertEquals(1, sum(cells), EPS);
        assertEquals(x, cells.getFirst().x());
        assertEquals(y, cells.getFirst().y());
        assertEquals(z, cells.getFirst().z());
        assertTrue(cells.getFirst().fraction() > cells.get(1).fraction());
        for (int i = 1; i < cells.size(); i++) {
            assertTrue(cells.get(i).fraction() > 0);
            assertTrue(cells.get(i).fraction() <= cells.get(i-1).fraction() + EPS);
        }
        assertEquals(3 * cells.getLast().fraction(), cells.getFirst().fraction(), EPS);
    }

    @Test void bothSidesPreferTheCentreRegardlessOfFirstCornerAndWorldTranslation() {
        var near = patch(grid(0, 0, 2)).resolve(body(0, 0, 0, 0, 0), FALL, 64);
        assertNotNull(near);
        centred(near.plate(), 0, 0, 0);
        centred(near.ground(), 0, 49, 0);
        int x = -29_000_000, z = 29_000_000;
        var far = patch(grid(x, z, 2)).resolve(body(x, z, 0, 0, 0), FALL, 64);
        assertNotNull(far);
        same(near.plate(), far.plate(), 0, 0);
        same(near.ground(), far.ground(), x, z);
    }

    @Test void fractionalTranslationSpreadsGroundLoadWithoutDuplicatingPlateWork() {
        var pairs = grid(0, 0, 2);
        pairs.addAll(grid(1, 0, 2));
        var loads = patch(pairs).resolve(body(0.25, 0, 0, 0, 0), FALL, 64);
        assertNotNull(loads);
        centred(loads.plate(), 0, 0, 0);
        assertEquals(30, loads.ground().size());
        assertEquals(1, sum(loads.ground()), EPS);
        double left = loads.ground().stream().filter(c -> c.x() == -2).mapToDouble(LoadCell::fraction).sum();
        double right = loads.ground().stream().filter(c -> c.x() == 3).mapToDouble(LoadCell::fraction).sum();
        assertTrue(left > right && right > 0);
    }

    @Test void yawKeepsThePatchWhileProjectingTheLocalLongAxisOntoWorldZ() {
        var pairs = new ArrayList<Pair>();
        for (int u = -3; u <= 3; u++) for (int v = -1; v <= 1; v++) {
            pairs.add(new Pair(u, v, 10 + v, -20 - u));
        }
        var loads = patch(pairs).resolve(body(10, -20, Math.PI / 2, 0, 0), FALL, 64);
        assertNotNull(loads);
        assertEquals(21, loads.plate().size());
        assertEquals(21, loads.ground().size());
        assertTrue(loads.plate().stream().allMatch(c -> Math.abs(c.z()) <= 1));
        assertTrue(loads.ground().stream().allMatch(c -> Math.abs(c.x() - 10) <= 1));
        assertEquals(1, sum(loads.plate()), EPS);
        assertEquals(1, sum(loads.ground()), EPS);
    }

    @Test void aRotatedSquareDoesNotLoadEmptyCornersOfItsBoundingBox() {
        var patch = new FlatPatch();
        for (int u = -1; u <= 1; u++) for (int v = -1; v <= 1; v++) {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                new Pair(u, v, x, z).addTo(patch);
            }
        }
        var loads = patch.resolve(body(0, 0, Math.PI / 4, 0, 0), FALL, 64);
        assertNotNull(loads);
        assertEquals(9, loads.plate().size());
        assertTrue(loads.ground().stream().noneMatch(c -> Math.abs(c.x()) == 2 && Math.abs(c.z()) == 2));
        assertTrue(loads.ground().stream().anyMatch(c -> c.x() == 2 && c.z() == 0));
        assertEquals(1, sum(loads.plate()), EPS);
        assertEquals(1, sum(loads.ground()), EPS);
    }

    @Test void twinRailsCarryTheLoadWithoutFillingTheUnsupportedCentre() {
        var pairs = grid(0, 0, 3);
        pairs.removeIf(p -> Math.abs(p.u) != 2);
        var loads = patch(pairs).resolve(body(0, 0, 0, 0, 0), FALL, 64);
        assertNotNull(loads);
        for (var cells : List.of(loads.plate(), loads.ground())) {
            assertEquals(14, cells.size());
            assertEquals(1, sum(cells), EPS);
            assertTrue(cells.stream().allMatch(c -> Math.abs(c.x()) == 2));
            assertEquals(0, cells.getFirst().z());
            assertEquals(cells.getFirst().fraction(), cells.get(1).fraction(), EPS);
        }
    }

    @Test void aSmallOffsetDoesNotPairOppositeRails() {
        var pairs = grid(0, 0, 4);
        pairs.removeIf(p -> Math.abs(p.u) != 3);
        var loads = patch(pairs).resolve(body(-0.002, 0, 0, 0, 0), FALL, 64);
        assertNotNull(loads);
        assertEquals(18, loads.ground().size());
        for (var cell : loads.ground()) {
            assertEquals(cell.x() + PX, cell.otherX());
            assertEquals(cell.z() + PZ, cell.otherZ());
        }
        for (var cell : loads.plate()) {
            assertEquals(cell.x(), cell.otherX());
            assertEquals(cell.z(), cell.otherZ());
            assertEquals(49, cell.otherY());
        }
    }

    @Test void offsetMassMovesThePeakOnBothSidesWithoutMovingTheGeometry() {
        var loads = patch(grid(0, 0, 2)).resolve(body(0, 0, 0, 0, 1), FALL, 64);
        assertNotNull(loads);
        for (var cells : List.of(loads.plate(), loads.ground())) {
            assertEquals(1, cells.getFirst().x());
            assertEquals(0, cells.getFirst().z());
            assertEquals(25, cells.size());
            assertEquals(1, sum(cells), EPS);
        }
    }

    @Test void repeatedSubstepsAndShuffledCornersDoNotAmplifyBudgetLimitedLoads() {
        var pairs = grid(0, 0, 7);
        var body = body(0, 0, 0, 0, 0);
        var full = patch(pairs).resolve(body, FALL, 512);
        assertNotNull(full);
        assertEquals(225, full.plate().size());
        assertEquals(1, sum(full.plate()), EPS);
        assertEquals(1, sum(full.ground()), EPS);
        pairs.addAll(grid(0, 0, 7));
        for (int i = 0; i < 20; i++) {
            Collections.shuffle(pairs, new Random(719 + i));
            var limited = patch(pairs).resolve(body, FALL, 17);
            assertNotNull(limited);
            same(full.plate().subList(0, 17), limited.plate(), 0, 0);
            same(full.ground().subList(0, 17), limited.ground(), 0, 0);
            assertTrue(sum(limited.plate()) < 1 && sum(limited.ground()) < 1);
        }
    }

    @Test void largeFleetUsesOnlyTheDominantPartnersAndNeverLeaksIntoTheNextHull() {
        var selected = new ArrayList<LoadCell>();
        var first = new FlatPatch(39 * 13, selected::addAll);
        for (int x = -19; x <= 19; x++) for (int z = -6; z <= 6; z++) {
            new Pair(x, z, x, z).addTo(first);
        }
        var hull = body(0, 0, 0, 0, 0);
        var loads = first.resolve(hull, FALL, 256 / 45);
        assertNotNull(loads);
        assertEquals(List.of(0, -1, 0, 0, 1), loads.ground().stream().map(LoadCell::x).toList());
        assertEquals(List.of(0, 0, -1, 1, 0), loads.ground().stream().map(LoadCell::z).toList());
        assertEquals(5, selected.size());
        assertEquals(selected, loads.ground());
        assertEquals(5, loads.plate().size());
        var second = patch(grid(3500, -40, 1)).resolve(body(3500, -40, 0, 0, 0), FALL, 64);
        assertNotNull(second);
        assertEquals(9, second.ground().size());
        assertEquals(1, sum(second.ground()), EPS);
        assertEquals(3500, second.ground().getFirst().x());
        var full = first.resolve(hull, FALL, 507);
        assertNotNull(full);
        assertEquals(507, full.ground().size());
        assertEquals(1, sum(full.ground()), EPS);
        same(loads.ground(), full.ground().subList(0, 5), 0, 0);
        same(loads.plate(), full.plate().subList(0, 5), 0, 0);
    }

    @Test void reusedPairTableMatchesFreshLoadsExactlyAndKeepsPriorResults() {
        var selected = new ArrayList<List<LoadCell>>();
        var reused = new FlatPatch(39 * 13, selected::add);
        var hull = body(0, 0, 0, 0, 0);
        for (int x = -19; x <= 19; x++) for (int z = -6; z <= 6; z++) {
            new Pair(x, z, x, z).addTo(reused);
        }
        var first = reused.resolve(hull, FALL, 5);
        assertNotNull(first);
        var saved = new ArrayList<>(first.ground());

        assertTrue(reused.resetFor(39 * 13));
        new Pair(0, 0, 0, 0).addTo(reused);
        assertNull(reused.resolve(hull, FALL, 5));
        assertEquals(1, selected.size());

        int x = -29_000_000, z = 29_000_000;
        var shifted = body(x + .24, z + .11, .045, 0, 0);
        var pairs = grid(x, z, 4);
        pairs.addAll(grid(x + 1, z, 4));
        pairs.addAll(grid(x, z + 1, 4));
        assertTrue(reused.resetFor(39 * 13));
        var fresh = new FlatPatch(39 * 13, null);
        for (var pair : pairs) {
            pair.addTo(reused);
            pair.addTo(fresh);
        }
        var next = reused.resolve(shifted, FALL, 23);
        assertNotNull(next);
        assertEquals(fresh.resolve(shifted, FALL, 23), next);
        assertEquals(List.of(saved, next.ground()), selected);
        assertEquals(saved, first.ground());
    }

    @Test void incompatibleOrGrownPairTablesAreDiscarded() {
        var patch = new FlatPatch(9, null);
        grid(0, 0, 1).forEach(pair -> pair.addTo(patch));
        assertFalse(patch.resetFor(39 * 13));
        // Fractional translation can grow a table even with the same plot bounds.
        grid(1, 0, 1).forEach(pair -> pair.addTo(patch));
        assertFalse(patch.resetFor(9));
    }

    @Test void abandonedOrOverfullPatchesDoNotRegisterAnyFloorMaterials() {
        var patch = new FlatPatch(39 * 13, hits -> fail("Unverified floor material"));
        var hull = body(0, 0, 0, 0, 0);
        for (int x = 0; x < 39; x++) new Pair(x, 0, x, 0).addTo(patch);
        assertNull(patch.resolve(hull, FALL, 5));
        for (int x = 0; x < 100; x++) for (int z = 0; z < 100; z++) {
            new Pair(x, z, x, z).addTo(patch);
        }
        assertNull(patch.resolve(hull, FALL, 5));
    }

    @Test void tippingGlancingAndMovingAwayKeepTheMeasuredPoint() {
        var patch = patch(grid(0, 0, 2));
        var flat = body(0, 0, 0, 0, 0);
        assertNull(patch.resolve(body(0, 0, 0, Math.toRadians(2), 0), FALL, 64));
        assertNull(patch.resolve(flat, new double[]{0, -10, 0, 0.5, 0, 0}, 64));
        assertNull(patch.resolve(flat, new double[]{0, -10, 0, 0, 0, -0.5}, 64));
        assertNull(patch.resolve(flat, new double[]{12, -10, 0}, 64));
        assertNull(patch.resolve(flat, new double[]{0, 10, 0}, 64));
        assertNull(patch.resolve(flat, null, 64));
        var edge = grid(0, 0, 3);
        edge.removeIf(p -> p.u != 0);
        assertNull(patch(edge).resolve(flat, FALL, 64));
        assertNull(patch(grid(0, 0, 0)).resolve(flat, FALL, 64));
    }
}
