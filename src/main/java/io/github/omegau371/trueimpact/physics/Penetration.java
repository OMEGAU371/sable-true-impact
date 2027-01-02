package io.github.omegau371.trueimpact.physics;

/** A terrain penetration can restore translational speed only along the incoming normal. */
public final class Penetration {
   private Penetration() {}

   public static int struckCell(double coordinate, double normal) {
      return (int)Math.floor(coordinate + 0.1 * normal);
   }

   public static boolean affordable(double budget, double structure, double terrain, double cost) {
      return cost > 0 && Double.isFinite(budget) && structure >= 0 && terrain >= 0
         && structure + terrain + cost <= budget;
   }

   /** Work incident on a projected footprint, for glue checks only. Each occupied column
    * has one share. A striker cell can span several columns, a terrain cell only one. */
   public static double incident(double budget, int columns, int covered, double priorInColumn, double remaining) {
      if (columns <= 0 || covered <= 0 || !(budget > 0) || !(remaining > 0)) return 0;
      double share = budget * Math.min(covered,columns) / columns;
      return Math.clamp(share - priorInColumn, 0, remaining);
   }

   public static Path approach(RigidMotion start, double nx, double ny, double nz) {
      if (start == null) return null;
      double norm = Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (!(norm > 1e-9 && Double.isFinite(norm))) return null;
      nx /= norm;
      ny /= norm;
      nz /= norm;
      double speed = nx * start.vx() + ny * start.vy() + nz * start.vz();
      return speed > 0 && Double.isFinite(speed) ? new Path(nx, ny, nz, speed) : null;
   }

   /** The excavation cap limits work, not the kinetic energy travelling through a thin wall.
    * Keep the existing reinjection ceiling for continuous drilling into bulk terrain. */
   public static double residual(double normalEnergy, double excavation, double spent, double loss, boolean thin) {
      if (!(spent >= 0 && loss >= 1 && excavation > 0 && normalEnergy > 0)
            || !Double.isFinite(normalEnergy) || !Double.isFinite(excavation) || !Double.isFinite(loss)) return 0;
      double cost = spent * loss;
      if (cost > excavation) return 0;
      return Math.max(0, (thin ? normalEnergy : Math.min(normalEnergy, excavation)) - cost);
   }

   public record Path(double nx, double ny, double nz, double incoming) {
      /** A high-speed scrape along a pierced wall must not start a second drill down its edge. */
      public boolean direct(RigidMotion motion) {
         double speedSquared = motion.vx()*motion.vx() + motion.vy()*motion.vy() + motion.vz()*motion.vz();
         return 4 * incoming * incoming >= speedSquared;
      }

      public double energy(double mass, double available) {
         return budget(mass, available, Double.MAX_VALUE);
      }

      public double budget(double mass, double available, double cap) {
         if (!(mass > 0 && available > 0 && cap > 0) || !Double.isFinite(mass)
               || !Double.isFinite(available) || !Double.isFinite(cap)) return 0;
         return Math.min(Math.min(available, cap), 0.5 * mass * incoming * incoming);
      }

      /** Preserve the solver's tangent. No push through a still-solid wall or around a failed break. */
      public Change restore(boolean open, double mass, double residual, double speedCap,
            double vx, double vy, double vz) {
         if (!open || !(mass > 0 && residual > 0 && speedCap > 0)
               || !Double.isFinite(mass) || !Double.isFinite(residual) || !Double.isFinite(speedCap)) return null;
         double target = Math.min(Math.min(incoming, speedCap), Math.sqrt(2 * residual / mass));
         double delta = target - (nx * vx + ny * vy + nz * vz);
         if (!(delta > 0 && Double.isFinite(delta))) return null;
         return new Change(nx * delta, ny * delta, nz * delta, target);
      }
   }

   public record Change(double x, double y, double z, double target) {}
}
