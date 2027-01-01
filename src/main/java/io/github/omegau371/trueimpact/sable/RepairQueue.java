package io.github.omegau371.trueimpact.sable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/** Coalesce damage until the first deadline. Only native work can defer an eligible job. */
final class RepairQueue<L> {
    record Job<L>(UUID id, L level, long due) {}
    private final LinkedHashMap<UUID, Job<L>> jobs = new LinkedHashMap<>();

    void changed(UUID id, L level, long now) {
        if (jobs.size() < 512) jobs.computeIfAbsent(id, key -> new Job<>(key, level, now + 8));
    }

    boolean take(Job<L> job, long now) {
        return now >= job.due() && jobs.remove(job.id(),job);
    }

    void busy(Job<L> job, long now) {
        jobs.put(job.id(), new Job<>(job.id(),job.level(),now + 4));
    }

    List<Job<L>> snapshot() { return List.copyOf(jobs.values()); }
    boolean isEmpty() { return jobs.isEmpty(); }
    void clear() { jobs.clear(); }
}
