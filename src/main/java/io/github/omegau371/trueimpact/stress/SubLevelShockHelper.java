package io.github.omegau371.trueimpact.stress;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.physics.LoadCell;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.network.ImpactBurst;
import io.github.omegau371.trueimpact.sable.SableFeedback;
import io.github.omegau371.trueimpact.sable.FractureRepair;
import java.util.HashMap;
import java.util.Map;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Server-side Sable bridge for whole-structure inertial crash disintegration. */
public final class SubLevelShockHelper {
   private static final int COOLDOWN_TICKS = 6;
   private static final HashMap<Body, Long> LAST_SHOCK_TICK = new HashMap<>();
   private record Body(String dimension, int id) {}

   private SubLevelShockHelper() {}

   public static void clear() {
      LAST_SHOCK_TICK.clear();
   }

   public static double execute(ServerLevel level, ServerSubLevel sl, ServerLevelPlot plot,
                             DeferredSublevelDamageEvent event,
                             int originX, int originY, int originZ, double speedMs,
                             double work, List<LoadCell> supports) {
      if (!ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING || !ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE
            || !ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE || sl.isRemoved()) return 0;
      if (!StructuralShock.qualifies(speedMs, work)) return 0;

      int id = sl.getRuntimeId();
      long now = level.getGameTime();
      Body body = new Body(event.levelKey(), id);
      Long previous = LAST_SHOCK_TICK.get(body);
      if (previous != null && now - previous < COOLDOWN_TICKS) return 0;

      var box = plot.getBoundingBox();
      long sx = 1L + box.maxX() - box.minX();
      long sy = 1L + box.maxY() - box.minY();
      long sz = 1L + box.maxZ() - box.minZ();
      if (sx < 1 || sy < 1 || sz < 1 || sx * sy * sz > StructuralShock.MAX_SCAN_CELLS * 4L) return 0;

      if (LAST_SHOCK_TICK.size() > 2048) LAST_SHOCK_TICK.clear();
      LAST_SHOCK_TICK.put(body, now);
      BlockPos center = plot.getCenterBlock();
      List<StructuralShock.Cell> cells = new ArrayList<>();
      Long2ObjectOpenHashMap<BlockState> stateMap = new Long2ObjectOpenHashMap<>();
      Long2ObjectOpenHashMap<BlockState> coverMap = new Long2ObjectOpenHashMap<>();

      for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
         var chunk = plot.getChunk(plot.toLocal(new ChunkPos(pos)));
         if (chunk == null) continue;
         BlockState st = chunk.getBlockState(pos);
         if (st.isAir() || st.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) continue;
         float hardness = st.getDestroySpeed(level, pos);
         if (!Float.isFinite(hardness) || hardness < 0) continue;
         BlockState cover = DisguisedMaterialResolver.resolve(level, pos, st);
         String bid = BuiltInRegistries.BLOCK.getKey(cover.getBlock()).toString();
         MaterialClass mc = MaterialThresholdProfile.classify(bid);
         boolean full = Block.isShapeFullBlock(st.getCollisionShape(level, pos));
         double breakJ = MaterialThresholdProfile.threshold(mc) * MaterialThresholdProfile.breakMultiplier(mc);
         int lx = pos.getX() - center.getX(), ly = pos.getY() - center.getY(), lz = pos.getZ() - center.getZ();
         long key = StressPropagator.pack(lx, ly, lz);
         var axis = net.minecraft.world.level.block.RotatedPillarBlock.AXIS;
         int fibres = mc == MaterialClass.WOOD && cover.hasProperty(axis)
            ? 3 << (2 * cover.getValue(axis).ordinal()) : 0;
         cells.add(new StructuralShock.Cell(lx, ly, lz, mc, full, breakJ, fibres, cover.getBlock()));
         stateMap.put(key, st);
         coverMap.put(key, cover);
         if (cells.size() > StructuralShock.MAX_SCAN_CELLS) return 0;
      }

      if (cells.size() < StructuralShock.MIN_STRUCTURE_BLOCKS) return 0;
      boolean guarded = GlueStore.anyCreative(sl);
      Map<BlockPos,Double> incident = guarded ? new HashMap<>() : Map.of();
      // Grid direction points out of the striking face. Propagation travels inward.
      var wave = ImpactWave.solve(cells,originX,originY,originZ,-event.gridDirX(),-event.gridDirY(),
         -event.gridDirZ(),speedMs,work,1.0,supports,SubLevelReinforcement.of(sl),
         guarded ? (c,j) -> incident.put(center.offset(c.lx(),c.ly(),c.lz()),j) : null);
      double spent = ImpactBudget.consumed(work,wave.fractureJ(),wave.dissipatedJ(),wave.residualJ());
      List<StructuralShock.Cell> victims = wave.failures();
      if (ImpactRuntimeConfig.LOG_PHASE3A) {
         TrueImpactMod.LOGGER.info("[TI-WAVE] body={} cells={} rounds={} input={} fracture={} loss={} residual={} failures={}",
            id,cells.size(),wave.rounds(),work,wave.fractureJ(),wave.dissipatedJ(),wave.residualJ(),victims.size());
      }
      if (victims.isEmpty()) return spent;

      if (FractureRepair.preferPieces()) {
         var failed = new java.util.LinkedHashMap<BlockPos,BlockState>();
         for (var v : victims) {
            failed.put(center.offset(v.lx(), v.ly(), v.lz()), stateMap.get(StressPropagator.pack(v.lx(), v.ly(), v.lz())));
         }
         FractureRepair.separate(level, sl, failed, event, incident);
      }
      var dropTool = TrueImpactMod.resolveDropTool(event.kImpact());
      int broken = 0;
      String levelKey = level.dimension().location().toString();
      for (StructuralShock.Cell v : victims) {
         if (sl.isRemoved()) break;
         long key = StressPropagator.pack(v.lx(), v.ly(), v.lz());
         BlockPos abs = center.offset(v.lx(), v.ly(), v.lz());
         BlockState current = level.getBlockState(abs);
         BlockState orig = stateMap.get(key);
         if (current.isAir() || current != orig) continue;
         var be = dropTool != null && orig.hasBlockEntity() ? level.getBlockEntity(abs) : null;
         if (!SableFeedback.destroy(level, sl, abs, coverMap.get(key), event, wave.fractureJ() / victims.size(),
               ImpactBurst.FAST_IMPACT, GlueRule.SHOCK, guarded ? incident.get(abs) : 0)) {
            continue;
         }
         SublevelDamageAccumulator.resetChangedCover(levelKey, id, v.lx(), v.ly(), v.lz(), null,
            breaker -> level.destroyBlockProgress(breaker, abs, -1));
         if (dropTool != null) Block.dropResources(orig, level, abs, be, null, dropTool);
         broken++;
      }

      if (broken > 0) {
         TrueImpactMod.LOGGER.debug("[TI-SHOCK] sl={} speed={}m/s kImpact={}J shattered={}/{} cells",
            id, String.format("%.1f", speedMs), String.format("%.0f", event.kImpact()), broken, cells.size());
      }
      return spent;
   }
}
