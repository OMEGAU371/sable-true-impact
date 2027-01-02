package io.github.omegau371.trueimpact.stress;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.EmbeddedPlotLevelAccessor;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.sable.SableFeedback;
import io.github.omegau371.trueimpact.sable.FractureRepair;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class SubLevelFractureHelper {
   private SubLevelFractureHelper() {}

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
      execute(parent, accessor, hostLevel, plotCenter, localX, localY, localZ, kImpact, cpX, cpY, cpZ, null);
   }

   public static void execute(ServerSubLevel parent, EmbeddedPlotLevelAccessor accessor, ServerLevel hostLevel,
      BlockPos plotCenter, int localX, int localY, int localZ, double kImpact, double cpX, double cpY,
      double cpZ, DeferredSublevelDamageEvent hit) {
      if (!ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING || !ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE
            || !Double.isFinite(kImpact) || kImpact <= 0.0 || parent.isRemoved()) return;

      double dirX = localX + 0.5 - cpX;
      double dirY = localY + 0.5 - cpY;
      double dirZ = localZ + 0.5 - cpZ;
      double len = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
      if (Double.isFinite(len) && len > 0.001) {
         dirX /= len;
         dirY /= len;
         dirZ /= len;
      } else {
         dirX = dirY = dirZ = 0.0;
      }

      try {
         // The BFS samples the same neighbours repeatedly. Cache only for this impact.
         var samples = new Object2ObjectOpenHashMap<BlockPos, Sample>();
         var cursor = new BlockPos.MutableBlockPos();
         StressPropagator.BlockSampler sampler = (x, y, z) -> {
            cursor.set(plotCenter.getX() + x, plotCenter.getY() + y, plotCenter.getZ() + z);
            Sample cached = samples.get(cursor);
            if (cached == null) {
               // Only immutable keys escape the lookup, including into third-party block code.
               BlockPos pos = cursor.immutable();
               cached = sample(parent, hostLevel, pos);
               samples.put(pos, cached);
            }
            return cached.material();
         };
         var candidates = StressPropagator.propagateWithWork(localX, localY, localZ, kImpact, sampler,
            StressPropagator.DEFAULT_MAX_RADIUS, dirX, dirY, dirZ, SubLevelReinforcement.of(parent));

         if (FractureRepair.preferPieces()) {
            var failed = new java.util.LinkedHashMap<BlockPos,BlockState>();
            boolean guarded = GlueStore.anyCreative(parent);
            java.util.Map<BlockPos,Double> incident = guarded ? new java.util.HashMap<>() : java.util.Map.of();
            for (var c : candidates) {
               BlockPos pos = plotCenter.offset(c.lx(), c.ly(), c.lz());
               Sample original = samples.get(pos);
               if (original != null && original.breakable()) failed.put(pos, original.state());
               if (guarded) incident.put(pos,c.incidentJ());
            }
            FractureRepair.separate(hostLevel, parent, failed, hit, incident);
         }
         // Re-read every candidate after separations and any native splitting.
         for (var candidate : candidates) {
            if (parent.isRemoved()) break;
            BlockPos local = new BlockPos(candidate.lx(), candidate.ly(), candidate.lz());
            BlockPos abs = plotCenter.offset(local);
            Sample original = samples.get(abs);
            // An earlier break may have removed a neighbouring panel or changed its cover.
            if (original == null || !original.breakable() || !original.equals(sample(parent, hostLevel, abs))) continue;

            var tool = TrueImpactMod.resolveDropTool(kImpact);
            BlockState state = original.state();
            var entity = state.hasBlockEntity() ? hostLevel.getBlockEntity(abs) : null;
            if (!SableFeedback.destroy(hostLevel, parent, abs, original.cover(), hit, candidate.joules(), 0,
                  GlueRule.SHOCK, candidate.incidentJ())) continue;
            clearDamage(parent.getRuntimeId(), local, abs, hostLevel);

            if (tool != null) Block.dropResources(state, hostLevel, abs, entity, null, tool);
            if (ImpactRuntimeConfig.LOG_STRESS) {
               TrueImpactMod.LOGGER.info("[TI-STRESS] secondary fracture at local={} abs={} material={}",
                  local, abs, original.material());
            }
         }
      } catch (RuntimeException | LinkageError error) {
         TrueImpactMod.LOGGER.warn("[TI-STRESS] Secondary fracture stopped for body {}", parent.getRuntimeId(), error);
      }
   }

   private record Sample(BlockState state, BlockState cover, MaterialClass material, boolean breakable) {
      private static final Sample EMPTY = new Sample(null, null, null, false);
   }

   private static Sample sample(ServerSubLevel parent, ServerLevel level, BlockPos abs) {
      var plot = parent.getPlot();
      var chunk = plot.getChunk(plot.toLocal(new ChunkPos(abs)));
      if (chunk == null) return Sample.EMPTY;
      BlockState state = chunk.getBlockState(abs);
      if (state.isAir() || state.getCollisionShape(level, abs).isEmpty()) return Sample.EMPTY;
      // Unbreakable hosts still provide support. No thin cover can make them destructible.
      float hardness = state.getDestroySpeed(level, abs);
      if (!Float.isFinite(hardness) || hardness < 0) {
         return new Sample(state, state, MaterialClass.HIGH_STRENGTH, false);
      }
      BlockState cover = DisguisedMaterialResolver.resolve(level, abs, state);
      MaterialClass material = MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(cover.getBlock()).toString());
      return new Sample(state, cover, material, true);
   }

   private static void clearDamage(int id, BlockPos local, BlockPos abs, ServerLevel level) {
      // The player may have changed a cover since its last crack overlay.
      SublevelDamageAccumulator.resetChangedCover(level.dimension().location().toString(), id, local.getX(), local.getY(), local.getZ(), null,
         breaker -> level.destroyBlockProgress(breaker, abs, -1));
   }
}
