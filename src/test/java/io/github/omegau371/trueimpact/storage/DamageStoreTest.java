package io.github.omegau371.trueimpact.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.zip.CRC32C;

import static org.junit.jupiter.api.Assertions.*;

class DamageStoreTest {
    @TempDir Path root;
    private static final SectionKey KEY = new SectionKey("mod:space/world", null, -2, -4, 0);
    private static final List<DamageCell> FIRST = List.of(cell(4095, 14.5));
    private static final List<DamageCell> NEXT = List.of(cell(4095, 21), cell(0, 13));

    private static DamageCell cell(int offset, double energy) {
        return new DamageCell((short) offset, "create:copycat_step", "minecraft:glass", "GLASS",
                energy, 102.25, 3_000_000_000L, 4, 32.8, 13.0);
    }

    private Path file(String suffix) {
        return root.resolve(SectionCodec.name(KEY) + suffix);
    }

    @Test void sparseSectionsRoundTripWithWorldAndBodyIdentity() {
        var body = new SectionKey(KEY.dimension(), UUID.randomUUID(), -2, -4, 0);
        var end = new SectionKey("minecraft:the_end", body.body(), -2, -4, 0);
        var all = Map.of(KEY, FIRST, body, NEXT, end, List.of(cell(5, 5)));
        try (var store = new DamageStore(root)) {
            assertEquals(Map.of(), store.load().join());
            assertTrue(store.submitBatch(all, 1));
            assertEquals(NEXT, store.read(body).join());
        }
        try (var store = new DamageStore(root)) {
            assertEquals(all, store.load().join());
            assertEquals(FIRST, store.read(KEY).join());
            assertThrows(UnsupportedOperationException.class, () -> store.read(KEY).join().clear());
        }
    }

    @Test void boundedQueueCoalescesFreezesAndRejectsWholeExcessBatch() {
        var gate = new CountDownLatch(1);
        var worker = Executors.newSingleThreadExecutor();
        worker.submit(() -> { gate.await(); return null; });
        var store = new DamageStore(root, worker);
        try {
            var cells = new ArrayList<>(NEXT);
            assertTrue(store.submit(KEY, 10, FIRST));
            assertTrue(store.submit(KEY, 11, cells));
            cells.clear();
            assertFalse(store.submit(KEY, 9, FIRST));
            var batch = new HashMap<SectionKey, List<DamageCell>>();
            for (int i = 0; i < DamageStore.MAX_PENDING; ++i)
                batch.put(new SectionKey("test:world", null, i, 0, 0), FIRST);
            assertFalse(store.submitBatch(batch, 12));
            assertEquals(1, store.pending());
            assertEquals(1, store.peakPending());
        } finally {
            gate.countDown();
            store.close();
        }
        assertFalse(store.submit(KEY, 13, FIRST));
        assertEquals(List.of(new DamageStore.Result(KEY, 11, true)), store.drainResults());
        assertEquals(0, store.pending());
        assertTrue(store.drainResults().isEmpty());
        try (var reopened = new DamageStore(root)) {
            assertEquals(Map.of(KEY, NEXT), reopened.load().join());
        }
    }

    @Test void checksumFailureIsolatedAndPreviousGoodGenerationSurvives() throws IOException {
        var files = new SectionFiles(root);
        files.write(Map.of(KEY, FIRST));
        files.write(Map.of(KEY, NEXT));
        byte[] damaged = Files.readAllBytes(file(".tid"));
        damaged[damaged.length - 9] ^= 1;
        Files.write(file(".tid"), damaged);
        assertEquals(FIRST, new SectionFiles(root).read(KEY));
        assertFalse(Files.exists(file(".tid")));
        assertTrue(Files.exists(file(".bak")));
        try (var paths = Files.list(root)) {
            assertTrue(paths.anyMatch(path -> path.getFileName().toString().contains(".bad-")));
        }
        assertEquals(Map.of(KEY, FIRST), new SectionFiles(root).load());
    }

    @Test void quarantineWrongFormatAndMisplacedSnapshotsWithoutTouchingNeighbors() throws IOException {
        var files = new SectionFiles(root);
        var other = new SectionKey("test:other", null, 1, -1, 0);
        files.write(Map.of(KEY, FIRST, other, NEXT));
        byte[] unknown = Files.readAllBytes(file(".tid"));
        unknown[4] = 3;
        var crc = new CRC32C();
        crc.update(unknown, 0, unknown.length - 4);
        ByteBuffer.wrap(unknown).putInt(unknown.length - 4, (int) crc.getValue());
        Files.write(file(".tid"), unknown);
        Files.write(file(".bak"), SectionCodec.encode(other, NEXT));
        assertEquals(Map.of(other, NEXT), new SectionFiles(root).load());
        assertFalse(Files.exists(file(".tid")));
        assertFalse(Files.exists(file(".bak")));
    }

