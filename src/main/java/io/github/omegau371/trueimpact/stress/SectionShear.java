package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.glue.GlueRule;
import java.util.ArrayList;
import java.util.List;

/** Single-impact, axis-aligned section estimate. Coordinates are plot-local block indices. */
public final class SectionShear {
   private SectionShear() {}

   public static final int MAX_CELLS = 8192;
   public static final int MAX_LENGTH = 256;
   private static final int MAX_SECTION = 4;
   private static final double SLIP_METERS = 0.04;
   private static final double WORK_FRACTION = 0.10;

   public record Cell(int x, int y, int z, double mass, double capacityJ, MaterialClass material, double gain) {
      public Cell(int x, int y, int z, double mass, double capacityJ) {
         this(x,y,z,mass,capacityJ,MaterialClass.GENERIC,1);
      }

      public Cell(int x, int y, int z, double mass, double capacityJ, MaterialClass material) {
         this(x,y,z,mass,capacityJ,material,1);
      }

      int index(int axis) { return axis == 0 ? x : axis == 1 ? y : z; }
   }

   public record Load(double force, double[] normal, double[] low, double[] high) {}
   public record Cut(int axis, int plane, double workJ, double capacityJ, List<Cell> cells, double incidentJ) {
      public Cut(int axis, int plane, double workJ, double capacityJ, List<Cell> cells) {
         this(axis,plane,workJ,capacityJ,cells,workJ/cells.size());
      }
   }

   public static Cut select(List<Cell> cells, Load load, double impactJ) {
      return select(cells, load, impactJ, null);
   }

   public static Cut select(List<Cell> cells, Load load, double impactJ, JointReinforcement glue) {
      if (cells.isEmpty() || cells.size() > MAX_CELLS || !(impactJ > 0) || !Double.isFinite(impactJ)
            || !(load.force > 0) || !Double.isFinite(load.force)) return null;
      double best = 0;
      Cut result = null;
      for (int axis = 0; axis < 3; axis++) {
         double n = load.normal[axis];
         double transverse = load.force * Math.sqrt(Math.max(0, 1 - n * n));
         if (!(transverse > 0) || !(load.low[axis] <= load.high[axis])) continue;
         int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
         for (Cell c : cells) {
            min = Math.min(min, c.index(axis));
            max = Math.max(max, c.index(axis));
         }
         long length = 1L + max - min;
         if (length < 7 || length > MAX_LENGTH) continue;
         int size = (int)length;
         double[] mass = new double[size], capacity = new double[size];
         int[] count = new int[size];
         double total = 0;
         for (Cell c : cells) {
            if (!(c.mass > 0) || !Double.isFinite(c.mass) || !(c.capacityJ > 0)) return null;
            int i = c.index(axis) - min;
            mass[i] += c.mass;
            total += c.mass;
            capacity[i] += c.capacityJ;
            count[i]++;
         }
         double left = 0;
         for (int i = 1; i < size - 1; i++) {
            left += mass[i - 1];
            double right = total - left - mass[i];
            if (count[i] == 0 || count[i] > MAX_SECTION || !Double.isFinite(capacity[i])
                  || Math.min(left, right) < total * 0.1) continue;
            int plane = i + min;
            // All supporting contacts must lie well to one side, including simultaneous contacts.
            double farMass;
            if (load.high[axis] <= plane - 3) farMass = right;
            else if (load.low[axis] >= plane + 4) farMass = left;
            else continue;
            double work = Math.min(WORK_FRACTION * impactJ, transverse * SLIP_METERS * farMass / total);
            // Prefer a balanced neck over flaking off a small end. Break ties near midspan.
            double balance = 4 * left * right / ((left + right) * (left + right));
            double centrality = 1 - Math.abs(2.0 * i / (size - 1) - 1);
            double score = work / capacity[i] * balance * (0.5 + 0.5 * centrality);
            if ((glue == null || count[i] == 1) && (score <= best || work < 0.2 * capacity[i])) continue;
            List<Cell> section = new ArrayList<>(count[i]);
            for (Cell c : cells) if (c.index(axis) == plane) section.add(c);
            // A disconnected decorative piece cannot transmit the load between both sides.
            double incidentJ = work / count[i];
            if (!bridges(section, cells, axis, load.high[axis] <= plane - 3, glue, incidentJ)) continue;
            double threshold = capacity[i];
            if (glue != null) {
               // A protected strand still carries mass, but its share of the work remains
               // available to the impact. Never concentrate it onto the other strands.
               if (section.size() < count[i]) work *= (double)section.size() / count[i];
               threshold = 0;
               for (Cell cell : section) threshold += cell.capacityJ * cell.gain;
               score = work / threshold * balance * (0.5 + 0.5 * centrality);
               if (score <= best || work < 0.2 * threshold) continue;
            }
            best = score;
            result = new Cut(axis, plane, work, threshold, List.copyOf(section), incidentJ);
         }
      }
      return result;
   }

   private static boolean bridges(List<Cell> section, List<Cell> cells, int axis, boolean fromLow,
                                  JointReinforcement glue, double incidentJ) {
      for (int i = section.size()-1; i >= 0; i--) {
         Cell c = section.get(i);
         Cell before = null, after = null;
         for (Cell other : cells) {
            if (other.index((axis+1)%3) != c.index((axis+1)%3)
                  || other.index((axis+2)%3) != c.index((axis+2)%3)) continue;
            int delta = other.index(axis) - c.index(axis);
            if (delta == -1) before = other;
            if (delta == 1) after = other;
            if (before != null && after != null) break;
         }
         if (before == null || after == null) return false;
         if (glue == null) continue;
         if (glue.protectedAt(c.x,c.y,c.z,GlueRule.SHEAR,incidentJ)) {
            section.remove(i);
            continue;
         }
         // Follow the incoming load. A bond on the back or side of this voxel is a different seam.
         Cell source = fromLow ? before : after;
         double gain = glue.impact(c.x,c.y,c.z,2*axis + (fromLow ? 1 : 0),c.material,source.material);
         if (gain > 1) section.set(i,new Cell(c.x,c.y,c.z,c.mass,c.capacityJ,c.material,gain));
      }
      return !section.isEmpty();
   }
}
