package io.github.omegau371.trueimpact.storage;

import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.locks.LockSupport;

/**
 * Server-thread owner of the section index. An evicted section retains its key
 * only. Reads and writes complete on the worker, but are committed here.
 */
final class DamageLedger implements AutoCloseable {
    private static final System.Logger LOG = System.getLogger(DamageLedger.class.getName());
    private static final int BATCH = 64;

    private static final class Page {
        Short2ObjectOpenHashMap<DamageCell> cells;
        long revision;
        long sent;
        boolean evict;

        Page(Collection<DamageCell> source) {
            if (source != null) fill(source);
        }
        void fill(Collection<DamageCell> source) {
            cells = new Short2ObjectOpenHashMap<>(Math.max(2, source.size()));
            for (var cell : source) cells.put(cell.offset(), cell);
        }
    }

    private final DamageStore store;
    private CompletableFuture<Map<SectionKey, List<DamageCell>>> opening;
    private final Map<SectionKey, Page> pages = new HashMap<>();
    private final Map<SectionKey, CompletableFuture<List<DamageCell>>> reads = new HashMap<>();
    private final List<Runnable> early = new ArrayList<>();
    private final Set<SectionKey> dirty = new LinkedHashSet<>();
    private final Set<SectionKey> restore = new LinkedHashSet<>();
    private final Set<SectionKey> moving = new LinkedHashSet<>();
    private long clock;
    private boolean flush;
    private int failures;

    DamageLedger(DamageStore store) {
        this.store = store;
        opening = store.load();
    }

    boolean ready() { return opening == null; }
    int dirtyCount() { return dirty.size(); }
    int failures() { return failures; }
    Set<SectionKey> sections() { return pages.keySet(); }
    boolean reading(SectionKey key) { return !ready() || reads.containsKey(key); }
    boolean known(SectionKey key) { return !ready() || pages.containsKey(key); }
    Collection<DamageCell> cells(SectionKey key) {
        var page = pages.get(key);
        return page == null || page.cells == null ? List.of() : page.cells.values();
    }
    DamageCell get(CellAddress at) {
        var page = pages.get(at.section());
        return page == null || page.cells == null ? null : page.cells.get(at.offset());
    }
    Set<SectionKey> takeRestores() {
        if (restore.isEmpty()) return Set.of();
        var result = new LinkedHashSet<>(restore);
        restore.clear();
        return result;
    }

    void activate(SectionKey key) {
        var page = pages.get(key);
        if (page == null) return;
        page.evict = false;
        if (page.cells == null) reads.computeIfAbsent(key, store::read);
        else restore.add(key);
    }

    void unload(SectionKey key) {
        var page = pages.get(key);
        if (page == null) return;
        page.evict = true;
        restore.remove(key);
        if (dirty.contains(key)) flush = true;
        else page.cells = null;
    }

    private boolean waiting(SectionKey key) {
        if (!ready() || !early.isEmpty()) return true;
        var page = pages.get(key);
        if (page != null && page.cells == null) {
            activate(key);
            return true;
        }
        return false;
    }

    void hit(SectionKey key, DamageCell cell, int halfLife, boolean live) {
        if (waiting(key)) {
            DamageCell queued = cell;
            early.add(() -> hit(key, queued, halfLife, false));
            return;
        }
        var page = pages.computeIfAbsent(key, unused -> new Page(List.of()));
        if (!live || restore.contains(key) || page.evict) {
            cell = DamageHistory.append(page.cells.get(cell.offset()), cell, halfLife);
            restore.add(key);
        }
        page.evict = false;
        page.cells.put(cell.offset(), cell);
        changed(key, page);
    }

    void remove(CellAddress at) {
        if (waiting(at.section())) {
            early.add(() -> remove(at));
            return;
        }
        var page = pages.get(at.section());
        if (page != null && page.cells.remove(at.offset()) != null) changed(at.section(), page);
    }

    void forget(SectionKey key) {
        if (!ready() || !early.isEmpty()) {
            early.add(() -> forget(key));
            return;
        }
        var page = pages.get(key);
        if (page == null) return;
        reads.remove(key);
        page.fill(List.of());
        changed(key, page);
        flush = true;
    }

    void destroy(String dimension, UUID body) {
        if (!ready() || !early.isEmpty()) {
            early.add(() -> destroy(dimension, body));
            return;
        }
        for (var key : pages.keySet())
            if (dimension.equals(key.dimension()) && body.equals(key.body())) forget(key);
    }

    void clear(boolean bodies) {
        if (!ready() || !early.isEmpty()) {
            early.add(() -> clear(bodies));
            return;
        }
        for (var key : pages.keySet()) if ((key.body() != null) == bodies) forget(key);
    }

