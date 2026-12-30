package io.github.omegau371.trueimpact.damage;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;

/** Share of normal impact work absorbed by the striker when the supporting terrain yields. */
public final class StrikerTerrainProtection {
   private StrikerTerrainProtection() {
   }

   public static double computeShare(MaterialClass striker, MaterialClass victim) {
      return computeShare(striker, victim, ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE,
         ImpactRuntimeConfig.STRUCTURE_VS_TERRAIN_SPLIT_COEFFICIENT);
   }

   public static double computeShare(
      MaterialClass striker,
      MaterialClass victim,
      double tolerance,
      double splitCoeff
   ) {
      double sT = MaterialThresholdProfile.threshold(striker);
      double vT = MaterialThresholdProfile.threshold(victim);
      if (sT <= 0.0 || vT <= 0.0) {
         return 1.0;
      }

      if (!(sT > vT * tolerance)) {
         return 1.0;
      }

      return splitCoeff * vT / (sT + vT);
   }

   /**
    * A collapsing floor cannot push back with more work than its most confined cell can
    * sustain. This bound follows ConfinementFactor's per-face cap. Leave equal/harder
    * contacts and unbreakable ground free to damage even a well-supported striker.
    */
   public static double compressionWork(double work, double share, double floorBreakJ) {
      if (share >= 1.0 || !(floorBreakJ > 0.0)) return work * share;
      double ceiling = floorBreakJ * (1.0 + ImpactRuntimeConfig.CONFINEMENT_PER_FACE_CAP);
      return Math.min(work, ceiling) * share;
   }

   /** Split once per loaded striker cell. The separate penetration budget uses the face share. */
   public static double cellWork(double work, MaterialClass striker, MaterialClass victim, double floorBreakJ) {
      double share = computeShare(striker, victim);
      return striker == MaterialClass.METAL ? compressionWork(work, share, floorBreakJ) : work * share;
   }

   /** Can this layer transmit enough work to crush an outer cell, even at maximum confinement? */
   public static boolean canCrushOuterCell(MaterialClass striker, MaterialClass victim, double ownBreakJ, double floorBreakJ) {
      return striker != MaterialClass.METAL || !ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_TERRAIN_YIELD
         || cellWork(Double.MAX_VALUE, striker, victim, floorBreakJ) >= ownBreakJ;
   }
}
