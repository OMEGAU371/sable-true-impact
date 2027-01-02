package io.github.omegau371.trueimpact.sable;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DiagramBatchTest {
    private final DiagramBatch<String, Integer> batch = new DiagramBatch<>();
    private final Map<String, Object> access = new HashMap<>();
    private final Map<String, Integer> sequences = new HashMap<>();
    private final Map<String, String> replies = new HashMap<>();
    private int checks, scans;
    private boolean busy;

    private void tick(int tick) {
        batch.flush(tick, (player, sequence) -> {
            checks++;
            return access.get(player);
        }, body -> {
            scans++;
            return busy ? "budget" : "reading " + scans;
        }, (player, sequence, reading, last) -> {
            if ("budget".equals(reading) && !last) return false;
            sequences.put(player, sequence);
            replies.put(player, reading == null ? "denied" : reading);
            return true;
        });
    }

    @Test void synchronizedViewersShareOneScanAndDoNotSubscribe() {
        var body = new Object();
        access.put("first", body);
        access.put("second", body);
        for (int i = 1; i < 5; i++) {
            for (int j = 0; j < 100; j++) batch.offer("first", 100*i + j);
            tick(i);
        }
        assertEquals(0, checks);
        batch.offer("second", 3);
        batch.offer("unknown", 4);
        tick(5);
        assertEquals(Map.of("first", 499, "second", 3, "unknown", 4), sequences);
        assertEquals(Map.of("first", "reading 1", "second", "reading 1", "unknown", "denied"), replies);
        assertTrue(batch.isEmpty());
        for (int i = 6; i <= 100; i++) tick(i);
        assertEquals(3, checks);
        assertEquals(1, scans);
    }

    @Test void distinctBodiesNeverShareEvenWhenTheirIdsCompareEqual() {
        record Body(int runtimeId) {}
        access.put("overworld", new Body(5));
        access.put("nether", new Body(5));
        batch.offer("overworld", 5);
        batch.offer("nether", 5);
        tick(5);
        assertEquals(2, scans);
        assertNotEquals(replies.get("overworld"), replies.get("nether"));
        batch.offer("overworld", 6);
        tick(10);
        assertEquals("reading 3", replies.get("overworld"));
    }

    @Test void pendingQueriesRecheckTrackingAndDistanceBeforeRetrying() {
        var body = new Object();
        access.put("left", body);
        access.put("stillHere", body);
        batch.offer("left", 1);
        batch.offer("stillHere", 2);
        busy = true;
        tick(0);
        assertTrue(replies.isEmpty());
        access.remove("left");
        busy = false;
        tick(1);
        assertEquals(4, checks);
        assertEquals(2, scans);
        assertEquals(Map.of("left", "denied", "stillHere", "reading 2"), replies);
        assertTrue(batch.isEmpty());
    }

    @Test void budgetExhaustionEndsInExplicitFailureWithoutLingeringWork() {
        access.put("reader", new Object());
        busy = true;
        batch.offer("reader", 7);
        for (int tick = 0; tick < 4; tick++) tick(tick);
        assertTrue(replies.isEmpty());
        tick(4);
        assertEquals("budget", replies.get("reader"));
        assertTrue(batch.isEmpty());
        tick(5);
        assertEquals(5, scans);
    }

    @Test void reopeningSupersedesAnOldRetryAndShutdownDropsBothQueues() {
        access.put("reader", new Object());
        busy = true;
        batch.offer("reader", 1);
        tick(5);
        batch.offer("reader", 2);
        busy = false;
        tick(6);
        assertEquals(1, scans);
        tick(10);
        assertEquals(Map.of("reader", 2), sequences);
        busy = true;
        batch.offer("reader", 3);
        tick(15);
        batch.offer("other", 4);
        batch.clear();
        assertTrue(batch.isEmpty());
        tick(20);
        assertEquals(Map.of("reader", 2), sequences);
    }
}
