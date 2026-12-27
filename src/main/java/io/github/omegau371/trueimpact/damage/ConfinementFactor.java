package io.github.omegau371.trueimpact.damage;

public final class ConfinementFactor {
   static final double GRAVITY = 9.8;
   static final double[][] FACE_NORMALS = new double[][]{
      {0.0, 1.0, 0.0}, {0.0, -1.0, 0.0}, {0.0, 0.0, -1.0}, {0.0, 0.0, 1.0}, {1.0, 0.0, 0.0}, {-1.0, 0.0, 0.0}
   };

   private ConfinementFactor() {
   }

   public static double compute(double[] neighborCrackJ, double victimCrackJ) {
      return compute(neighborCrackJ, victimCrackJ, Double.NaN, Double.NaN, Double.NaN);
   }

   public static double compute(double[] neighborCrackJ, double victimCrackJ, double dirX, double dirY, double dirZ) {
      if (!(victimCrackJ <= 0.0) && Double.isFinite(victimCrackJ)) {
         int n = Math.min(neighborCrackJ.length, FACE_NORMALS.length);
         boolean directional = Double.isFinite(dirX) && Double.isFinite(dirY) && Double.isFinite(dirZ);
         double sum = 0.0;
         double weightSum = 0.0;

         for (int i = 0; i < n; i++) {
            double weight;
            if (directional) {
               double[] fn = FACE_NORMALS[i];
               double dot = fn[0] * dirX + fn[1] * dirY + fn[2] * dirZ;
               weight = Math.max(0.0, Math.min(1.0, ImpactRuntimeConfig.CONFINEMENT_DIRECTION_BASE + ImpactRuntimeConfig.CONFINEMENT_DIRECTION_AMPLITUDE * dot));
            } else {
               weight = 1.0;
            }

            weightSum += weight;
            if (neighborCrackJ[i] > 0.0 && weight > 0.0) {
               double ratio = Double.isFinite(neighborCrackJ[i]) ? neighborCrackJ[i] / victimCrackJ : ImpactRuntimeConfig.CONFINEMENT_PER_FACE_CAP;
               sum += weight * Math.min(ratio, ImpactRuntimeConfig.CONFINEMENT_PER_FACE_CAP);
            }
         }

         return weightSum > 0.0 ? sum / weightSum : 0.0;
      } else {
         return 0.0;
      }
   }

   public static double overburdenEnergyJ(double overburdenDepthBlocks, double densityKgM3) {
      if (!(overburdenDepthBlocks <= 0.0) && !(densityKgM3 <= 0.0) && Double.isFinite(overburdenDepthBlocks)) {
         double sableScaleDensity = densityKgM3 / 1000.0;
         return overburdenDepthBlocks * sableScaleDensity * 9.8 * ImpactRuntimeConfig.OVERBURDEN_EFFICIENCY;
      } else {
         return 0.0;
      }
   }

   public static int dynamicRadius(double impactEnergyJ) {
      if (impactEnergyJ <= 0.0) {
         return 1;
      } else {
         int r = (int)Math.ceil(Math.log(impactEnergyJ / 50.0) / Math.log(2.0));
         return Math.max(1, Math.min(5, r));
      }
   }
}
