package io.github.omegau371.trueimpact.damage;

/** Main-thread bridge. Accumulators remain usable without Minecraft or Sable. */
public interface DamageChanges {
    final class Hook {
        private Hook() {}
        public static DamageChanges listener;
    }

    void world(BlockDamageAccumulator.Snapshot snapshot, String materialId);
    void removeWorld(BlockDamageAccumulator.AccKey key);
    void body(SublevelDamageAccumulator.AccKey key, String identity, double energy,
              double threshold, long tick, int hits, double raw, double effective);
    void removeBody(SublevelDamageAccumulator.AccKey key);
    void temporary(SublevelDamageAccumulator.AccKey key, double ratio);
    void clear(boolean bodies);
}
