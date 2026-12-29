package io.github.omegau371.trueimpact.storage;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * One store per world. Only immutable records cross the thread boundary.
 * Calls from the server thread never wait for disk except during close.
 */
public final class DamageStore implements AutoCloseable {
    public static final int MAX_PENDING = 256;
    private static final System.Logger LOG = System.getLogger(DamageStore.class.getName());

    public record Result(SectionKey key, long version, boolean success) {}
    private record Update(long version, List<DamageCell> cells) {}

    private final SectionFiles files;
    private final ExecutorService worker;
    private final List<Result> results = new ArrayList<>();
    private Map<SectionKey, Update> pending = new HashMap<>();
    private int writing;
    private int peak;
    private long newest = Long.MIN_VALUE;

    public DamageStore(Path root) {
        this(root, Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("True Impact damage I/O").factory()));
    }

    DamageStore(Path root, ExecutorService worker) {
        this.files = new SectionFiles(root);
        this.worker = worker;
    }

    public synchronized CompletableFuture<Map<SectionKey, List<DamageCell>>> load() {
        return async(files::load);
    }

    public synchronized CompletableFuture<List<DamageCell>> read(SectionKey key) {
        return async(() -> files.read(key));
    }

    @FunctionalInterface
    private interface Read<T> {
        T get() throws IOException;
    }

    private <T> CompletableFuture<T> async(Read<T> read) {
        if (worker.isShutdown()) return CompletableFuture.failedFuture(new IllegalStateException("Damage store closed"));
        return CompletableFuture.supplyAsync(() -> {
            try {
                return read.get();
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, worker);
    }

    public boolean submit(SectionKey key, long version, List<DamageCell> cells) {
        return submitBatch(Map.of(key, cells), version);
    }

    /**
     * Supply globally increasing versions. A rejected batch changes nothing.
     * Coalesced updates share the newest per-key acknowledgement. An empty
     * cell list removes both generations of a section.
     */
    public synchronized boolean submitBatch(Map<SectionKey, List<DamageCell>> sections, long version) {
        if (worker.isShutdown() || version < newest || sections.size() > MAX_PENDING) return false;
        if (sections.isEmpty()) return true;
        int size = pending.size();
        for (var key : sections.keySet()) {
            if (!pending.containsKey(key) && ++size > MAX_PENDING) return false;
        }
        var copy = new HashMap<SectionKey, Update>();
        sections.forEach((key, cells) -> copy.put(key, new Update(version, List.copyOf(cells))));
        boolean schedule = pending.isEmpty();
        pending.putAll(copy);
        newest = version;
        peak = Math.max(peak, pending());
        if (schedule) worker.execute(this::writeBatch);
        return true;
    }

    private void writeBatch() {
        Map<SectionKey, Update> batch;
        synchronized (this) {
            batch = pending;
            pending = new HashMap<>();
            writing = batch.size();
        }
        boolean success = false;
        try {
            var snapshots = new HashMap<SectionKey, List<DamageCell>>();
            batch.forEach((key, update) -> snapshots.put(key, update.cells()));
            files.write(snapshots);
            success = true;
        } catch (IOException | RuntimeException failure) {
            LOG.log(System.Logger.Level.ERROR, "Could not persist " + batch.size() + " damage sections", failure);
        } finally {
            synchronized (this) {
                writing = 0;
                for (var e : batch.entrySet()) results.add(new Result(e.getKey(), e.getValue().version(), success));
            }
        }
    }

    public synchronized List<Result> drainResults() {
        var completed = List.copyOf(results);
        results.clear();
        return completed;
    }

    public synchronized int pending() {
        return writing + pending.size();
    }

    public synchronized int peakPending() {
        return peak;
    }

    /** A shutdown interrupt must not discard already accepted snapshots. */
    @Override
    public void close() {
        synchronized (this) {
            worker.shutdown();
        }
        boolean interrupted = false;
        while (!worker.isTerminated()) {
            try {
                worker.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }
}