    // Detach every source before attaching any destination, including overlapping moves.
    void move(Map<CellAddress, CellAddress> mapping) {
        if (mapping.isEmpty()) return;
        boolean wait = false;
        for (var entry : mapping.entrySet()) {
            wait |= waiting(entry.getKey().section());
            wait |= waiting(entry.getValue().section());
        }
        if (wait) {
            early.add(() -> move(mapping));
            return;
        }
        Map<CellAddress, DamageCell> moved = new HashMap<>();
        mapping.forEach((src, dst) -> {
            var old = get(src);
            if (old == null || src.equals(dst)) return;
            remove(src);
            moving.add(src.section());
            moved.put(dst, DamageHistory.relocated(old, dst.offset()));
        });
        moved.forEach((dst, cell) -> {
            var key = dst.section();
            var page = pages.computeIfAbsent(key, unused -> new Page(List.of()));
            page.evict = false;
            page.cells.put(dst.offset(), cell);
            changed(key, page);
            moving.add(key);
            restore.add(key);
        });
        if (!moved.isEmpty()) flush = true;
    }

    private void changed(SectionKey key, Page page) {
        page.revision = ++clock;
        dirty.add(key);
    }

    private void pollReads(boolean block) {
        if (opening != null) {
            if (!block && !opening.isDone()) return;
            var loaded = opening.join();
            opening = null;
            loaded.forEach((key, cells) -> {
                pages.put(key, new Page(cells));
                restore.add(key);
            });
        }
        var it = reads.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (!block && !entry.getValue().isDone()) continue;
            var key = entry.getKey();
            var page = pages.get(key);
            var loaded = entry.getValue().join();
            if (!page.evict || !early.isEmpty()) page.fill(loaded);
            if (!page.evict) restore.add(key);
            it.remove();
        }
        if (!early.isEmpty() && reads.isEmpty()) {
            var replay = List.copyOf(early);
            early.clear();
            replay.forEach(Runnable::run);
        }
    }

    private void acknowledge() {
        for (var result : store.drainResults()) {
            var key = result.key();
            var page = pages.get(key);
            if (page == null || page.sent != result.version()) continue;
            page.sent = 0;
            if (!result.success()) {
                failures++;
                flush = false;
                continue;
            }
            if (page.revision > result.version()) {
                if (page.evict) flush = true;
                continue;
            }
            dirty.remove(key);
            if (page.cells.isEmpty()) {
                pages.remove(key);
                restore.remove(key);
            } else if (page.evict) page.cells = null;
        }
    }

    void requestSave() { flush = true; }

    void tick() {
        pollReads(false);
        acknowledge();
        if (ready() && flush && early.isEmpty()) sendBatch();
    }

    private void sendBatch() {
        Map<SectionKey, List<DamageCell>> batch = new LinkedHashMap<>();
        // Move source/destination pages together before ordinary autosaves.
        for (var key : moving) {
            if (batch.size() == DamageStore.MAX_PENDING) break;
            if (dirty.contains(key)) batch.put(key, List.copyOf(cells(key)));
        }
        if (batch.size() < BATCH) {
            for (var key : dirty) {
                var page = pages.get(key);
                if (page.sent >= page.revision || reads.containsKey(key)) continue;
                batch.put(key, List.copyOf(page.cells.values()));
                if (batch.size() >= BATCH) break;
            }
        }
        if (batch.isEmpty()) {
            flush = false;
            return;
        }
        if (!store.submitBatch(batch, ++clock)) return;
        // A single hit during slow I/O must not turn a save request into a
        // permanently running per-tick autosave for a busy section.
        flush = batch.size() >= BATCH;
        for (var key : batch.keySet()) {
            pages.get(key).sent = clock;
            moving.remove(key);
        }
    }

    @Override public void close() {
        try {
            do pollReads(true); while (!early.isEmpty() || !reads.isEmpty());
            acknowledge();
            int before = failures;
            while (!dirty.isEmpty()) {
                sendBatch();
                if (store.pending() != 0) LockSupport.parkNanos(2_000_000L);
                acknowledge();
                if (failures > before) break;
            }
        } catch (CompletionException failure) {
            LOG.log(System.Logger.Level.ERROR, "Unable to load damage. Preserving unread snapshots", failure);
        } finally {
            store.close();
            acknowledge();
            if (!dirty.isEmpty()) LOG.log(System.Logger.Level.ERROR,
                    "Server closed with " + dirty.size() + " unsaved damage sections");
        }
    }
}
