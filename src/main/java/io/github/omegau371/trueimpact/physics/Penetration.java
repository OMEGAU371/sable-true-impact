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

   public record Path(double nx, double ny, double nz, double incoming) {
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
