package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.observation.BodySnapshot;

/** Bounded evidence collected by Sable's voxel hooks before Rapier truncates the contact list. */
final class TerrainRecovery {
   static final int NATIVE_LIMIT = 100;
   private static final int SAMPLE_LIMIT = 4;
   // The callback is taken during a substep, the pose at the end of the step. Reject large
   // discrepancies rather than searching the world or guessing which face made contact.
   private static final double SLOP = 0.15;

   final int id;
   private final Sample[] samples = new Sample[SAMPLE_LIMIT];
   private int size;
   private int footprint;
   private int weakest;

   TerrainRecovery(int id) {
      this.id = id;
   }

   /** Keep a few distinct cells per body. Repeated solver contacts cannot crowd out a neighbour. */
   void offer(int px, int py, int pz, int x, int y, int z, double wx, double wy, double wz,
         double speed, boolean firstAtSpeed) {
      if (!withinCell(wx, x) || !withinCell(wy, y) || !withinCell(wz, z)) return;
      if (firstAtSpeed) footprint++;
      // The solver repeats every contact vertex. Once full, equal or slower samples
      // cannot replace even the weakest entry, but still count toward the footprint.
      if (size == samples.length && speed <= samples[weakest].speed) return;
      int slot = size;
      for (int i = 0; i < size; i++) {
         Sample old = samples[i];
         if (old.x == x && old.y == y && old.z == z && old.px == px && old.py == py && old.pz == pz) {
            if (speed <= old.speed) return;
            slot = i;
            break;
         }
      }
      if (slot == size) {
         if (size < samples.length) size++;
         else slot = weakest;
      }
      samples[slot] = new Sample(px, py, pz, x, y, z, wx, wy, wz, speed);
      weakest = 0;
      for (int i = 1; i < size; i++) if (samples[i].speed < samples[weakest].speed) weakest = i;
   }

   private static boolean withinCell(double point, int cell) {
      return Math.abs(point - (cell + 0.5)) <= 0.5 + SLOP;
   }

   int size() { return size; }
   int footprint() { return footprint; }
   Sample sample(int index) { return samples[index]; }

   record Contact(double cx, double cy, double cz, DrivingProtection.Hit hit, double energy) {}

   record Sample(int px, int py, int pz, int x, int y, int z, double wx, double wy, double wz, double speed) {
      /** At a voxel edge, accept a face only when exactly one axis fits the measured approach. */
      Contact confirm(BodySnapshot body, double[] start, double minSpeed) {
         if (!body.comValid() || !body.velocityReadValid() || start == null || start.length < 3 || !(speed > minSpeed)) return null;
         double[] r = SableImpactCapture.rotateVec(body,
            px + 0.5 - body.comX(), py + 0.5 - body.comY(), pz + 0.5 - body.comZ());
         double ax = x + 0.5 - body.posX() - r[0];
         double ay = y + 0.5 - body.posY() - r[1];
         double az = z + 0.5 - body.posZ() - r[2];
         double nx = face(ax, wx, x), ny = face(ay, wy, y), nz = face(az, wz, z);
         if (nx == 0 && ny == 0 && nz == 0) return null;

         // Work in double precision relative to the centre of mass. Keep a point on a voxel
         // edge inside the actual struck plot cell, even at large world and plot coordinates.
         double[] cp = SableImpactCapture.rotateVecInverse(body, wx - body.posX(), wy - body.posY(), wz - body.posZ());
         double cx = inside(cp[0], px + 0.5 - body.comX());
         double cy = inside(cp[1], py + 0.5 - body.comY());
         double cz = inside(cp[2], pz + 0.5 - body.comZ());
         if (!Double.isFinite(cx) || !Double.isFinite(cy) || !Double.isFinite(cz)) return null;
         double rx = wx - body.posX(), ry = wy - body.posY(), rz = wz - body.posZ();
         double sx = start.length >= 6 ? start[3] : body.angVelX();
         double sy = start.length >= 6 ? start[4] : body.angVelY();
         double sz = start.length >= 6 ? start[5] : body.angVelZ();
         if (!matches(nx * (start[0] + sy*rz - sz*ry), minSpeed)) nx = 0;
         if (!matches(ny * (start[1] + sz*rx - sx*rz), minSpeed)) ny = 0;
         if (!matches(nz * (start[2] + sx*ry - sy*rx), minSpeed)) nz = 0;
         if (Math.abs(nx) + Math.abs(ny) + Math.abs(nz) != 1) return null;
         var hit = DrivingProtection.terrain(body, start, cx, cy, cz, nx, ny, nz, minSpeed);
         if (hit == null) return null;
         // Sable reports an unsigned normal speed. It bounds the available work, but cannot
         // establish the direction of approach or replace the measured compression test.
         double energy = 0.5 * body.massKpg() * Math.min(hit.energySpeedSq(), speed * speed);
         return Double.isFinite(energy) ? new Contact(cx, cy, cz, hit, SableImpactCapture.capKImpact(energy, body)) : null;
      }

      private boolean matches(double closing, double minSpeed) {
         // A few substeps of gravity may separate the tick-start sample and the hook.
         return closing > minSpeed && Math.abs(closing - speed) <= Math.max(0.75, 0.2 * speed);
      }

      private static double face(double separation, double point, int block) {
         if (!(Math.abs(Math.abs(separation) - 1) <= 2 * SLOP)) return 0;
         double sign = Math.signum(separation);
         return Math.abs(point - (block + 0.5 - 0.5 * sign)) <= SLOP ? sign : 0;
      }

      private static double inside(double point, double centre) {
         double offset = point - centre;
         if (!(Math.abs(offset) <= 0.5 + SLOP)) return Double.NaN;
         return centre + Math.clamp(offset, -0.499999, 0.499999);
      }
   }
}
