package io.github.omegau371.trueimpact.stress;

/**
 * One uninterrupted overload at one weak section. A sample is a measurement, not a hit.
 * Require three agreeing observations, then integrate excess load in simulation time.
 */
public final class SustainedLoad {
   private Object target;
   private long last;
   private int consecutive;
   private double fraction;

   public double sample(Object section, double ratio, long tick, int interval) {
      if (section == null || !Double.isFinite(ratio) || ratio <= 1 || interval <= 0) {
         reset();
         return 0;
      }
      if (!section.equals(target) || tick < last || tick - last > 2L * interval) {
         reset();
         target = section;
         last = tick;
         consecutive = 1;
         return 0;
      }
      if (tick == last) return fraction;
      long elapsed = tick - last;
      last = tick;
      if (++consecutive >= 3) {
         // At twice capacity failure takes two seconds after settling. Cap the
         // rate and each increment so even extreme overload gives a warning.
         double delta = Math.min(0.4, Math.min(ratio - 1, 2) * elapsed / 40.0);
         fraction = Math.min(1, fraction + delta);
      }
      return fraction;
   }

   public void reset() {
      target = null;
      consecutive = 0;
      fraction = 0;
   }
}
