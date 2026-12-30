package io.github.omegau371.trueimpact.client;

/** Share one allowance across chips, sparks and dust. Also cap ticks processed in a single frame. */
final class ImpactParticleBudget {
   static final int FULL = 48;
   static final int REDUCED = 16;
   private long tick = Long.MIN_VALUE;
   private long lastFrame;
   private long backoffUntil;
   private int frameSpent;
   private int tickSpent;
   private int peak;

   void beginFrame(long now) {
      if (lastFrame != 0 && now - lastFrame >= 50_000_000L) backoffUntil = now + 500_000_000L;
      lastFrame = now;
      frameSpent = 0;
   }

   int take(long gameTick, long now, int limit, int fps, double distanceSquared, int requested, boolean strong, boolean scrape) {
      if (tick != gameTick) {
         tick = gameTick;
         tickSpent = 0;
      }
      if (!(distanceSquared <= 48 * 48) || limit <= 0 || requested <= 0) return 0;
      boolean stressed = (fps > 0 && fps < 45) || (backoffUntil != 0 && now - backoffUntil < 0)
         || (lastFrame != 0 && now - lastFrame >= 50_000_000L);
      if (stressed) limit /= 2;
      if (distanceSquared > 24 * 24) {
         // Leave at least half of the tick for closer events even if distant packets arrive first.
         limit /= 2;
         requested = Math.min(requested, 2);
      } else if (distanceSquared > 12 * 12 || limit < FULL) {
         requested = (requested + 1) / 2;
      }
      if (scrape) {
         limit /= 3;
         requested = Math.min(requested, stressed ? 1 : 2);
      } else if (!strong) {
         limit = limit * 3 / 4;
      }
      int granted = Math.max(0, Math.min(requested, limit - Math.max(tickSpent, frameSpent)));
      tickSpent += granted;
      frameSpent += granted;
      peak = Math.max(peak, tickSpent);
      return granted;
   }

   int peak() {
      return peak;
   }
}
