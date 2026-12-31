package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import java.util.List;

import io.github.omegau371.trueimpact.physics.LoadCell;

/** Bounded approximation of load paths in a face-connected voxel frame. */
public final class StructuralShock {
   public static final double MIN_CRASH_SPEED_MS = 9.0;
   public static final double MIN_CRASH_ENERGY_J = 1200.0;
   public static final int MIN_STRUCTURE_BLOCKS = 12;
   public static final int MAX_SCAN_CELLS = 8192;
   public static final int MAX_BREAKS_PER_SHOCK = 420;

   private StructuralShock() {}

   /** Pure-data voxel descriptor used by both live server execution and headless unit tests. */
   public record Cell(int lx, int ly, int lz, MaterialClass material, boolean fullCube, double breakThresholdJ, int axisMask, Object kind) {
      public Cell(int x, int y, int z, MaterialClass material, boolean full, double threshold, int axis) {
         this(x,y,z,material,full,threshold,axis,material);
      }
      public Cell(int x, int y, int z, MaterialClass material, boolean full, double threshold) {
         this(x,y,z,material,full,threshold,0);
      }
   }

   /** Project the pre-solver velocity at contact onto the world-space impact normal. */
   public static double effectiveCrashSpeed(DeferredSublevelDamageEvent event) {
      if (Double.isFinite(event.closingSpeed())) return Math.abs(event.closingSpeed());
      var m = event.motion();
      double x = event.impactDirX(), y = event.impactDirY(), z = event.impactDirZ();
      double length = Math.sqrt(x*x + y*y + z*z);
      if (m == null || !(length > 1e-8)) return 0;
      var v = m.at(event.visX(), event.visY(), event.visZ());
      return Math.abs(v.x()*x + v.y()*y + v.z()*z) / length;
   }

   public static boolean qualifies(double speed, double work) {
      return Double.isFinite(speed) && Double.isFinite(work)
         && speed >= MIN_CRASH_SPEED_MS && work >= MIN_CRASH_ENERGY_J;
   }

   public static double soilReaction(double work, double confinement) {
      // Allow loose soil to yield. More surrounding material limits how far it can move.
      return work * (0.12 + 0.88 * Math.clamp(confinement, 0.0, 1.0));
   }

   static List<Cell> selectFailures(List<Cell> cells, int x, int y, int z,
                                    double speed, double work, double scale) {
      return selectFailures(cells, x, y, z, speed, work, scale, List.of());
   }

   static List<Cell> selectFailures(List<Cell> cells, int x, int y, int z,
                                    double speed, double work, double scale, List<LoadCell> contacts) {
      if (!qualifies(speed, work) || !(scale > 0) || !Double.isFinite(scale)
            || cells.size() < MIN_STRUCTURE_BLOCKS || cells.size() > MAX_SCAN_CELLS) return List.of();
      return ImpactWave.solve(cells,x,y,z,0,1,0,speed,work,scale,contacts).failures();
   }
}
