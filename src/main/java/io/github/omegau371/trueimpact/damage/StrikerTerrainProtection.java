package io.github.omegau371.trueimpact.damage;

/**
 * 结构撞地形的撞击物保护(0.5.17:铁块高速撞石头,铁块反而碎)。
 *
 * 结构 vs 结构已有 hardness split(见 TrueImpactMod 第 1098-1138 行),但结构 vs 地形
 * 的接触(enqueueEmbeddedContact 硬编码 otherRuntimeId=-1)没有,导致撞击物承受全量
 * effectiveKImpact。iron_block 与 stone 的 vanilla breakThresholdJ 相同(blastResist
 * 都是 6,489.8J),无法区分,所以这里用 TI 自己的材质等级 threshold。
 *
 * 返回 [0,1] 的 share,撞击物不显著硬于 terrain 时返回 1.0(无衰减)。share 只衰减
 * 撞击物(Path 3A)承受的能量;terrain 受害者走 Path 1(worldKImpact)独立分发,不受影响。
 */
public final class StrikerTerrainProtection {
   private StrikerTerrainProtection() {
   }

   public static double computeShare(
      MaterialThresholdProfile.MaterialClass striker,
      MaterialThresholdProfile.MaterialClass victim,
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
}
