package io.github.omegau371.trueimpact.client;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DiagramPollTest {
    private final UUID body = new UUID(1, 2);
    private final DiagramPoll poll = new DiagramPoll(7, body);

    @Test void onlyOnePullOutstandingAndNoExtraPullsForAnEarlyReply() {
        assertTrue(poll.due(0));
        poll.sent(0, 42);
        assertFalse(poll.due(20));
        assertEquals("waiting", poll.status(3));
        assertTrue(poll.receive(4, 7, body, 42, 100, "overload"));
        assertFalse(poll.due(19));
        assertTrue(poll.due(20));
        assertEquals("overload", poll.status(20));
    }

    @Test void wrongPaperSplitBodyAndClosedSessionRepliesCannotReplaceAReading() {
        poll.sent(0, 81);
        assertFalse(poll.receive(1, 6, body, 81, 9, "stable"));
        assertFalse(poll.receive(1, 7, new UUID(2, 1), 81, 10, "stable"));
        assertFalse(poll.receive(1, 7, body, 80, 11, "stable"));
        assertTrue(poll.receive(2, 7, body, 81, 12, "moving"));
        assertFalse(poll.receive(3, 7, body, 81, 13, "stable"));
        assertEquals("moving", poll.status(4));
    }

    @Test void waitingForNewDataCannotProlongOldHeatmap() {
        poll.sent(0, 41);
        assertTrue(poll.receive(10, 7, body, 41, 101, "stable"));
        poll.sent(20, 42);
        assertEquals("stable", poll.status(59));
        assertEquals("stale", poll.status(60));
        assertTrue(poll.due(80));
        assertFalse(poll.receive(80, 7, body, 42, 102, "stable"));
        poll.sent(80, 43);
        assertFalse(poll.receive(81, 7, body, 43, 99, "stable"));
        assertTrue(poll.receive(82, 7, body, 43, 103, "unsupported"));
        assertEquals("unsupported", poll.status(82));
    }

    @Test void timeoutAlsoWorksWithoutFirstReply() {
        poll.sent(7, 2);
        assertEquals("waiting", poll.status(66));
        assertEquals("stale", poll.status(67));
        assertTrue(poll.due(67));
    }
}
