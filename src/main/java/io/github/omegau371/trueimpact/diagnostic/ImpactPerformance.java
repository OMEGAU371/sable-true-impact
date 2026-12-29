package io.github.omegau371.trueimpact.diagnostic;

import java.util.Arrays;

/**
 * Server-thread only. The tick window covers TI's ServerTickEvent.Pre through the
 * end of its Post listener, so it excludes idle time and work outside the hooks.
 * "Damage" measures the Post listener, not physics or client rendering.
 */
public final class ImpactPerformance {
    static final int WINDOW = 200;
    private static final long SLOW_TICK_NS = 50_000_000L;
    private static final Sample[] history = new Sample[WINDOW];
    private static Sample current = new Sample();
    private static int size;
    private static int next;
    private static boolean running;
    private static boolean processing;

    static {
        Arrays.setAll(history, i -> new Sample());
    }

    private ImpactPerformance() {}

    public static void beginTick() { beginTick(System.nanoTime()); }
    public static void beginDamage() { beginDamage(System.nanoTime()); }
    public static void finishTick() { finishTick(System.nanoTime()); }

    static void beginTick(long now) {
        current.tickNs = now;
        current.world = current.sublevel = current.contraption = current.contacts = 0;
        current.scans = current.cells = current.loadScans = current.loadCells = 0;
        running = true;
        processing = false;
    }

    static void beginDamage(long now) {
        current.damageNs = now;
        processing = true;
    }

    // Raw queue sizes immediately after drain, before damage filtering or merging.
    public static void world(int count) { current.world += count; }
    public static void sublevel(int count) { current.sublevel += count; }
    public static void contraption(int count) { current.contraption += count; }
    public static void contacts(int count) { current.contacts += count; }

    public static void staticScan(int cells) {
        current.loadScans++;
        current.loadCells += cells;
    }

    public static void shear(int cells) {
        current.scans++;
        current.cells += cells;
    }

    static void finishTick(long now) {
        if (!running || !processing) return;
        running = processing = false;
        current.tickNs = now - current.tickNs;
        current.damageNs = now - current.damageNs;
        // Keep the in-progress sample outside the window until the tick ends.
        Sample reusable = history[next];
        history[next] = current;
        current = reusable;
        next = (next + 1) % WINDOW;
        size = Math.min(size + 1, WINDOW);
    }

    public static void clear() {
        size = next = 0;
        running = processing = false;
    }

    /** Aggregation and sorting happen only when a command reads the window. */
    public static Snapshot snapshot() {
        long[] ticks = new long[size];
        long[] damage = new long[size];
        int slow = 0, peakCells = 0, peakLoad = 0;
        long loadScans = 0, loadCells = 0;
        long world = 0, sublevel = 0, contraption = 0, contacts = 0, scans = 0, cells = 0;
        for (int i = 0; i < size; i++) {
            Sample s = history[i];
            ticks[i] = s.tickNs;
            damage[i] = s.damageNs;
            if (s.tickNs > SLOW_TICK_NS) slow++;
            world += s.world;
            sublevel += s.sublevel;
            contraption += s.contraption;
            contacts += s.contacts;
            scans += s.scans;
            cells += s.cells;
            peakCells = Math.max(peakCells, s.cells);
            loadScans += s.loadScans;
            loadCells += s.loadCells;
            peakLoad = Math.max(peakLoad, s.loadCells);
        }
        return new Snapshot(size, summarize(ticks), summarize(damage), slow, world, sublevel,
                contraption, contacts, scans, cells, peakCells, loadScans, loadCells, peakLoad);
    }

    private static Timing summarize(long[] ns) {
        int n = ns.length;
        if (n == 0) return new Timing(0, 0, 0, 0);
        Arrays.sort(ns);
        long low = ns[(n - 1) / 2];
        long median = low + (ns[n / 2] - low) / 2;
        // Nearest-rank percentiles. Subtract one to convert the rank to an array index.
        return new Timing(median, ns[(95 * n - 1) / 100], ns[(99 * n - 1) / 100], ns[n - 1]);
    }

    private static final class Sample {
        long tickNs, damageNs;
        int world, sublevel, contraption, contacts, scans, cells, loadScans, loadCells;
    }

    public record Timing(long medianNs, long p95Ns, long p99Ns, long maxNs) {}
    public record Snapshot(int samples, Timing tick, Timing damage, int slowTicks,
                           long world, long sublevel, long contraption, long contacts,
                           long shearScans, long shearCells, int peakShearCells,
                           long staticScans, long staticCells, int peakStaticCells) {}
}
