package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.ParticleSettings.Density;

/** Share one allowance across chips, sparks and dust. Also cap ticks processed in a single frame. */
final class ImpactParticleBudget {
   static final int FULL = 48;
   static final int REDUCED = 16;
   private static final int CLOSE_BREAK_LIMIT = 72;
   private static final int CLOSE_SQUARED = 12 * 12;
   private long tick = Long.MIN_VALUE;
   private long lastFrame;
   private long backoffUntil;
   private int frameSpent;
   private int tickSpent;
   private int frameBonus;
   private int tickBonus;
   private int peak;

   void beginFrame(long now) {
      if (lastFrame != 0 && now - lastFrame >= 50_000_000L) backoffUntil = now + 500_000_000L;
      lastFrame = now;
      frameSpent = 0;
      frameBonus = 0;
   }

   int take(long gameTick, long now, int limit, int fps, double distanceSquared, int requested, boolean strong, boolean scrape) {
      return grant(gameTick, Math.min(FULL, limit), distanceSquared, requested, strong, scrape, stressed(now, fps), 1, false,
         ParticleSettings.DEFAULT_BURST);
   }

   int takeImpact(long gameTick, long now, int limit, int fps, double distanceSquared, double power,
                  boolean broken, boolean scrape, boolean strong, int sources) {
      return takeImpact(gameTick, now, limit, fps, distanceSquared, power, broken, scrape, strong, sources, FULL);
   }

   int takeImpact(long gameTick, long now, int limit, int fps, double distanceSquared, double power,
                  boolean broken, boolean scrape, boolean strong, int sources, int sourceLimit) {
      return takeImpact(gameTick, now, limit, fps, distanceSquared, power, broken, scrape, strong, sources,
         sourceLimit, FragmentVolume.FULL);
   }

   int takeImpact(long gameTick, long now, int limit, int fps, double distanceSquared, double power,
                  boolean broken, boolean scrape, boolean strong, int sources, int sourceLimit, FragmentVolume volume) {
      return takeImpact(gameTick, now, limit, fps, distanceSquared, power, broken, scrape, strong, sources, sourceLimit, volume, Density.DEFAULT);
   }

   int takeImpact(long gameTick, long now, int limit, int fps, double distanceSquared, double power,
                  boolean broken, boolean scrape, boolean strong, int sources, int sourceLimit,
                  FragmentVolume volume, Density density) {
      return takeImpact(gameTick, now, limit, fps, distanceSquared, power, broken, scrape, strong, sources,
         sourceLimit, volume, density, ParticleSettings.DEFAULT_BURST, false);
   }

   int takeImpact(long gameTick, long now, int limit, int fps, double distanceSquared, double power,
                  boolean broken, boolean scrape, boolean strong, int sources, int sourceLimit,
                  FragmentVolume volume, Density density, int configuredLimit, boolean collapse) {
      if (density == Density.OFF || sources <= 0 || !Double.isFinite(power) || !(distanceSquared >= 0)) return 0;
      power = Math.clamp(power, 0, 1);
      boolean slow = stressed(now, fps);
      int cap = Math.min(FULL, limit);
      int requested = scrape ? 2 : (broken ? 6 : 2) + (int)(power * 6);
      // Only a spatially coherent high-speed crash can raise the allowance for all effects.
      boolean broad = collapse && broken && !scrape && limit == FULL && distanceSquared <= 24 * 24;
      if (broad) {
         cap = configuredLimit;
         requested = 14 + (int)(power * 12);
      } else if (broken && !scrape) {
         // Only nearby breaks on All get denser. Unknown FPS and slow-frame recovery keep the old cost.
         if (limit == FULL && distanceSquared <= CLOSE_SQUARED && fps >= 45 && !slow) {
            // 45–89 FPS: 8–16 per break within 48. At 90+ FPS: 12–24 within 72.
            int base = fps >= 90 ? 12 : 8;
            if (fps >= 90) cap = CLOSE_BREAK_LIMIT;
            requested = base + (int)(power * base);
         } else {
            // Keep the previous broad-contact ceiling before quality and distance reductions.
            requested = Math.min(requested, Math.max(4, cap / sources));
         }
      }
      // Limit thin materials before charging the shared allowance, leaving room for other sources.
      return grant(gameTick, Math.min(cap, configuredLimit), distanceSquared,
         Math.min(density.amount(volume.amount(requested)), sourceLimit), strong || broken, scrape, slow, sources, broad, configuredLimit);
   }

   // Called immediately after the ordinary grant. Only debris and fracture dust use these slots.
   // A second packet in the same frame OR tick must still fit the user's total burst limit.
   int singleBreakBonus(long now, int limit, int fps, double distanceSquared, double power, int granted,
                        Density density, int configuredLimit) {
      if (granted <= 0 || limit != FULL || fps < 45 || stressed(now, fps) || !(distanceSquared >= 0 && distanceSquared <= CLOSE_SQUARED)
         || !Double.isFinite(power) || frameSpent != granted || tickSpent != granted || frameBonus != 0 || tickBonus != 0) return 0;
      int target = density.amount(76 + (int)(16 * Math.clamp(power, 0, 1)));
      int extra = Math.max(0, Math.min(target, configuredLimit) - granted);
      frameBonus = tickBonus = extra;
      peak = Math.max(peak, granted + extra);
      return extra;
   }

   private boolean stressed(long now, int fps) {
      return (fps > 0 && fps < 45) || (backoffUntil != 0 && now - backoffUntil < 0)
         || (lastFrame != 0 && now - lastFrame >= 50_000_000L);
   }

   private int grant(long gameTick, int limit, double distanceSquared, int requested,
                     boolean strong, boolean scrape, boolean stressed, int sources, boolean broad, int configuredLimit) {
      if (tick != gameTick) {
         tick = gameTick;
         tickSpent = 0;
         tickBonus = 0;
      }
      if (!(distanceSquared <= 48 * 48) || limit <= 0 || requested <= 0) return 0;
      if (stressed) limit /= 2;
      if (distanceSquared > 24 * 24) {
         // Leave at least half of the tick for closer events even if distant packets arrive first.
         limit /= 2;
         requested = Math.min(requested, 2);
      } else if (!broad && (distanceSquared > CLOSE_SQUARED || limit < FULL)) {
         requested = (requested + 1) / 2;
      }
      if (scrape) {
         limit /= 3;
         requested = Math.min(requested, stressed ? 1 : 2);
      } else if (!strong) {
         limit = limit * 3 / 4;
      }
      // Keep ordinary shares available for later packets, but charge the bonus against the hard cap.
      int spent = Math.max(tickSpent, frameSpent);
      int total = Math.max(tickSpent + tickBonus, frameSpent + frameBonus);
      if (sources > 1) {
         // Give the first remainder shares one extra particle, e.g. 72 / 5 -> 15,15,14,14,14.
         int share = limit / sources;
         if (spent < (share + 1) * (limit % sources)) share++;
         requested = Math.min(requested, share);
      }
      int available = Math.min(limit - spent, (broad ? limit : configuredLimit) - total);
      int granted = Math.max(0, Math.min(requested, available));
      tickSpent += granted;
      frameSpent += granted;
      peak = Math.max(peak, total + granted);
      return granted;
   }

   int peak() {
      return peak;
   }
}