    @Test void deleteClearsBothGenerationsAndNeverResurrectsOldCracks() throws IOException {
        var files = new SectionFiles(root);
        files.write(Map.of(KEY, FIRST));
        files.write(Map.of(KEY, NEXT));
        assertTrue(Files.exists(file(".bak")));
        files.write(Map.of(KEY, List.of()));
        assertTrue(new SectionFiles(root).load().isEmpty());
        assertFalse(Files.exists(file(".tid")));
        assertFalse(Files.exists(file(".bak")));
    }

    @Test void interruptionBeforeCommitDiscardsPartialBatch() throws IOException {
        var files = new SectionFiles(root);
        files.write(Map.of(KEY, FIRST));
        var writing = Files.createDirectory(root.resolve("writing"));
        Files.write(writing.resolve(file(".tid").getFileName()), new byte[]{0, 1, 2});
        assertEquals(Map.of(KEY, FIRST), new SectionFiles(root).load());
        assertFalse(Files.exists(writing));
    }

    @Test void interruptedSplitReplaysBothSidesAndFinishesDeletingParent() throws IOException {
        var files = new SectionFiles(root);
        files.write(Map.of(KEY, FIRST));
        files.write(Map.of(KEY, NEXT));
        var child = new SectionKey(KEY.dimension(), UUID.randomUUID(), 11, 0, 4);
        var committed = Files.createDirectory(root.resolve("committed"));
        Files.write(committed.resolve(SectionCodec.name(KEY) + ".tid"), SectionCodec.encode(KEY, List.of()));
        Files.write(committed.resolve(SectionCodec.name(child) + ".tid"), SectionCodec.encode(child, NEXT));
        Files.delete(file(".bak"));
        for (int i = 0; i < 2; ++i) assertEquals(Map.of(child, NEXT), new SectionFiles(root).load());
        assertFalse(Files.exists(committed));
    }

    @Test void failedWriteReportsFailureAndAllowsRetryWithoutLosingOldData() throws IOException {
        var files = new SectionFiles(root);
        files.write(Map.of(KEY, FIRST));
        try (var store = new DamageStore(root)) {
            assertEquals(FIRST, store.read(KEY).join());
            // Deny staging exactly where a full disk would reject createDirectory.
            var obstruction = Files.createFile(root.resolve("writing"));
            assertTrue(store.submit(KEY, 2, NEXT));
            assertThrows(CompletionException.class, () -> store.read(KEY).join());
            assertEquals(List.of(new DamageStore.Result(KEY, 2, false)), store.drainResults());
            Files.delete(obstruction);
            assertEquals(FIRST, store.read(KEY).join());
            assertTrue(store.submit(KEY, 2, NEXT));
            assertEquals(NEXT, store.read(KEY).join());
            assertEquals(List.of(new DamageStore.Result(KEY, 2, true)), store.drainResults());
        }
    }

    @Test void simulatedFullDiskOnSecondSectionLeavesBothOldSnapshotsIntact() throws IOException {
        var files = new SectionFiles(root);
        var other = new SectionKey("test:other", null, -1, 1, -1);
        var before = Map.of(KEY, FIRST, other, NEXT);
        var after = Map.of(KEY, NEXT, other, FIRST);
        files.write(before);
        var written = new ArrayList<Path>();
        assertThrows(IOException.class, () -> files.write(after, (path, data) -> {
            written.add(path);
            if (written.size() == 2) {
                Files.write(path, java.util.Arrays.copyOf(data, 10));
                throw new IOException("No space left on device");
            }
            Files.write(path, data);
        }));
        assertEquals(2, written.size());
        assertEquals(before, files.load());
        files.write(after);
        assertEquals(after, new SectionFiles(root).load());
    }

    @Test void rejectsInvalidOrDuplicateCells() {
        var first = FIRST.getFirst();
        for (var invalid : List.of(List.of(first, first), List.of(cell(4096, 1)), List.of(cell(-1, 1)),
                List.of(cell(7, Double.NaN)), List.of(cell(8, Double.POSITIVE_INFINITY)))) {
            assertThrows(IOException.class, () -> SectionCodec.encode(KEY, invalid));
        }
    }
}
