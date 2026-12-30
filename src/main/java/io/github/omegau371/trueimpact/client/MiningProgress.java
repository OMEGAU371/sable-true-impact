package io.github.omegau371.trueimpact.client;

/** Emit on the first strike and at roughly one sixth of a block per pulse. */
final class MiningProgress {
   private long target;
   private int lastTick = Integer.MIN_VALUE;
   private float partial;

   int sample(long pos, int tick, boolean start, float delta) {
      if (!(delta > 0) || !Float.isFinite(delta)) return 0;
      if (target == pos && lastTick == tick) return 0;
      boolean first = start || target != pos || tick < lastTick || tick - (long)lastTick > 2;
      target = pos;
      lastTick = tick;
      if (first) partial = 0;
      else {
         partial += Math.min(delta, 1);
         if (partial < 1f/6) return 0;
         partial %= 1f/6;
      }
      return 8 + Math.round(392 * Math.min(1, delta));
   }
}
