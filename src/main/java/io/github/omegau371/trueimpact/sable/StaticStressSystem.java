package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.damage.GameplayMode;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig.StaticStress;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator.AccKey;
import io.github.omegau371.trueimpact.diagnostic.ImpactPerformance;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.stress.SupportStress;
import io.github.omegau371.trueimpact.stress.SustainedLoad;
import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** One bounded round-robin scan across all dimensions. All access is on the server thread. */
public final class StaticStressSystem {
   private StaticStressSystem() {}

   // A weak cell can share several loaded faces. Overload time belongs to one seam only.
   private record Section(long geometry, AccKey key, SupportStress.Mode mode, int face) {
      static int face(SupportStress.Peak peak) {
         var a = peak.cell();
         var b = peak.other();
         return b == null ? 0 : b.x() - a.x() + 2 * (b.y() - a.y()) + 3 * (b.z() - a.z());
      }
   }
   public record Reading(int id, String status, int blocks, int supports, double ratio, SupportStress.Peak peak,
                         SupportStress.Snapshot sample, long geometry) {
      public Reading(int id, String status, int blocks, int supports, double ratio, SupportStress.Peak peak,
                     SupportStress.Snapshot sample) {
         this(id, status, blocks, supports, ratio, peak, sample, 0);
      }

      public Reading(int id, String status, int blocks, int supports, double ratio, SupportStress.Peak peak) {
         this(id, status, blocks, supports, ratio, peak, null, 0);
      }
   }

   private static final class History {
      final long firstSeen;
      final SustainedLoad load = new SustainedLoad();
      long lastScan = Long.MIN_VALUE;
      long round;
      AccKey crack;

      History(long now) { firstSeen = now; }

      void release(ServerSubLevel body) {
         if (crack == null) return;
         var key = crack;
         crack = null;
         SublevelDamageAccumulator.releaseStaticLoad(key, progress -> {});
      }

      void reset(ServerSubLevel body) {
         release(body);
         load.reset();
      }
   }

   private static final Map<ServerSubLevel, History> history = new IdentityHashMap<>();
   private static final ArrayDeque<ServerSubLevel> queue = new ArrayDeque<>();
   private static long round, nextRound, budgetTick = Long.MIN_VALUE;
   private static int spent, inspectionSpent;
   private static StaticStress previousSettings;
   private static GameplayMode previousMode;

   public static void clear() {
      history.forEach((body, h) -> h.reset(body));
      history.clear();
      queue.clear();
      nextRound = round = 0;
      previousSettings = null;
      previousMode = null;
      budgetTick = Long.MIN_VALUE;
   }

   private static boolean reserve(long now, int cost, StaticStress settings, boolean inspection) {
      if (budgetTick != now) {
         budgetTick = now;
         spent = inspectionSpent = 0;
      }
      // Operators share a bounded allowance. Their queries cannot postpone a scheduled scan.
      if (cost > settings.maxCells() - (inspection ? inspectionSpent : spent)) return false;
      if (inspection) inspectionSpent += cost;
      else spent += cost;
      ImpactPerformance.staticScan(cost);
      return true;
   }

   public static boolean damageAllowed() {
      var settings = ImpactRuntimeConfig.STATIC_STRESS;
      // Sable has no reliable creator field. Treat unknown builds as player-owned.
      return settings.enabled() && settings.damageBuilds() && ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE
         && ImpactRuntimeConfig.GAMEPLAY_MODE.allowsStructureDamage()
         && ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING;
   }

   public static void tick(MinecraftServer server) {
      var settings = ImpactRuntimeConfig.STATIC_STRESS;
      var mode = ImpactRuntimeConfig.GAMEPLAY_MODE;
      if (!settings.enabled() || !ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE || !mode.allowsStructureDamage()) {
         if (previousSettings != null) clear();
         return;
      }
      if (previousSettings != settings || previousMode != mode) {
         // A read-only inspection may have consumed part of this tick's budget.
         long previousBudgetTick = budgetTick;
         clear();
         budgetTick = previousBudgetTick;
         previousSettings = settings;
         previousMode = mode;
      }
      long now = server.getTickCount();
      if (queue.isEmpty()) {
         if (now < nextRound) return;
         nextRound = now + settings.intervalTicks();
         round++;
         for (ServerLevel level : server.getAllLevels()) {
            var container = SubLevelContainer.getContainer(level);
            if (container == null) continue;
            for (ServerSubLevel body : container.getAllSubLevels()) {
               if (body.isRemoved()) continue;
               History h = history.computeIfAbsent(body, k -> new History(now));
               h.round = round;
               queue.addLast(body);
            }
         }
         history.entrySet().removeIf(entry -> {
            if (entry.getValue().round == round) return false;
            entry.getValue().reset(entry.getKey());
            return true;
         });
      }
      for (int i = 0; i < 64 && !queue.isEmpty(); i++) {
         var body = queue.peekFirst();
         var h = history.get(body);
         if (body.isRemoved() || server.getLevel(body.getLevel().dimension()) != body.getLevel()) {
            h.reset(body);
            queue.removeFirst();
            continue;
         }
         int cost = StaticStressScan.cost(body);
         if (cost == 0 || cost > settings.maxCells()) {
            h.reset(body);
            queue.removeFirst();
            if (settings.log()) TrueImpactMod.LOGGER.info("[TI-STATIC] sl={} status=oversize", body.getRuntimeId());
            continue;
         }
         // A previous round may have spanned more than one tick. Keep postponed
         // bodies in order instead of discarding a scan and breaking continuity.
         if (h.lastScan != Long.MIN_VALUE && now - h.lastScan < settings.intervalTicks()) break;
         if (!reserve(now, cost, settings, false)) break; // keep this body at the head for the next tick
         queue.removeFirst();
         h.lastScan = now;
         try {
            var result = StaticStressScan.read(body, settings, cost, StaticStressScan.Purpose.DAMAGE);
            boolean allowed = damageAllowed() && now - h.firstSeen >= settings.graceTicks();
            double progress = update(body, h, result, now, settings, allowed);
            if (settings.log()) TrueImpactMod.LOGGER.info(
               "[TI-STATIC] tick={} sl={} status={} blocks={} supports={} ratio={} progress={} allowed={} peak={}",
               now, body.getRuntimeId(), result.status(), result.blocks(), result.supports(),
               result.ratio(), progress, allowed, result.peak());
         } catch (RuntimeException error) {
            h.reset(body);
            TrueImpactMod.LOGGER.warn("[TI-STATIC] Cannot evaluate body {}", body.getRuntimeId(), error);
         }
      }
   }

