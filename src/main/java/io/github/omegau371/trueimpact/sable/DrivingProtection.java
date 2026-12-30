package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.observation.BodySnapshot;
import java.util.Map;

/** Narrow-phase contact kinematics. No world access or dependence on the callback's total speed. */
final class DrivingProtection {
   private DrivingProtection() {}

   /** Unit direction from A to B. The energy term is twice the compression work per unit reduced mass. */
   record Hit(double dx, double dy, double dz, double tangentialSpeed, double deltaSpeed, double energySpeedSq, double closingSpeed) {
      // Cosmetic threshold in blocks per second. Preserve the measured speed when inertia limits the work.
      boolean fastImpact() { return closingSpeed >= 10.0 && Double.isFinite(closingSpeed); }

      Hit reversed() {
         return new Hit(-dx, -dy, -dz, tangentialSpeed, deltaSpeed, energySpeedSq, closingSpeed);
      }
   }

   static Hit evaluate(double[] data, int base, BodySnapshot a, BodySnapshot b,
         Map<Integer, double[]> starts, double minSpeed) {
      if (!(data[base + 2] > 0) || !Double.isFinite(data[base + 2])) return null;
      double[] va = a == null ? null : starts.get(a.runtimeId());
      double[] vb = b == null ? null : starts.get(b.runtimeId());
      if (!valid(a, va) || !valid(b, vb)) return null;

      // Terrain normals are already in world space. For two bodies rotate A's local outward normal.
      double nx = data[base + 3], ny = data[base + 4], nz = data[base + 5];
      if (b == null) {
         nx = -data[base + 6];
         ny = -data[base + 7];
         nz = -data[base + 8];
      } else if (a != null) {
         double[] n = SableImpactCapture.rotateVec(a, nx, ny, nz);
         nx = n[0];
         ny = n[1];
         nz = n[2];
      }
      double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (!(length > 1e-9) || !Double.isFinite(length)) return null;
      nx /= length;
      ny /= length;
      nz /= length;

      // Rapier reports each body's contact point relative to its centre of mass.
      // A world point is never used as a lever arm, even at the world border.
      Motion ma = motion(a, va, data[base+9], data[base+10], data[base+11]);
      Motion mb = motion(b, vb, data[base+12], data[base+13], data[base+14]);
      return ContactMass.limit(evaluate(ma, mb, nx, ny, nz, minSpeed),
         a, va, data[base+9], data[base+10], data[base+11],
         b, vb, data[base+12], data[base+13], data[base+14]);
   }

   /** Same approach and compression test for a corroborated full-cube terrain contact. */
   static Hit terrain(BodySnapshot body, double[] start, double cx, double cy, double cz,
         double nx, double ny, double nz, double minSpeed) {
      if (body == null || !valid(body, start)) return null;
      return ContactMass.limit(evaluate(motion(body, start, cx, cy, cz), Motion.STATIONARY, nx, ny, nz, minSpeed),
         body, start, cx, cy, cz, null, null, 0, 0, 0);
   }

   private static Hit evaluate(Motion ma, Motion mb, double nx, double ny, double nz, double minSpeed) {
      double vx = ma.vx - mb.vx, vy = ma.vy - mb.vy, vz = ma.vz - mb.vz;
      double closing = vx * nx + vy * ny + vz * nz;
      if (!(closing > minSpeed)) return null;
      double after = (ma.afterX - mb.afterX) * nx + (ma.afterY - mb.afterY) * ny + (ma.afterZ - mb.afterZ) * nz;
      // Ignore nearly steady pressure. A rebound has already reached peak compression, even
      // when its outgoing speed equals the incoming speed and the kinetic-energy loss is zero.
      double remaining = Math.max(0.0, after);
      double delta = closing - remaining;
      if (!Double.isFinite(after) || !(delta > Math.min(0.2, minSpeed * 0.1))) return null;
      double energySpeedSq = delta * (closing + remaining);
      double tangentSq = vx * vx + vy * vy + vz * vz - closing * closing;
      if (!Double.isFinite(energySpeedSq) || !Double.isFinite(tangentSq)) return null;
      return new Hit(nx, ny, nz, Math.sqrt(Math.max(0, tangentSq)), delta, energySpeedSq, closing);
   }

