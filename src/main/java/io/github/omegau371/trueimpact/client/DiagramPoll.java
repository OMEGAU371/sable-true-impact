package io.github.omegau371.trueimpact.client;

import java.util.UUID;

/** One outstanding pull per open page. Expiry is measured from the request, even on a slow link. */
final class DiagramPoll {
    private static final int INTERVAL = 20, EXPIRY = 60;
    private final int diagram;
    private final UUID body;
    private int requested, sequence, sampled;
    private long lastTick = Long.MIN_VALUE;
    private boolean started, pending;
    private String state = "waiting";

    DiagramPoll(int diagram, UUID body) {
        this.diagram = diagram;
        this.body = body;
    }

    boolean due(int now) {
        return !started || now - requested >= (pending ? EXPIRY : INTERVAL);
    }

    void sent(int now, int id) {
        if (!started) sampled = now;
        requested = now;
        sequence = id;
        started = pending = true;
    }

    boolean receive(int now, int diagramId, UUID bodyId, int id, long tick, String status) {
        if (!pending || diagram != diagramId || !body.equals(bodyId) || sequence != id
                || tick < lastTick || now - requested >= EXPIRY) return false;
        pending = false;
        lastTick = tick;
        state = status;
        sampled = requested;
        return true;
    }

    String status(int now) {
        return started && now - sampled >= EXPIRY ? "stale" : state;
    }
}