   private static double update(ServerSubLevel body, History h, StaticStressScan.Result result,
         long now, StaticStress settings, boolean allowed) {
      var peak = result.peak();
      if (!allowed || peak == null || result.ratio() <= 1 || body.isRemoved()) {
         h.reset(body);
         return 0;
      }
      var cell = peak.cell();
      var level = body.getLevel();
      var key = new AccKey(level.dimension().location().toString(), body.getRuntimeId(),
         cell.x(), cell.y(), cell.z(), cell.material());
      if (h.crack != null && !key.equals(h.crack)) h.release(body);
      var section = new Section(result.geometry(), key, peak.mode(), Section.face(peak));
      double progress = h.load.sample(section, result.ratio(), now, settings.intervalTicks());
      if (progress <= 0 || (!ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION && progress < 1)) {
         h.release(body);
         return progress;
      }
      var plot = body.getPlot();
      BlockPos target = plot.getCenterBlock().offset(cell.x(), cell.y(), cell.z());
      var state = level.getBlockState(target);
      var material = DisguisedMaterialResolver.resolve(level, target, state);
      if (state.isAir() || GlueStore.protectedAt(level, target, GlueRule.WEIGHT, 0)
            || state.getDestroySpeed(level, target) < 0 || material.getDestroySpeed(level, target) < 0
            || !(cell.capacityJ() > 0) || !Double.isFinite(cell.capacityJ())) {
         h.reset(body);
         return 0;
      }
      String id = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
      String identity = state == material ? id : BuiltInRegistries.BLOCK.getKey(state.getBlock()) + "|" + id;
      SublevelDamageAccumulator.resetChangedCover(key.levelKey(), key.runtimeId(), cell.x(), cell.y(), cell.z(),
         identity, breaker -> {});
      var snap = SublevelDamageAccumulator.setStaticLoad(key, identity, cell.capacityJ(), progress, level.getGameTime());
      h.crack = key;
      if (TrueImpactMod.finishCellDamage(level, body, plot, plot.getEmbeddedLevelAccessor(), state,
            snap.accumulatedJ(), snap, null)) {
         if (settings.log()) TrueImpactMod.LOGGER.info("[TI-STATIC] fracture sl={} local=({},{},{}) material={} mode={}",
            key.runtimeId(), cell.x(), cell.y(), cell.z(), id, peak.mode());
         h.crack = null;
         h.load.reset();
      }
      return progress;
   }

   /** Inspect once, even when automatic scans are off. Never advances the damage clock. */
   public static Reading inspect(ServerLevel level, Vec3 position, int id) {
      return inspect(level, position, id, false);
   }

   /** On-demand face details from one server-thread scan. A skipped reading has no sample. */
   public static Reading inspectJoints(ServerLevel level, Vec3 position, int id) {
      return inspect(level, position, id, true);
   }

   private static Reading inspect(ServerLevel level, Vec3 position, int id, boolean collectJoints) {
      var container = SubLevelContainer.getContainer(level);
      ServerSubLevel chosen = null;
      double closest = Double.POSITIVE_INFINITY;
      if (container != null) {
         for (ServerSubLevel body : container.getAllSubLevels()) {
            if (body.isRemoved() || (id >= 0 && body.getRuntimeId() != id)) continue;
            var origin = body.logicalPose().position();
            double d = origin.distanceSquared(position.x, position.y, position.z);
            if (d < closest) {
               chosen = body;
               closest = d;
            }
         }
      }
      if (chosen == null) return new Reading(id, "missing", 0, 0, 0, null);
      return inspect(chosen, collectJoints, null);
   }

   /** An already authenticated body needs neither a nearest-body search nor a runtime-ID lookup. */
   static Reading inspectJoints(ServerSubLevel body, Map<SupportStress.Cell, Block> materials) {
      return inspect(body, true, materials);
   }

   private static Reading inspect(ServerSubLevel chosen, boolean collectJoints, Map<SupportStress.Cell, Block> materials) {
      int cost = StaticStressScan.cost(chosen);
      var settings = ImpactRuntimeConfig.STATIC_STRESS;
      if (cost == 0 || cost > settings.maxCells()) return new Reading(chosen.getRuntimeId(), "oversize", 0, 0, 0, null);
      if (!reserve(chosen.getLevel().getServer().getTickCount(), cost, settings, true))
         return new Reading(chosen.getRuntimeId(), "budget", 0, 0, 0, null);
      var result = StaticStressScan.read(chosen, settings, cost,
         collectJoints ? StaticStressScan.Purpose.JOINTS : StaticStressScan.Purpose.INSPECT, materials);
      return new Reading(chosen.getRuntimeId(), result.status(), result.blocks(), result.supports(), result.ratio(),
         result.peak(), result.sample(), result.geometry());
   }
}
