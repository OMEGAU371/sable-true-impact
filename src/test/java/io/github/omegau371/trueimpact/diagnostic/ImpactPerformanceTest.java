package io.github.omegau371.trueimpact.diagnostic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ImpactPerformanceTest {
    private static final long MS = 1_000_000L;

    @BeforeEach
    @AfterEach
    void reset() {
        ImpactPerformance.clear();
    }

    @Test void selfWeightScanCountersAreSeparateAndExpireWithTheWindow() {
        ImpactPerformance.beginTick(0);
        ImpactPerformance.staticScan(12);
        ImpactPerformance.staticScan(29);
        ImpactPerformance.beginDamage(1);
        ImpactPerformance.finishTick(3);
        var snapshot = ImpactPerformance.snapshot();
        assertEquals(2, snapshot.staticScans());
        assertEquals(41, snapshot.staticCells());
        assertEquals(41, snapshot.peakStaticCells());
        assertEquals(0, snapshot.shearScans());
        for (int i = 0; i < 200; i++) tick(10, 4);
        assertEquals(0, ImpactPerformance.snapshot().staticScans());
    }

    private static void tick(long total, long post) {
        ImpactPerformance.beginTick(0);
        ImpactPerformance.beginDamage(total - post);
        ImpactPerformance.finishTick(total);
    }

    @Test
    void readsOnlyCompletedTicksAndDoesNotResetOnRead() {
        assertEquals(0, ImpactPerformance.snapshot().samples());
        tick(50 * MS, 5 * MS);
        var before = ImpactPerformance.snapshot();
        assertEquals(1, before.samples());
        assertEquals(0, before.slowTicks());
        assertEquals(5 * MS, before.damage().p99Ns());

        ImpactPerformance.beginTick(100 * MS);
        ImpactPerformance.beginDamage(150 * MS);
        ImpactPerformance.world(3);
        assertEquals(before, ImpactPerformance.snapshot());
        ImpactPerformance.finishTick(150 * MS + 1);
        assertEquals(1, ImpactPerformance.snapshot().slowTicks());
        assertEquals(3, ImpactPerformance.snapshot().world());
    }

    @Test
    void computesTickAndPostPercentilesIndependently() {
        for (int i = 100; i > 0; i--) tick(i * MS, (101 - i) * 1_000L);
        var stats = ImpactPerformance.snapshot();
        assertEquals(50, stats.slowTicks());
        assertEquals(new ImpactPerformance.Timing(50_500_000, 95 * MS, 99 * MS, 100 * MS), stats.tick());
        assertEquals(new ImpactPerformance.Timing(50_500, 95_000, 99_000, 100_000), stats.damage());
    }

    @Test
    void sumsAllPathsAndCountsMultipleShearScansInOneTick() {
        ImpactPerformance.beginTick(1);
        ImpactPerformance.beginDamage(2);
        ImpactPerformance.world(3);
        ImpactPerformance.sublevel(4);
        ImpactPerformance.contraption(5);
        ImpactPerformance.contacts(6);
        ImpactPerformance.shear(200);
        ImpactPerformance.shear(300);
        ImpactPerformance.finishTick(3);
        ImpactPerformance.beginTick(5);
        ImpactPerformance.beginDamage(6);
        ImpactPerformance.sublevel(1);
        ImpactPerformance.shear(400);
        ImpactPerformance.finishTick(7);
        var s = ImpactPerformance.snapshot();
        assertEquals(3, s.world());
        assertEquals(5, s.sublevel());
        assertEquals(5, s.contraption());
        assertEquals(6, s.contacts());
        assertEquals(3, s.shearScans());
        assertEquals(900, s.shearCells());
        assertEquals(500, s.peakShearCells());
    }

    @Test
    void dropsOldPeaksAndCountersOnlyAfterAFullRotation() {
        ImpactPerformance.beginTick(0);
        ImpactPerformance.beginDamage(MS);
        ImpactPerformance.shear(8192);
        ImpactPerformance.contacts(17);
        ImpactPerformance.finishTick(70 * MS);
        for (int i = 1; i < ImpactPerformance.WINDOW; i++) tick(5 * MS, MS);
        var before = ImpactPerformance.snapshot();
        assertEquals(8192, before.peakShearCells());
        assertEquals(1, before.slowTicks());
        ImpactPerformance.beginTick(10 * MS);
        ImpactPerformance.beginDamage(12 * MS);
        assertEquals(before, ImpactPerformance.snapshot());
        ImpactPerformance.finishTick(15 * MS);
        var after = ImpactPerformance.snapshot();
        assertEquals(ImpactPerformance.WINDOW, after.samples());
        assertEquals(0, after.slowTicks());
        assertEquals(0, after.contacts());
        assertEquals(0, after.peakShearCells());
        assertEquals(5 * MS, after.tick().maxNs());
        for (int i = 0; i < ImpactPerformance.WINDOW; i++) tick(5 * MS, MS);
        assertEquals(0, ImpactPerformance.snapshot().shearCells());
    }

    @Test
    void sessionClearDropsInProgressWorkAndIncompleteTicks() {
        tick(100 * MS, 5 * MS);
        ImpactPerformance.beginTick(0);
        ImpactPerformance.beginDamage(50 * MS);
        ImpactPerformance.shear(200);
        ImpactPerformance.clear();
        ImpactPerformance.finishTick(52 * MS);
        ImpactPerformance.beginDamage(60 * MS);
        ImpactPerformance.finishTick(61 * MS);
        assertEquals(0, ImpactPerformance.snapshot().samples());

        tick(2 * MS, MS);
        ImpactPerformance.finishTick(15 * MS);
        var after = ImpactPerformance.snapshot();
        assertEquals(1, after.samples());
        assertEquals(0, after.shearScans());
        assertEquals(2 * MS, after.tick().maxNs());
    }
}
