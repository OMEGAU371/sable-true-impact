package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.observation.BodySnapshot;

/** Normal contact work, expressed per unit of the translational reduced mass used by the queues. */
final class ContactMass {
   private ContactMass() {}

   /**
    * Keep the velocity prefix used by diagnostics and particle emission. Copy the six independent
    * entries of the local inverse inertia tensor once, before the solver or damage changes the plot.
    */
   static double[] capture(double vx, double vy, double vz, double wx, double wy, double wz,
         double xx, double yy, double zz, double xy, double xz, double yz) {
      double minor = xx * yy - xy * xy;
      double determinant = minor * zz + 2 * xy * xz * yz - xx * yz * yz - yy * xz * xz;
      if (!(xx > 0 && minor > 0 && determinant > 0) || !Double.isFinite(determinant)) {
         return new double[]{vx, vy, vz, wx, wy, wz};
      }
      return new double[]{vx, vy, vz, wx, wy, wz, xx, yy, zz, xy, xz, yz};
   }

   static DrivingProtection.Hit limit(DrivingProtection.Hit hit,
         BodySnapshot a, double[] va, double ax, double ay, double az,
         BodySnapshot b, double[] vb, double bx, double by, double bz) {
      if (hit == null) return null;
      double before = normal(va, hit) - normal(vb, hit);
      double after = normal(a, hit) - normal(b, hit);
      // A large face can arrest translation across many supports at once. Do not arbitrarily
      // discount that measured centre-of-mass compression because the first point is a corner.
      double bulk = before > 0 ? Math.max(0, before * before - Math.pow(Math.max(0, after), 2)) : 0;
      if (bulk >= hit.energySpeedSq()) return hit;
      double inverseMass = (a == null ? 0 : 1 / a.massKpg()) + (b == null ? 0 : 1 / b.massKpg());
      double spin = compliance(a, va, ax, ay, az, hit) + compliance(b, vb, bx, by, bz, hit);
      // 1 / m_contact = 1 / m_reduced + sum[(r × n)^T I^-1 (r × n)].
      // Each bound describes the same event. Never add the translation and tip estimates.
      double point = hit.energySpeedSq() * (inverseMass / (inverseMass + spin));
      double energy = Math.max(bulk, point);
      if (!(energy > 0) || !Double.isFinite(energy)) return null;
      double scale = energy / hit.energySpeedSq();
      return new DrivingProtection.Hit(hit.dx(), hit.dy(), hit.dz(), hit.tangentialSpeed(),
         hit.deltaSpeed() * scale, energy, hit.closingSpeed());
   }

   private static double compliance(BodySnapshot body, double[] start,
         double cx, double cy, double cz, DrivingProtection.Hit hit) {
      if (body == null) return 0;
      if (start.length < 12) return Double.POSITIVE_INFINITY;
      double[] n = SableImpactCapture.rotateVecInverse(body, hit.dx(), hit.dy(), hit.dz());
      double x = cy * n[2] - cz * n[1];
      double y = cz * n[0] - cx * n[2];
      double z = cx * n[1] - cy * n[0];
      double q = start[6] * x * x + start[7] * y * y + start[8] * z * z
         + 2 * (start[9] * x * y + start[10] * x * z + start[11] * y * z);
      return q >= 0 && Double.isFinite(q) ? q : Double.POSITIVE_INFINITY;
   }

   private static double normal(double[] start, DrivingProtection.Hit hit) {
      return start == null ? 0 : start[0] * hit.dx() + start[1] * hit.dy() + start[2] * hit.dz();
   }

   private static double normal(BodySnapshot body, DrivingProtection.Hit hit) {
      return body == null ? 0 : body.linVelX() * hit.dx() + body.linVelY() * hit.dy() + body.linVelZ() * hit.dz();
   }
}