   /** Candidate only. A sharp, mostly axial stop still needs proof of an occupied surface. */
   static Hit abruptStop(BodySnapshot body, double[] start, double minSpeed) {
      if (body == null || !valid(body, start)) return null;
      double x = start[0] - body.linVelX(), y = start[1] - body.linVelY(), z = start[2] - body.linVelZ();
      double max = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
      if (!(max >= 4 && max * max >= 0.85 * (x * x + y * y + z * z))) return null;
      int axis = max == Math.abs(x) ? 0 : max == Math.abs(y) ? 1 : 2;
      double sign = Math.signum(axis == 0 ? x : axis == 1 ? y : z);
      double closing = start[axis] * sign;
      if (!(closing > Math.max(5, minSpeed) && max >= 0.65 * closing)) return null;
      double remaining = Math.max(0, closing - max);
      double energySpeedSq = closing * closing - remaining * remaining;
      if (!Double.isFinite(energySpeedSq)) return null;
      return new Hit(axis == 0 ? sign : 0, axis == 1 ? sign : 0, axis == 2 ? sign : 0,
         0, closing - remaining, energySpeedSq, closing);
   }

   /**
    * Intersect the stopped voxel's centre line with the actual obstacle box. Coordinates are
    * relative to the centre. Only the facing axis may cross a boundary, so a floor or side
    * wall cannot corroborate horizontal braking. A fast projectile can be partly embedded.
    */
   static double overlap(Hit axis, double x0, double y0, double z0, double x1, double y1, double z1) {
      if (axis.dx == 0 && !(x0 < 0 && x1 > 0)
            || axis.dy == 0 && !(y0 < 0 && y1 > 0)
            || axis.dz == 0 && !(z0 < 0 && z1 > 0)) return Double.NaN;
      double a = x0 * axis.dx + y0 * axis.dy + z0 * axis.dz;
      double b = x1 * axis.dx + y1 * axis.dy + z1 * axis.dz;
      double entry = Math.min(a, b), exit = Math.max(a, b);
      if (entry > 0.5 || exit <= -0.5) return Double.NaN;
      return 0.5 * (Math.max(entry, -0.5) + Math.min(exit, 0.5));
   }

   private static boolean valid(BodySnapshot body, double[] start) {
      return body == null || (body.velocityReadValid() && start != null && start.length >= 3
         && body.massKpg() > 0 && Double.isFinite(body.massKpg()));
   }

   private record Motion(double vx, double vy, double vz, double afterX, double afterY, double afterZ) {
      static final Motion STATIONARY = new Motion(0, 0, 0, 0, 0, 0);
   }

   private static Motion motion(BodySnapshot body, double[] start, double cx, double cy, double cz) {
      if (body == null) return Motion.STATIONARY;
      double[] r = SableImpactCapture.rotateVec(body, cx, cy, cz);
      // Legacy snapshots only supplied linear velocity. Never invent a change of spin.
      double wx = start.length >= 6 ? start[3] : body.angVelX();
      double wy = start.length >= 6 ? start[4] : body.angVelY();
      double wz = start.length >= 6 ? start[5] : body.angVelZ();
      return new Motion(
         start[0] + wy * r[2] - wz * r[1],
         start[1] + wz * r[0] - wx * r[2],
         start[2] + wx * r[1] - wy * r[0],
         body.linVelX() + body.angVelY() * r[2] - body.angVelZ() * r[1],
         body.linVelY() + body.angVelZ() * r[0] - body.angVelX() * r[2],
         body.linVelZ() + body.angVelX() * r[1] - body.angVelY() * r[0]);
   }
}
