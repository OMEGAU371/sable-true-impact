package io.github.omegau371.trueimpact.damage;

public final class BlockHardnessProfile {
   private BlockHardnessProfile() {
   }

   public static double crackThresholdJ(float hardness, float blastResist) {
      if (hardness < 0.0F) {
         return Double.MAX_VALUE;
      } else if (blastResist <= 0.0F) {
         return ImpactRuntimeConfig.CRACK_MIN;
      } else {
         double raw = ImpactRuntimeConfig.CRACK_COEFF * Math.pow((double)blastResist, ImpactRuntimeConfig.CRACK_EXPONENT);
         return Math.min(ImpactRuntimeConfig.CRACK_MAX, Math.max(ImpactRuntimeConfig.CRACK_MIN, raw));
      }
   }

   public static double breakThresholdJ(float hardness, float blastResist) {
      double crack = crackThresholdJ(hardness, blastResist);
      if (crack == Double.MAX_VALUE) {
         return Double.MAX_VALUE;
      } else {
         double breakMult = ImpactRuntimeConfig.BREAK_BASE
            + Math.pow((double)Math.max(0.0F, blastResist), ImpactRuntimeConfig.BREAK_EXPONENT) * ImpactRuntimeConfig.BREAK_COEFF;
         return crack * breakMult;
      }
   }

   public static double crackThresholdJ(float hardness, float blastResist, String blockId) {
      double base = crackThresholdJ(hardness, blastResist);
      return base == Double.MAX_VALUE ? base : base * strengthMultiplier(blockId);
   }

   public static double breakThresholdJ(float hardness, float blastResist, String blockId) {
      double base = breakThresholdJ(hardness, blastResist);
      return base == Double.MAX_VALUE ? base : base * strengthMultiplier(blockId);
   }

   private static double strengthMultiplier(String blockId) {
      if (blockId == null) {
         return 1.0;
      } else {
         for (BlockStrengthOverride o : ImpactRuntimeConfig.BLOCK_STRENGTH_OVERRIDES) {
            if (o.blockId().equals(blockId)) {
               return o.multiplier();
            }
         }

         return 1.0;
      }
   }
}
