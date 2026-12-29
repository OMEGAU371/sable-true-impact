package io.github.omegau371.trueimpact.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DamageLedgerTest {
    @TempDir Path root;
    private static final String OVERWORLD = "minecraft:overworld";
    private static final CellAddress HERE = CellAddress.at(OVERWORLD, null, -1, 32, -36);
    private static final SectionKey KEY = HERE.section();
    private static final DamageCell OLD = hit(HERE, 40, 40, 40, 1);

    private static DamageCell hit(CellAddress at, double total, double effective, int tick, int hits) {
        return new DamageCell(at.offset(), "minecraft:stone", "minecraft:stone", "STONE",
                total, 100, tick, hits, effective, effective);
    }

    private void seed(CellAddress at, DamageCell cell) {
        try (var store = new DamageStore(root)) {
            assertTrue(store.submit(at.section(), 1, List.of(cell)));
            assertEquals(List.of(cell), store.read(at.section()).join());
        }
    }

    private Map<SectionKey, List<DamageCell>> saved() {
        try (var store = new DamageStore(root)) {
            return store.load().join();
        }
    }

    // A read queued on the same worker provides a barrier without timing assumptions.
    private static void poll(DamageStore store, DamageLedger ledger) {
        store.read(KEY).join();
        ledger.tick();
        assertTrue(ledger.ready());
        assertEquals(0, ledger.failures());
    }

    @Test void signedSectionCoordinatesAndOffsetsRoundTrip() {
        for (int x : new int[]{-30_000_000, -17, -16, -1, 0, 15, 16, 29_999_999}) {
            for (int y : new int[]{-64, -33, -1, 0, 319}) {
                var at = CellAddress.at(OVERWORLD, null, x, y, -x);
                assertEquals(Math.floorDiv(x, 16), at.section().x());
                assertTrue(at.offset() >= 0 && at.offset() < 4096);
                assertEquals(x, at.x());
                assertEquals(y, at.y());
                assertEquals(-x, at.z());
            }
        }
    }

    @Test void crossDimensionCoordinatesAndBodyIdsStayIndependent() {
        var body = UUID.randomUUID();
        var nether = CellAddress.at("minecraft:the_nether", null, HERE.x(), HERE.y(), HERE.z());
        var local = CellAddress.at(OVERWORLD, body, HERE.x(), HERE.y(), HERE.z());
        var other = CellAddress.at("minecraft:the_nether", body, HERE.x(), HERE.y(), HERE.z());
        try (var ledger = new DamageLedger(new DamageStore(root))) {
            int i = 1;
            for (var at : List.of(HERE, nether, local, other)) {
                ledger.hit(at.section(), hit(at, i, i, 5, 1), 60, true);
                ++i;
            }
        }
        var all = saved();
        assertEquals(4, all.size());
        assertEquals(1, all.get(KEY).getFirst().energy());
        assertEquals(2, all.get(nether.section()).getFirst().energy());
        assertEquals(3, all.get(local.section()).getFirst().energy());
        assertEquals(4, all.get(other.section()).getFirst().energy());
        try (var ledger = new DamageLedger(new DamageStore(root))) {
            ledger.clear(true);
        }
        assertEquals(Set.of(KEY, nether.section()), saved().keySet());
    }

    @Test void anOldWriteAcknowledgementCannotClearANewerImpact() {
        var store = new DamageStore(root);
        var next = hit(HERE, 57, 17, 40, 2);
        try (var ledger = new DamageLedger(store)) {
            poll(store, ledger);
            ledger.hit(KEY, OLD, 60, true);
            ledger.requestSave();
            ledger.tick();
            ledger.hit(KEY, next, 60, true);
            assertEquals(List.of(OLD), store.read(KEY).join());
            ledger.tick();
            assertEquals(1, ledger.dirtyCount());
            assertEquals(next, ledger.get(HERE));
        }
        assertEquals(List.of(next), saved().get(KEY));
    }

    @Test void immediateReloadCancelsEvictionWhileSaving() {
        var store = new DamageStore(root);
        try (var ledger = new DamageLedger(store)) {
            poll(store, ledger);
            ledger.hit(KEY, OLD, 60, true);
            ledger.unload(KEY);
            ledger.tick();
            ledger.activate(KEY);
            poll(store, ledger);
            assertEquals(Set.of(KEY), ledger.takeRestores());
            assertEquals(OLD, ledger.get(HERE));
            assertEquals(0, ledger.dirtyCount());
        }
    }

    @Test void coldReadAppliesOnlyTheIncrementOfEachQueuedImpact() {
        seed(HERE, OLD);
        var store = new DamageStore(root);
        try (var ledger = new DamageLedger(store)) {
            poll(store, ledger);
            ledger.takeRestores();
            ledger.unload(KEY);
            assertTrue(ledger.known(KEY));
            assertNull(ledger.get(HERE));
            ledger.hit(KEY, hit(HERE, 10, 10, 100, 1), 60, true);
            ledger.hit(KEY, hit(HERE, 18, 8, 100, 2), 60, true);
            poll(store, ledger);
            assertEquals(Set.of(KEY), ledger.takeRestores());
            assertEquals(hit(HERE, 38, 8, 100, 3), ledger.get(HERE));
            assertTrue(ledger.takeRestores().isEmpty());
            poll(store, ledger);
            assertEquals(38, ledger.get(HERE).energy());
        }
        assertEquals(38, saved().get(KEY).getFirst().energy());
    }

    @Test void explicitRemovalAndChangedCoverDiscardPreviousImpact() {
        seed(HERE, OLD);
        var store = new DamageStore(root);
        var glass = new DamageCell(HERE.offset(), OLD.blockId(), "minecraft:glass", "GLASS",
                2, 30, 41, 1, 2, 2);
        try (var ledger = new DamageLedger(store)) {
            ledger.hit(KEY, glass, 60, true);
            poll(store, ledger);
            assertEquals(glass, ledger.get(HERE));
        }
        assertEquals(List.of(glass), saved().get(KEY));
        try (var ledger = new DamageLedger(new DamageStore(root))) {
            ledger.remove(HERE);
        }
        assertTrue(saved().isEmpty());
    }

    @Test void splitRelocatesEachParentCellOnceIncludingOverlappingOffsets() {
        var parent = UUID.randomUUID();
        var a = CellAddress.at(OVERWORLD, parent, -3, 7, -5);
        var b = CellAddress.at(OVERWORLD, parent, -2, 7, -5);
        var c = CellAddress.at(OVERWORLD, UUID.randomUUID(), 8, -3, -13);
        var store = new DamageStore(root);
        try (var ledger = new DamageLedger(store)) {
            poll(store, ledger);
            ledger.hit(a.section(), hit(a, 11, 11, 45, 1), 60, true);
            ledger.hit(b.section(), hit(b, 21, 21, 50, 1), 60, true);
            ledger.move(Map.of(a, b, b, c));
            ledger.tick();
            assertNull(ledger.get(a));
            assertEquals(Set.of(b.section(), c.section()), ledger.takeRestores());
        }
        assertEquals(Map.of(b.section(), List.of(hit(b, 11, 11, 45, 1)),
                c.section(), List.of(hit(c, 21, 21, 50, 1))), saved());
    }

    @Test void aSecondUnloadDuringReadKeepsThePageCold() {
        seed(HERE, OLD);
        var store = new DamageStore(root);
        try (var ledger = new DamageLedger(store)) {
            poll(store, ledger);
            ledger.unload(KEY);
            ledger.activate(KEY);
            ledger.unload(KEY);
            poll(store, ledger);
            assertTrue(ledger.takeRestores().isEmpty());
            assertNull(ledger.get(HERE));
        }
        assertEquals(List.of(OLD), saved().get(KEY));
    }

    @Test void forgettingASectionAlsoErasesHitsQueuedEarlierDuringTheRead() {
        seed(HERE, OLD);
        var store = new DamageStore(root);
        try (var ledger = new DamageLedger(store)) {
            poll(store, ledger);
            ledger.unload(KEY);
            ledger.hit(KEY, hit(HERE, 3, 3, 41, 1), 60, true);
            ledger.forget(KEY);
            poll(store, ledger);
            assertNull(ledger.get(HERE));
        }
        assertTrue(saved().isEmpty());
    }

    @Test void hitOnChildAfterColdParentSplitIsAppliedAfterRelocation() {
        var parent = CellAddress.at(OVERWORLD, UUID.randomUUID(), -1, 0, 1);
        var child = CellAddress.at(OVERWORLD, UUID.randomUUID(), 3, 2, -1);
        seed(parent, hit(parent, 40, 40, 40, 1));
        var store = new DamageStore(root);
        try (var ledger = new DamageLedger(store)) {
            poll(store, ledger);
            ledger.unload(parent.section());
            ledger.move(Map.of(parent, child));
            ledger.hit(child.section(), hit(child, 6, 6, 100, 1), 60, true);
            poll(store, ledger);
            assertNull(ledger.get(parent));
            assertEquals(hit(child, 26, 6, 100, 2), ledger.get(child));
        }
        assertEquals(Map.of(child.section(), List.of(hit(child, 26, 6, 100, 2))), saved());
    }
}
