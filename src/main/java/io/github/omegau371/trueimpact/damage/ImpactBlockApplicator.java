package io.github.omegau371.trueimpact.damage;

import java.util.concurrent.ThreadLocalRandom;

public final class ImpactBlockApplicator {
   private ImpactBlockApplicator() {
   }

   public static CompactionRule findRule(String blockId) {
      for (CompactionRule rule : ImpactRuntimeConfig.COMPACTION_RULES) {
         if (rule.fromBlockId().equals(blockId)) {
            return rule;
         }
      }

      return null;
   }

   public static String compactionTarget(String blockId) {
      CompactionRule rule = findRule(blockId);
      return rule == null ? null : rule.toBlockId();
   }

   public static ApplyOutcome checkGates(DeferredDamageEvent event) {
      if (!ImpactRuntimeConfig.ENABLE_COMPACTION) {
         return ApplyOutcome.SKIP_EFFECTS_DISABLED;
      } else if (!Double.isFinite(event.kImpact())) {
         return ApplyOutcome.SKIP_INVALID_ENERGY;
      } else if (event.materialClass() != MaterialThresholdProfile.MaterialClass.SOFT_SOIL) {
         return ApplyOutcome.SKIP_MATERIAL_CLASS;
      } else {
         CompactionRule rule = findRule(event.victimBlock());
         return rule != null && event.kImpact() <= rule.thresholdJ() ? ApplyOutcome.SKIP_BELOW_THRESHOLD : null;
      }
   }

   public static ApplyOutcome tryApply(BlockView view, DeferredDamageEvent event) {
      ApplyOutcome gate = checkGates(event);
      if (gate != null) {
         return gate;
      } else {
         int x = event.posX();
         int y = event.posY();
         int z = event.posZ();
         if (!view.hasChunkAt(x, y, z)) {
            return ApplyOutcome.SKIP_CHUNK_UNLOADED;
         } else {
            String currentBlock = view.getBlockId(x, y, z);
            MaterialThresholdProfile.MaterialClass currentClass = MaterialThresholdProfile.classify(currentBlock);
            if (currentClass != MaterialThresholdProfile.MaterialClass.SOFT_SOIL) {
               return ApplyOutcome.SKIP_BLOCK_MISMATCH;
            } else {
               CompactionRule rule = findRule(event.victimBlock());
               if (rule == null) {
                  return ApplyOutcome.APPLIED_NO_OP;
               } else if (rule.probability() < 1.0 && ThreadLocalRandom.current().nextDouble() >= rule.probability()) {
                  return ApplyOutcome.APPLIED_NO_OP;
               } else {
                  boolean ok = view.setBlock(x, y, z, rule.toBlockId());
                  return ok ? ApplyOutcome.APPLIED : ApplyOutcome.SKIP_SET_FAILED;
               }
            }
         }
      }
   }
}
