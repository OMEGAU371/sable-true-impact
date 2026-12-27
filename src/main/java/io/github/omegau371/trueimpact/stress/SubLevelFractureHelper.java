package io.github.omegau371.trueimpact.stress;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.FrontierPredicate;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.GatherResult;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.GatherResult.State;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.EmbeddedPlotLevelAccessor;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class SubLevelFractureHelper {
   private static final int MAX_GATHER_BLOCKS = 4096;
   private static final int[][] DIRS = new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

   private SubLevelFractureHelper() {
   }

   public static void execute(
      ServerSubLevel parent,
      EmbeddedPlotLevelAccessor accessor,
      ServerLevel hostLevel,
      BlockPos plotCenter,
      int localX,
      int localY,
      int localZ,
      double kImpact,
      double cpX,
      double cpY,
      double cpZ
   ) {
      try {
         executeInternal(parent, accessor, hostLevel, plotCenter, localX, localY, localZ, kImpact, cpX, cpY, cpZ);
      } catch (Throwable var16) {
         TrueImpactMod.LOGGER.warn("[TI-STRESS] SubLevelFractureHelper failed: {} {}", var16.getClass().getSimpleName(), var16.getMessage());
      }
   }

   private static void executeInternal(
      ServerSubLevel parent,
      EmbeddedPlotLevelAccessor accessor,
      ServerLevel hostLevel,
      BlockPos plotCenter,
      int localX,
      int localY,
      int localZ,
      double kImpact,
      double cpX,
      double cpY,
      double cpZ
   ) {
      double dirX = (double)localX + 0.5 - cpX;
      double dirY = (double)localY + 0.5 - cpY;
      double dirZ = (double)localZ + 0.5 - cpZ;
      double len = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
      if (len > 0.001) {
         dirX /= len;
         dirY /= len;
         dirZ /= len;
      } else {
         dirX = 0.0;
         dirY = 0.0;
         dirZ = 0.0;
      }

      StressPropagator.BlockSampler sampler = (lx, ly, lz) -> {
         try {
            BlockState s = accessor.getBlockState(new BlockPos(lx, ly, lz));
            return s != null && !s.isAir() ? MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString()) : null;
         } catch (Throwable var5x) {
            return null;
         }
      };
      List<StressPropagator.FractureCandidate> candidates = StressPropagator.propagate(localX, localY, localZ, kImpact, sampler, 5, dirX, dirY, dirZ);
      if (!candidates.isEmpty()) {
         if (ImpactRuntimeConfig.LOG_STRESS) {
            TrueImpactMod.LOGGER
               .info(
                  "[TI-STRESS] propagate from ({},{},{}) kImpact={}J → {} candidates",
                  new Object[]{localX, localY, localZ, String.format("%.1f", kImpact), candidates.size()}
               );
         }

         Set<BlockPos> removedAbsPos = new HashSet<>();
         removedAbsPos.add(plotCenter.offset(localX, localY, localZ));

         for (StressPropagator.FractureCandidate fc : candidates) {
            BlockPos localPos = new BlockPos(fc.lx(), fc.ly(), fc.lz());

            BlockState state;
            try {
               state = accessor.getBlockState(localPos);
            } catch (Throwable var39) {
               continue;
            }

            if (state != null && !state.isAir()) {
               BlockPos absPos = plotCenter.offset(fc.lx(), fc.ly(), fc.lz());
               if (hostLevel.hasChunkAt(absPos)) {
                  Block.dropResources(state, hostLevel, absPos, null, null, ItemStack.EMPTY);

                  boolean broke;
                  try {
                     broke = accessor.destroyBlock(localPos, false, null, 512);
                  } catch (Throwable var38) {
                     continue;
                  }

                  if (broke) {
                     removedAbsPos.add(absPos);
                     MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                     SublevelDamageAccumulator.removeEntry(new SublevelDamageAccumulator.AccKey(parent.getRuntimeId(), fc.lx(), fc.ly(), fc.lz(), mc));
                     if (ImpactRuntimeConfig.LOG_STRESS) {
                        TrueImpactMod.LOGGER.info("[TI-STRESS] secondary fracture at local=({},{},{}) abs={}", new Object[]{fc.lx(), fc.ly(), fc.lz(), absPos});
                     }
                  }
               }
            }
         }

         if (removedAbsPos.size() > 1) {
            FrontierPredicate predicate = (fromPos, fromState, toPos, toState, dir) -> !removedAbsPos.contains(toPos);
            Set<BlockPos> alreadyAssigned = new HashSet<>(removedAbsPos);
            List<GatherResult> components = new ArrayList<>();

            for (BlockPos removed : removedAbsPos) {
               for (int[] d : DIRS) {
                  BlockPos seed = removed.offset(d[0], d[1], d[2]);
                  if (!alreadyAssigned.contains(seed) && hostLevel.hasChunkAt(seed)) {
                     if (hostLevel.getBlockState(seed).isAir()) {
                        alreadyAssigned.add(seed);
                     } else {
                        GatherResult result = SubLevelAssemblyHelper.gatherConnectedBlocks(seed, hostLevel, 4096, predicate);
                        if (result.assemblyState() == State.SUCCESS && !result.blocks().isEmpty()) {
                           components.add(result);
                           alreadyAssigned.addAll(result.blocks());
                        }
                     }
                  }
               }
            }

            if (components.size() > 1) {
               if (ImpactRuntimeConfig.LOG_STRESS) {
                  TrueImpactMod.LOGGER.info("[TI-STRESS] split detected: {} components from sl={}", components.size(), parent.getRuntimeId());
               }

               int largestIdx = 0;

               for (int i = 1; i < components.size(); i++) {
                  if (components.get(i).blocks().size() > components.get(largestIdx).blocks().size()) {
                     largestIdx = i;
                  }
               }

               for (int ix = 0; ix < components.size(); ix++) {
                  if (ix != largestIdx) {
                     GatherResult comp = components.get(ix);
                     BlockPos origin = (BlockPos)comp.blocks().iterator().next();

                     try {
                        ServerSubLevel newSublevel = SubLevelAssemblyHelper.assembleBlocks(hostLevel, origin, comp.blocks(), comp.boundingBox());
                        if (newSublevel != null) {
                           newSublevel.setSplitFrom(parent, parent.lastNetworkedPose());
                           if (ImpactRuntimeConfig.LOG_STRESS) {
                              TrueImpactMod.LOGGER
                                 .info(
                                    "[TI-STRESS] assembled new sl={} ({} blocks) splitFrom sl={}",
                                    new Object[]{newSublevel.getRuntimeId(), comp.blocks().size(), parent.getRuntimeId()}
                                 );
                           }
                        }
                     } catch (Throwable var37) {
                        TrueImpactMod.LOGGER.warn("[TI-STRESS] assembleBlocks failed: {} {}", var37.getClass().getSimpleName(), var37.getMessage());
                     }
                  }
               }
            }
         }
      }
   }
}
