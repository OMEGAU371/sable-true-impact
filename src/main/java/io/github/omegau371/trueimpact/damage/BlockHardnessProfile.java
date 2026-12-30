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

   /**
    * Iron storage blocks and stone share blast resistance 6. For normal terrain impacts only,
    * use the square root of their vanilla hardness ratio (5 vs 1.5) as a toughness bonus.
    * Keep crack onset, shear joints, other metals and structure-vs-structure priority unchanged.
    */
   public static double compressionThresholdJ(float hardness, float blastResist, String blockId) {
      double base = breakThresholdJ(hardness, blastResist, blockId);
      if (base == Double.MAX_VALUE || !"minecraft:iron_block".equals(blockId)) return base;
      return base * Math.sqrt(5.0 / 1.5);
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
