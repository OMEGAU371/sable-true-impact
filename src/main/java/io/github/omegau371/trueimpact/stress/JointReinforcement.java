package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.stress.SupportStress.Cell;

/** Local, positive-axis seam lookup. The bare cell's strength and existing damage are never rewritten. */
@FunctionalInterface
public interface JointReinforcement extends SupportStress.Reinforcement {
   int kind(int x, int y, int z, int axis);

   default boolean protectedAt(int x, int y, int z) {
      return kind(x,y,z,0) == 3 || kind(x-1,y,z,0) == 3
         || kind(x,y,z,1) == 3 || kind(x,y-1,z,1) == 3
         || kind(x,y,z,2) == 3 || kind(x,y,z-1,2) == 3;
   }

   /** A plain kind-only lookup represents the original fully protected creative coating. */
   default boolean protectedAt(int x, int y, int z, int type, double incidentJ) {
      return protectedAt(x,y,z);
   }

   @Override default boolean protects(Cell cell) {
      return protectedAt(cell.x(), cell.y(), cell.z(), GlueRule.WEIGHT, 0);
   }

   /** Inspection reports actual forces and capacities even at locked endpoints. */
   default SupportStress.Reinforcement inspection() { return this::factor; }

   @Override default double factor(Cell low, Cell high, int axis) {
      return gain(kind(low.x(), low.y(), low.z(), axis), low.material(), high.material(), false);
   }

   /** Positive and negative traversals of one physical face address the same coating. */
   default double impact(int x, int y, int z, int direction, MaterialClass from, MaterialClass to) {
      return impact(x,y,z,direction,from,to,false);
   }

   /** Full collision cubes are known to overlap exactly. Avoid a second pair of plot reads. */
   default double impact(int x, int y, int z, int direction, MaterialClass from, MaterialClass to, boolean fullCubes) {
      int axis = direction / 2;
      if ((direction & 1) != 0) {
         if (axis == 0) x--;
         else if (axis == 1) y--;
         else z--;
      }
      int type = kind(x, y, z, axis);
      if (type != 1 && type != 2) return 1;
      // Static capacity already includes the contact patch. For dynamic cell models only
      // the added resistance scales with the bonded area, preserving bare-cell calibration.
      double gain = gain(type, from, to, true);
      return fullCubes ? gain : 1 + (gain - 1) * area(x,y,z,axis);
   }

   default double area(int x, int y, int z, int axis) { return 1; }

   // Only the portion arriving through a reinforced face has reduced fracture demand.
   // This is a weight, not an energy sink. All transmitted work remains in the pulse.
   static double relief(double work, double gain) {
      return gain > 1 ? work * (1 - 1/gain) : 0;
   }

   static double fractureCost(double bareCost, double work, double relief) {
      return relief > 0 ? bareCost / (1 - relief/work) : bareCost;
   }

   static double gain(int kind, MaterialClass a, MaterialClass b, boolean impact) {
      if (kind != 1 && kind != 2) return 1;
      double bond = impact && kind == 2 ? 2 : 1.5;
      return Math.min(bond, Math.min(limit(a), limit(b)));
   }

   // Relative substrate-failure ceilings. A brittle or loose face can tear away
   // before an intact bond fails. The weaker material limits both directions.
   private static double limit(MaterialClass material) {
      if (material == null) return 1;
      return switch (material) {
         case SOFT_SOIL -> 1.1;
         case BRITTLE -> 1.25;
         default -> 2;
      };
   }
}
