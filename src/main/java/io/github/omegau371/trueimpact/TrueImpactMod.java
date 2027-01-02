package io.github.omegau371.trueimpact;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.EmbeddedPlotLevelAccessor;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import io.github.omegau371.trueimpact.command.DamageCommand;
import io.github.omegau371.trueimpact.command.GameplayModeCommand;
import io.github.omegau371.trueimpact.command.PerfCommand;
import io.github.omegau371.trueimpact.command.StressCommand;
import io.github.omegau371.trueimpact.glue.GlueContent;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.sable.StaticStressSystem;
import io.github.omegau371.trueimpact.sable.DiagramServer;
import io.github.omegau371.trueimpact.network.DiagramRequest;
import io.github.omegau371.trueimpact.storage.DamageSession;
import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.damage.GameplayMode;
import io.github.omegau371.trueimpact.diagnostic.ImpactPerformance;
import io.github.omegau371.trueimpact.command.DiagnosticCommand;
import io.github.omegau371.trueimpact.command.StatusCommand;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.damage.ApplyOutcome;
import io.github.omegau371.trueimpact.damage.BlockDamageAccumulator;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import io.github.omegau371.trueimpact.sable.ShearContacts;
import io.github.omegau371.trueimpact.stress.SectionShear;
import io.github.omegau371.trueimpact.stress.ImpactBudget;
import io.github.omegau371.trueimpact.sable.SplitMotion;
import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.BlockStrengthOverride;
import io.github.omegau371.trueimpact.damage.BlockView;
import io.github.omegau371.trueimpact.damage.CompactionRule;
import io.github.omegau371.trueimpact.damage.ConfinementFactor;
import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.DamageFeedbackTracker;
import io.github.omegau371.trueimpact.damage.DamageState;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredWorldContactEvent;
import io.github.omegau371.trueimpact.damage.DeferredWorldContactQueue;
import io.github.omegau371.trueimpact.damage.ImpactBlockApplicator;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialPropertiesProfile;
import io.github.omegau371.trueimpact.damage.MaterialResponsePlan;
import io.github.omegau371.trueimpact.damage.MaterialResponsePlanner;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.Phase3ADamage;
import io.github.omegau371.trueimpact.damage.StrikerTerrainProtection;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.damage.VictimInfo;
import io.github.omegau371.trueimpact.diagnostic.ExperimentLog;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import io.github.omegau371.trueimpact.observation.DiagnosticStateManager;
import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.physics.Penetration;
import io.github.omegau371.trueimpact.physics.ProjectedFace;
import io.github.omegau371.trueimpact.sable.SableEventBridge;
import io.github.omegau371.trueimpact.sable.FractureRepair;
import io.github.omegau371.trueimpact.sable.SableImpactCapture;
import io.github.omegau371.trueimpact.stress.StructuralShock;
import io.github.omegau371.trueimpact.stress.SubLevelFractureHelper;
import io.github.omegau371.trueimpact.stress.SubLevelReinforcement;
import io.github.omegau371.trueimpact.stress.SubLevelShockHelper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import io.github.omegau371.trueimpact.network.BurstPacket;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import io.github.omegau371.trueimpact.network.ImpactBreak;
import io.github.omegau371.trueimpact.network.ImpactBurst;
import io.github.omegau371.trueimpact.network.ImpactFeedback;
import io.github.omegau371.trueimpact.sable.SableFeedback;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.fml.event.config.ModConfigEvent.Loading;
import net.neoforged.fml.event.config.ModConfigEvent.Reloading;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockEvent.BreakEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import org.joml.Vector3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod("true_impact")
public class TrueImpactMod {
   public static final Logger LOGGER = LoggerFactory.getLogger("true_impact");
   // Test assertions must never retain destroyed sublevels and their worlds during normal gameplay.
   private static final boolean TRACK_TEST_BREAKS = Boolean.getBoolean("neoforge.gameTestServer");
   public static final Set<Object> PHASE3A_BROKEN_SUBLEVELS = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
   private static final ConcurrentHashMap<Long, Long> GHOST_CONTACT_LAST_HANDLED = new ConcurrentHashMap<>();
   private static final int GHOST_REDIRECT_COOLDOWN_TICKS = 20;
   private static final Map<String, Long2DoubleOpenHashMap> STRIKER_FACE_BREAK_J = new HashMap<>();
   private static final double INDESTRUCTIBLE_BREAK_J = 1.0E9;

   private static void recordStrikerFace(String levelKey, double visX, double visY, double visZ, double strikerBreakJ) {
      if (Double.isFinite(visX) && Double.isFinite(strikerBreakJ)) {
         long key = BlockPos.asLong((int)Math.floor(visX), (int)Math.floor(visY), (int)Math.floor(visZ));
         var faces = STRIKER_FACE_BREAK_J.computeIfAbsent(levelKey, unused -> new Long2DoubleOpenHashMap());
         if (strikerBreakJ > faces.get(key)) faces.put(key, strikerBreakJ);
      }
   }

   private static double lookupStrikerFaceBreakJ(String levelKey, int bx, int by, int bz) {
      // A terrain hit samples up to 125 neighbours. Avoid formatting a new key at each probe.
      var faces = STRIKER_FACE_BREAK_J.get(levelKey);
      if (faces == null) return 0;
      double best = 0;
      for (int dy = -2; dy <= 2; dy++) {
         for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
               best = Math.max(best, faces.get(BlockPos.asLong(bx + dx, by + dy, bz + dz)));
            }
         }
      }
      return best;
   }

   // A broad contact has an exact material partner for each floor cell. Using the point-hit
   // neighbourhood here would cap energy only in a 5x5 square, creating an artificial ring.
   private static double faceStrength(ServerLevel level, DeferredDamageEvent hit) {
      var face = hit.face();
      if (face == null) return lookupStrikerFaceBreakJ(hit.levelKey(), hit.posX(), hit.posY(), hit.posZ());
      var pos = new BlockPos(face.x(), face.y(), face.z());
      var faces = STRIKER_FACE_BREAK_J.get(hit.levelKey());
      if (faces != null && faces.containsKey(pos.asLong())) return faces.get(pos.asLong());
      // Different sampling budgets or rotation can leave a floor cell paired to a real
      // striker outside the selected plate cells. Resolve that material without loading chunks.
      if (level == null || !level.hasChunkAt(pos)) return 0;
      var state = level.getBlockState(pos);
      if (state.isAir()) return 0;
      var material = DisguisedMaterialResolver.resolve(level, pos, state);
      float hardness = material.getDestroySpeed(level, pos);
      float blast = material.getBlock().getExplosionResistance();
      String id = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
      double base = BlockHardnessProfile.compressionThresholdJ(hardness, blast, id);
      double crack = BlockHardnessProfile.crackThresholdJ(hardness, blast, id);
      double[] neighbours = ImpactMaterials.neighborCracks(level, pos, ConfinementFactor.dynamicRadius(hit.kImpact()));
      return base * (1 + ConfinementFactor.compute(neighbours, crack, 0, 1, 0));
   }

   public TrueImpactMod(IEventBus modBus, ModContainer container) {
      GlueContent.register(modBus);
      container.registerConfig(Type.SERVER, TrueImpactConfig.SPEC);
      container.registerConfig(Type.CLIENT, ParticleConfig.SPEC);
      LOGGER.info("True Impact {} initializing", TrueImpactVersion.VERSION);
      modBus.addListener(TrueImpactMod::onConfigLoad);
      modBus.addListener(TrueImpactMod::onConfigReload);
      modBus.addListener(BurstPacket::register);
      if (DistInfo.isDiagramLoaded()) {
         modBus.addListener(DiagramRequest::register);
         NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, TrueImpactMod::afterPhysics);
         DiagnosticStateManager.registerFlushHook(DiagramServer::clear);
      }
      DiagnosticStateManager.registerFlushHook(ImpactFeedback::clear);
      if (DistInfo.isSableLoaded()) DiagnosticStateManager.registerFlushHook(SableFeedback::clear);
      DamageSession.install();
      GlueStore.install();
      NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
      NeoForge.EVENT_BUS.addListener(this::onBlockBreak);
      NeoForge.EVENT_BUS.addListener(this::onServerTick);
      NeoForge.EVENT_BUS.addListener(this::onServerTickPost);
      NeoForge.EVENT_BUS.addListener(this::onServerStopped);
      DiagnosticStateManager.registerFlushHook(DamageFeedbackTracker::clear);
      DiagnosticStateManager.registerFlushHook(MaterialResponsePlanner::clear);
      DiagnosticStateManager.registerFlushHook(CrackOverlayTracker::clear);
      if (DistInfo.isSableLoaded()) DiagnosticStateManager.registerFlushHook(StaticStressSystem::clear);
      DiagnosticStateManager.registerFlushHook(GHOST_CONTACT_LAST_HANDLED::clear);
      DiagnosticStateManager.registerFlushHook(STRIKER_FACE_BREAK_J::clear);
      DiagnosticStateManager.registerFlushHook(ShearContacts::clear);
      DiagnosticStateManager.registerFlushHook(DeferredContraptionDamageQueue::clear);
      DiagnosticStateManager.registerFlushHook(ImpactPerformance::clear);
      if (DistInfo.isSableLoaded()) {
         DiagnosticStateManager.registerFlushHook(ContraptionDamage::clear);
         NeoForge.EVENT_BUS.addListener(SableEventBridge::onForgePrePhysics);
         NeoForge.EVENT_BUS.addListener(SableEventBridge::onForgePostPhysics);
         LOGGER.info("True Impact: Sable detected -- physics events + collision mixins active");
      } else {
         LOGGER.info("True Impact: Sable not found -- all Sable hooks skipped");
      }
   }

   private void onRegisterCommands(RegisterCommandsEvent event) {
      StatusCommand.register(event.getDispatcher());
      DiagnosticCommand.register(event.getDispatcher(), DistInfo.isSableLoaded());
      DamageCommand.register(event.getDispatcher());
      GameplayModeCommand.register(event.getDispatcher());
      PerfCommand.register(event.getDispatcher());
      if (DistInfo.isSableLoaded()) StressCommand.register(event.getDispatcher());
   }

   private void onBlockBreak(BreakEvent event) {
      if (event.getLevel() instanceof ServerLevel level) {
         BlockPos pos = event.getPos();
         String levelKey = level.dimension().location().toString();
         String blockId = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()).toString();
         BlockDamageAccumulator.AccKey key = new BlockDamageAccumulator.AccKey(levelKey, pos.getX(), pos.getY(), pos.getZ(), blockId);
         CrackOverlayTracker.removeEntry(key);
         BlockDamageAccumulator.removeEntry(key);
      }
   }

   private void onServerTick(Pre event) {
      ImpactPerformance.beginTick();
      if (DistInfo.isSableLoaded()) {
         SableEventBridge.captureServerThread();
      }

      DiagnosticConfig.LIMITER.resetTick();
      long tick = (long)event.getServer().getTickCount();
      if (tick % 20L == 0L) {
         DiagnosticConfig.LIMITER.resetSecond();
      }

      if (DiagnosticConfig.ENABLED) {
         ExperimentLog.logDroppedSummaryIfNeeded();
      }
   }

   private static void afterPhysics(Post event) {
      DiagramServer.tick(event.getServer());
   }

   private void onServerTickPost(Post event) {
      ImpactPerformance.beginDamage();
      try {
         DamageSession.beforeDamage();
         if (DistInfo.isSableLoaded()) SableFeedback.finishFragile();
         var lightContacts = new ArrayList<DeferredDamageEvent>();
         processDamage(event, lightContacts);
         // Re-evaluate supports after all terrain, penetration and structure mutations this tick.
         if (DistInfo.isSableLoaded()) StaticStressSystem.tick(event.getServer());
         if (DistInfo.isSableLoaded()) {
            FractureRepair.tick();
            SplitMotion.tick(event.getServer().getTickCount());
         }
         DamageSession.tick();
         if (DistInfo.isSableLoaded()) SableFeedback.emitSlides(event.getServer());
         // Give damage, breaks and scrapes first choice of both server and per-viewer budgets.
         if (!lightContacts.isEmpty()) {
            int tick = event.getServer().getTickCount();
            int probes = 2 * DamageFeedbackTracker.remainingBudget(tick);
            for (var hit : lightContacts) {
               if (probes-- <= 0 || DamageFeedbackTracker.remainingBudget(tick) == 0) break;
               emitContactDust(event.getServer(), hit);
            }
         }
         ImpactFeedback.flush();
      } finally {
         ImpactFeedback.clear();
         if (DistInfo.isSableLoaded()) {
            SableFeedback.clear();
         }
         ImpactPerformance.finishTick();
      }
   }

   private void processDamage(Post event, List<DeferredDamageEvent> lightContacts) {
      STRIKER_FACE_BREAK_J.clear();
      if (DistInfo.isSableLoaded()) {
         shearCellsLeft = SectionShear.MAX_CELLS;
         try {
            applyDeferredSublevelDamage(event.getServer());
         } finally {
            ShearContacts.clear();
         }
         ContraptionDamage.apply(event.getServer());
         applyDeferredWorldContacts(event.getServer());
      }

      List<DeferredDamageEvent> events = DeferredDamageQueue.drainAll();
      ImpactPerformance.world(events.size());
      GameplayMode mode = ImpactRuntimeConfig.GAMEPLAY_MODE;
      if (!mode.allowsWorldDamage()) {
         if (mode == GameplayMode.PRACTICE && ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK) {
            for (DeferredDamageEvent hit : events) {
               ServerLevel level = findLevel(event.getServer(), hit.levelKey());
               if (level != null && DamageFeedbackTracker.shouldEmit(hit.levelKey(), hit.posX(), hit.posY(), hit.posZ(),
                     DamageState.CRITICAL, event.getServer().getTickCount())) {
                  emitDamageFeedback(level, hit);
               }
            }
         }
         return;
      }
      if (!events.isEmpty()) {
         if (ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS || ImpactRuntimeConfig.ENABLE_COMPACTION) {
            MinecraftServer server = event.getServer();
            if (ImpactRuntimeConfig.LOG_ENERGY_SUMMARY) {
               double kMin = Double.MAX_VALUE;
               double kMax = 0.0;
               double kSum = 0.0;

               for (DeferredDamageEvent ev : events) {
                  kSum += ev.kImpact();
                  if (ev.kImpact() < kMin) {
                     kMin = ev.kImpact();
                  }

                  if (ev.kImpact() > kMax) {
                     kMax = ev.kImpact();
                  }
               }

               LOGGER.info(
                  "[TI-ENERGY] Path1 events={} kImpact min={} max={} sum={} (J)",
                  new Object[]{events.size(), String.format("%.1f", kMin), String.format("%.1f", kMax), String.format("%.1f", kSum)}
               );
            }

            String lastDimension = null;
            ServerLevel lastLevel = null;
            for (DeferredDamageEvent raw : events) {
               DeferredDamageEvent e = raw;
               String materialId = raw.victimBlock();
               double victimBaseBreakJ = raw.threshold();
               if (!raw.levelKey().equals(lastDimension)) {
                  lastDimension = raw.levelKey();
                  lastLevel = findLevel(server, lastDimension);
               }
               ServerLevel level = lastLevel;
               BlockPos checkPos = new BlockPos(raw.posX(), raw.posY(), raw.posZ());
               if (level != null) {
                  if (level.hasChunkAt(checkPos)) {
                     BlockState current = level.getBlockState(checkPos);
                     String currentId = BuiltInRegistries.BLOCK.getKey(current.getBlock()).toString();
                     if (!currentId.equals(raw.victimBlock())) {
                        BlockDamageAccumulator.AccKey staleKey = new BlockDamageAccumulator.AccKey(
                           raw.levelKey(), raw.posX(), raw.posY(), raw.posZ(), raw.victimBlock()
                        );
                        BlockDamageAccumulator.removeEntry(staleKey);
                        MaterialResponsePlanner.forget(staleKey);
                        CrackOverlayTracker.removeEntry(staleKey);
                        continue;
                     }

                     // Read block entities only after the server has revalidated the actual victim.
                     BlockState material = DisguisedMaterialResolver.resolve(level, checkPos, current);
                     materialId = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
                     float hardness = material.getDestroySpeed(level, checkPos);
                     if (hardness < 0.0F) continue;
                     float blastResist = material.getBlock().getExplosionResistance();
                     double baseThreshold = BlockHardnessProfile.compressionThresholdJ(hardness, blastResist, materialId);
                     double victimCrack = BlockHardnessProfile.crackThresholdJ(hardness, blastResist, materialId);
                     int confinementRadius = ConfinementFactor.dynamicRadius(raw.kImpact());
                     double[] neighborCracks = ImpactMaterials.neighborCracks(level, checkPos, confinementRadius);
                     double confinement = ConfinementFactor.compute(neighborCracks, victimCrack, raw.impactDirX(), raw.impactDirY(), raw.impactDirZ());
                     victimBaseBreakJ = baseThreshold;
                     e = raw.withMaterial(MaterialThresholdProfile.classify(materialId), baseThreshold * (1.0 + confinement));
                  }
               }

               double strikerBreakJ = faceStrength(level, e);
               if (strikerBreakJ > 0.0) {
                  if (victimBaseBreakJ > strikerBreakJ * ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE) {
                     // A weak striker can still brush dust off the stronger surface.
                     collectContactDust(level, e, lightContacts);
                     if (ImpactRuntimeConfig.LOG_PATH1) {
                        LOGGER.info(
                           "[TI-P1] yieldSkip block={} pos=({},{},{}) victimBase={} > striker={}×{}",
                           new Object[]{
                              e.victimBlock(),
                              e.posX(),
                              e.posY(),
                              e.posZ(),
                              String.format("%.1f", victimBaseBreakJ),
                              String.format("%.1f", strikerBreakJ),
                              ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE
                           }
                        );
                     }
                     continue;
                  }

                  if (e.kImpact() > strikerBreakJ) {
                     e = e.withKImpact(strikerBreakJ);
                  }
               }

               if (level != null && GlueStore.protectedAt(level,checkPos,GlueRule.DIRECT,e.kImpact())) continue;

               if (ImpactRuntimeConfig.LOG_PATH1) {
                  LOGGER.info(
                     "[TI-P1] event block={} pos=({},{},{}) kImpact={}J threshold={}J",
                     new Object[]{e.victimBlock(), e.posX(), e.posY(), e.posZ(), String.format("%.2f", e.kImpact()), String.format("%.2f", e.threshold())}
                  );
               }

               BlockDamageAccumulator.Snapshot snap = ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS && level != null
                  && level.hasChunkAt(new BlockPos(e.posX(), e.posY(), e.posZ()))
                  ? BlockDamageAccumulator.accumulate(e, materialId, key -> {
                     MaterialResponsePlanner.forget(key);
                     CrackOverlayTracker.removeEntry(key);
                  }, level.getGameTime()) : null;
               boolean criticalSoil = snap != null
                  && snap.materialClass() == MaterialThresholdProfile.MaterialClass.SOFT_SOIL
                  && snap.damageState() == DamageState.CRITICAL;
               ApplyOutcome outcome;
               if (level == null) {
                  outcome = ApplyOutcome.SKIP_CHUNK_UNLOADED;
               } else if (criticalSoil || !materialId.equals(e.victimBlock())) {
                  outcome = ApplyOutcome.APPLIED_NO_OP;
               } else {
                  outcome = ImpactBlockApplicator.tryApply(new TrueImpactMod.ServerLevelBlockView(level), e);
               }

               DeferredDamageQueue.recordApplyResult(e, outcome);
               if (snap == null || snap.damageState() == DamageState.INTACT || snap.damageState() == DamageState.BRUISED) {
                  collectContactDust(level, e, lightContacts);
               }
               if (ImpactRuntimeConfig.LOG_PATH1 && snap != null) {
                  LOGGER.info(
                     "[TI-P1] snap block={} pos=({},{},{}) accumulated={}J ratio={} state={} hitCount={}",
                     new Object[]{
                        snap.key().victimBlock(),
                        e.posX(),
                        e.posY(),
                        e.posZ(),
                        String.format("%.2f", snap.accumulatedEffectiveDamageJ()),
                        String.format("%.3f", snap.ratio()),
                        snap.damageState(),
                        snap.hitCount()
                     }
                  );
               }

               if (snap != null) {
                  MaterialResponsePlan plan = MaterialResponsePlanner.plan(snap);
                  boolean blockBroken = false;
                  if (level != null
                     && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING
                     && plan.futureBreakEligible()
                     && outcome != ApplyOutcome.APPLIED
                     && MaterialResponsePlanner.markBreakScheduled(snap.key())) {
                     BlockPos breakPos = new BlockPos(e.posX(), e.posY(), e.posZ());
                     if (level.hasChunkAt(breakPos)) {
                        BlockState bs = level.getBlockState(breakPos);
                        if (!bs.isAir() && bs.getDestroySpeed(level, breakPos) >= 0
                              && BuiltInRegistries.BLOCK.getKey(bs.getBlock()).toString().equals(e.victimBlock())) {
                           ItemStack dropTool = resolveDropTool(e.kImpact());
                           BlockEntity be = dropTool != null && bs.hasBlockEntity() ? level.getBlockEntity(breakPos) : null;
                           blockBroken = ImpactBreak.destroy(level, breakPos, DisguisedMaterialResolver.resolve(level, breakPos, bs),
                              Vec3.atCenterOf(breakPos), null, -e.impactDirX(), -e.impactDirY(), -e.impactDirZ(), e.kImpact(),
                              e.fastImpact() ? ImpactBurst.FAST_IMPACT : 0);
                           if (blockBroken) {
                              if (dropTool != null) Block.dropResources(bs, level, breakPos, be, null, dropTool);
                              CrackOverlayTracker.removeEntry(snap.key());
                              BlockDamageAccumulator.removeEntry(snap.key());
                              if (ImpactRuntimeConfig.LOG_PATH1) {
                                 LOGGER.info("[TI-P1] BROKEN block={} pos={} accumulated={}J",
                                    snap.key().victimBlock(), breakPos, snap.accumulatedEffectiveDamageJ());
                              }
                           }
                        }
                     }
                     MaterialResponsePlanner.forget(snap.key());
                  }

                  if (!blockBroken
                     && plan.shouldDropDebris()
                     && level != null
                     && ImpactRuntimeConfig.ENABLE_DEBRIS_DROPS
                     && MaterialResponsePlanner.markDebrisDropped(snap.key())) {
                     dropDebris(level, e.posX(), e.posY(), e.posZ());
                  }

                  MaterialResponsePlanner.recordExecuted(plan);
                  if (!blockBroken && level != null && DamageFeedbackTracker.shouldEmit(e.levelKey(), e.posX(), e.posY(), e.posZ(), snap.damageState(), (long)server.getTickCount())) {
                     emitDamageFeedback(level, e);
                  }

                  if (!blockBroken && level != null) {
                     CrackOverlayTracker.tryUpdate(snap.key(), snap.damageState(), snap.ratio(), level.getGameTime());
                  }
               }
            }
         }
      }
   }

   private static void applyDeferredSublevelDamage(MinecraftServer server) {
      List<DeferredSublevelDamageEvent> events = DeferredSublevelDamageQueue.drainAll();
      ImpactPerformance.sublevel(events.size());
      if (!events.isEmpty()) {
         if (ImpactRuntimeConfig.LOG_PHASE3A) {
            LOGGER.info("[TI3A-D] applyDeferred: {} events, ENABLE_BLOCK_BREAKING={}", events.size(), ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING);
         }

         GameplayMode mode = ImpactRuntimeConfig.GAMEPLAY_MODE;
         if (ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE || mode == GameplayMode.PRACTICE) {
            try {
               for (ServerLevel level : server.getAllLevels()) {
                  String lk = level.dimension().location().toString();
                  ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
                  if (container != null) {
                     // Resolve runtime ID via the per-container UUID index. A fracture can remove
                     // the body while applying damage, so never retain the live sublevel list.
                     for (DeferredSublevelDamageEvent event : events) {
                        if (event.otherRuntimeId() >= 0 && !ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_STRUCTURE) continue;
                        if (!lk.equals(event.levelKey())) continue;
                        ServerSubLevel sl = DamageBodies.get(level, event.sublevelRuntimeId());
                        if (sl == null) {
                           if (ImpactRuntimeConfig.LOG_PHASE3A) LOGGER.info("[TI3A-D] missing body {} in {}", event.sublevelRuntimeId(), lk);
                           continue;
                        }
                        if (mode.allowsStructureDamage()) tryBreakSublevelBlock(level, sl, event);
                        else emitPracticeFeedback(level, sl, event);
                     }
                  }
               }
            } catch (Throwable var12) {
               LOGGER.warn("[TI] Phase 3A sublevel damage failed: {}", var12.getMessage());
            }
         }
      }
   }

   private record WorldTarget(String dimension, BlockPos pos) {}

   private static void applyDeferredWorldContacts(MinecraftServer server) {
      var contacts = DeferredWorldContactQueue.drainAll();
      ImpactPerformance.contacts(contacts.size());
      if (contacts.isEmpty() || ImpactRuntimeConfig.GAMEPLAY_MODE == GameplayMode.COMBAT) return;

      // Keep the original order and first striker when multiple samples land on one voxel.
      Map<WorldTarget, DeferredWorldContactEvent> merged = new LinkedHashMap<>();
      for (var hit : contacts) {
         var pos = BlockPos.containing(hit.worldCpX(), hit.worldCpY() - .1, hit.worldCpZ());
         merged.merge(new WorldTarget(hit.levelKey(), pos), hit, (a, b) -> new DeferredWorldContactEvent(
            a.levelKey(), a.worldCpX(), a.worldCpY(), a.worldCpZ(), a.kImpact() + b.kImpact(), a.sourceId(), a.fastImpact() || b.fastImpact()));
      }
      double scale = 1;
      try {
         scale = TrueImpactConfig.effectiveWorldBlockMultiplier();
      } catch (IllegalStateException unavailable) {
         // Config unavailable during early startup.
      }
      for (var entry : merged.entrySet()) {
         var hit = entry.getValue();
         var pos = entry.getKey().pos();
         var level = findLevel(server, hit.levelKey());
         if (level == null || !level.hasChunkAt(pos)) continue;
         var state = level.getBlockState(pos);
         if (state.isAir()) continue;
         String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
         var material = MaterialThresholdProfile.classify(id);
         double threshold = MaterialThresholdProfile.threshold(material) * MaterialThresholdProfile.breakMultiplier(material);
         var terrainHit = new DeferredDamageEvent(server.getTickCount(), hit.levelKey(), id,
            pos.getX(), pos.getY(), pos.getZ(), material, hit.kImpact() * scale, threshold,
            VictimInfo.Source.CONTACT_POINT_SAMPLE, VictimInfo.Confidence.APPROX);
         DeferredDamageQueue.enqueue(hit.fastImpact() ? terrainHit.withFastImpact() : terrainHit, hit.sourceId());
      }
   }

   private static int shearCellsLeft;

   // A hard surface finish can resist a direct hit, but cannot strengthen the underlying joint.
   public static double jointCapacity(ServerLevel level, BlockPos pos, BlockState host, BlockState material) {
      float hardness = host.getDestroySpeed(level, pos);
      if (!(hardness >= 0)) return Double.POSITIVE_INFINITY;
      double hostJ = BlockHardnessProfile.breakThresholdJ(hardness, host.getBlock().getExplosionResistance(),
         BuiltInRegistries.BLOCK.getKey(host.getBlock()).toString());
      if (host == material) return hostJ;
      float coverHardness = material.getDestroySpeed(level, pos);
      if (!(coverHardness >= 0)) return Double.POSITIVE_INFINITY;
      return Math.min(hostJ, BlockHardnessProfile.breakThresholdJ(coverHardness, material.getBlock().getExplosionResistance(),
         BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString()));
   }

   private static double applyImpactShear(ServerLevel level, ServerSubLevel sl, DeferredSublevelDamageEvent event, double available) {
      if (!ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR || !ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE
            || !ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING || !ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE) return 0;
      SectionShear.Load hit = ShearContacts.take(event);
      if (hit == null) return 0;
      ServerLevelPlot plot = sl.getPlot();
      BlockPos center = plot.getCenterBlock();
      var box = plot.getBoundingBox();
      long dx = 1L + box.maxX() - box.minX(), dy = 1L + box.maxY() - box.minY(), dz = 1L + box.maxZ() - box.minZ();
      if (dx < 1 || dy < 1 || dz < 1 || Math.max(dx, Math.max(dy, dz)) > SectionShear.MAX_LENGTH
            || dx * dy * dz > shearCellsLeft) return 0;
      shearCellsLeft -= (int)(dx * dy * dz);
      ImpactPerformance.shear((int)(dx * dy * dz));
      var glue = SubLevelReinforcement.of(sl);
      List<SectionShear.Cell> cells = new ArrayList<>();
      for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
         var chunk = plot.getChunk(plot.toLocal(new net.minecraft.world.level.ChunkPos(pos)));
         if (chunk == null) continue;
         BlockState state = chunk.getBlockState(pos);
         if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) continue;
         BlockState material = DisguisedMaterialResolver.resolve(level, pos, state);
         double capacity = jointCapacity(level, pos, state, material);
         double mass = PhysicsBlockPropertyHelper.getMass(level, pos, state);
         var substrate = glue == null ? MaterialThresholdProfile.MaterialClass.GENERIC
            : MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString());
         cells.add(new SectionShear.Cell(pos.getX()-center.getX(), pos.getY()-center.getY(), pos.getZ()-center.getZ(), mass, capacity, substrate));
      }
      var scaled = new SectionShear.Load(hit.force() * TrueImpactConfig.effectivePhysicsStructureMultiplier(),
         hit.normal(), hit.low(), hit.high());
      SectionShear.Cut cut = SectionShear.select(cells, scaled, available, glue);
      if (ImpactRuntimeConfig.LOG_PHASE3A) {
         LOGGER.info("[TI-SHEAR] sl={} cells={} force={} low={} high={} cut={}", sl.getRuntimeId(), cells.size(),
            scaled.force(), java.util.Arrays.toString(hit.low()), java.util.Arrays.toString(hit.high()), cut);
      }
      if (cut == null) return 0;
      for (SectionShear.Cell cell : cut.cells()) {
         if (sl.isRemoved()) break;
         BlockState state = level.getBlockState(center.offset(cell.x(), cell.y(), cell.z()));
         // Debit the whole cut once. Only the damaging fraction enters the shared crack
         // ledger, so a later direct impact still meets the original material threshold.
         if (!state.isAir()) applySublevelCellDamage(level, sl, plot, plot.getEmbeddedLevelAccessor(), event,
            cell.x(), cell.y(), cell.z(), state, cut.incidentJ() / cell.gain(), hit.normal(), null, cut.incidentJ());
      }
      return cut.workJ();
   }

   private static void tryBreakSublevelBlock(ServerLevel level, ServerSubLevel sl, DeferredSublevelDamageEvent event) {
      try {
         if (Double.isFinite(event.visX())
            && Double.isFinite(event.visY())
            && Double.isFinite(event.visZ())
            && !hasSolidTerrainAlongImpact(level, event.visX(), event.visY(), event.visZ(), event.impactDirX(), event.impactDirY(), event.impactDirZ())) {
            if (ImpactRuntimeConfig.LOG_PHASE3A) {
               LOGGER.info(
                  "[TI3A-D] tryBreak: phantom dropped (no terrain near vis=({},{},{})) k={} sl={}",
                  new Object[]{
                     String.format("%.1f", event.visX()),
                     String.format("%.1f", event.visY()),
                     String.format("%.1f", event.visZ()),
                     String.format("%.1f", event.kImpact()),
                     sl
                  }
               );
            }

            return;
         }

         // Reject phantom contacts before spending any energy on a section cut.
         if (!(event.kImpact() > 0) || !Double.isFinite(event.kImpact())) return;
         // A single voxel cannot leave both a parent and a child. Withholding
         // split work here would change the material's calibrated crushing threshold.
         var bounds = sl.getPlot().getBoundingBox();
         boolean canSplit = bounds.maxX() > bounds.minX() || bounds.maxY() > bounds.minY() || bounds.maxZ() > bounds.minZ();
         double reserve = canSplit && event.motion() != null && ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE
            && ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING
            ? ImpactBudget.reserve(event.kImpact(), TrueImpactConfig.effectivePhysicsStructureMultiplier()) : 0;
         if (reserve > 0) SplitMotion.reserve(level, sl, event, reserve);
         double available = event.kImpact() - reserve;
         double shearWork = applyImpactShear(level, sl, event, available);
         if (sl.isRemoved()) return;
         ServerLevelPlot plot = sl.getPlot();
         EmbeddedPlotLevelAccessor accessor = plot.getEmbeddedLevelAccessor();
         int localX = Phase3ADamage.faceAwareRound(event.cpX());
         int localY = Phase3ADamage.faceAwareRound(event.cpY());
         int localZ = Phase3ADamage.faceAwareRound(event.cpZ());
         BlockState state = accessor.getBlockState(new BlockPos(localX, localY, localZ));
         BlockState contactState = state;
         double effectiveKImpact = Math.max(0, available - shearWork);
         if (state.isAir()) {
            long ghostKey = (long)sl.getRuntimeId() << 36 ^ (long)(localX & 4095) << 24 ^ (long)(localY & 4095) << 12 ^ (long)(localZ & 4095);
            Long lastHandled = GHOST_CONTACT_LAST_HANDLED.get(ghostKey);
            if (lastHandled != null && event.serverTick() - lastHandled < GHOST_REDIRECT_COOLDOWN_TICKS) {
               return;
            }

            if (GHOST_CONTACT_LAST_HANDLED.size() > 8192) {
               GHOST_CONTACT_LAST_HANDLED.clear();
            }

            GHOST_CONTACT_LAST_HANDLED.put(ghostKey, event.serverTick());
            int[] fb = findInwardFallbackLocal(accessor, localX, localY, localZ, event.gridDirX(), event.gridDirY(), event.gridDirZ());
            if (fb == null) {
               if (ImpactRuntimeConfig.LOG_PHASE3A) {
                  LOGGER.info("[TI3A-D] tryBreak: AIR (no fallback) local=({},{},{}) sl={}", new Object[]{localX, localY, localZ, sl});
               }

               return;
            }

            if (ImpactRuntimeConfig.LOG_PHASE3A) {
               LOGGER.info("[TI3A-D] tryBreak: AIR→fallback ({},{},{})→({},{},{}) sl={}", new Object[]{localX, localY, localZ, fb[0], fb[1], fb[2], sl});
            }

            localX = fb[0];
            localY = fb[1];
            localZ = fb[2];
            state = accessor.getBlockState(new BlockPos(localX, localY, localZ));
            contactState = state;
            if (state.isAir()) {
               return;
            }

            effectiveKImpact *= 0.25;
         }

         BlockPos contactPos = plot.getCenterBlock().offset(localX, localY, localZ);
         contactState = DisguisedMaterialResolver.resolve(level, contactPos, contactState);
         if (DamageFeedbackTracker.shouldEmit(event.levelKey(), contactPos.getX(), contactPos.getY(), contactPos.getZ(),
               DamageState.CRITICAL, level.getServer().getTickCount())) {
            SableFeedback.cell(level, sl, contactPos, contactState, event, event.kImpact(), 0);
         }
         double idx = event.gridDirX();
         double idy = event.gridDirY();
         double idz = event.gridDirZ();
         boolean hasDir = Double.isFinite(idx) && Double.isFinite(idy) && Double.isFinite(idz) && (idx != 0.0 || idy != 0.0 || idz != 0.0);
         if (hasDir) {
            double ax = Math.abs(idx);
            double ay = Math.abs(idy);
            double az = Math.abs(idz);
            int sx = 0;
            int sy = 0;
            int sz = 0;
            if (ay >= ax && ay >= az) {
               sy = idy > 0.0 ? 1 : -1;
            } else if (ax >= az) {
               sx = idx > 0.0 ? 1 : -1;
            } else {
               sz = idz > 0.0 ? 1 : -1;
            }

            for (int step = 0; step < 16; step++) {
               BlockState next = accessor.getBlockState(new BlockPos(localX + sx, localY + sy, localZ + sz));
               if (next == null || next.isAir()) {
                  break;
               }

               localX += sx;
               localY += sy;
               localZ += sz;
               state = next;
            }
         }

         BlockPos facePos = plot.getCenterBlock().offset(localX, localY, localZ);
         BlockState face = DisguisedMaterialResolver.resolve(level, facePos, state);
         float faceHardness = face.getDestroySpeed(level, facePos);
         String faceId = BuiltInRegistries.BLOCK.getKey(face.getBlock()).toString();
         double contactStrikerBreakJ = BlockHardnessProfile.breakThresholdJ(faceHardness, face.getBlock().getExplosionResistance(), faceId);
         if (event.otherRuntimeId() >= 0) {
            double otherBreakJ = resolveOtherFaceBreakJ(level, event);
            if (Double.isFinite(otherBreakJ) && otherBreakJ > 0.0) {
               double myBreakJ = contactStrikerBreakJ;
               if (Double.isFinite(myBreakJ) && myBreakJ > 0.0) {
                  if (myBreakJ > otherBreakJ * ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE) {
                     if (ImpactRuntimeConfig.LOG_PHASE3A) {
                        LOGGER.info(
                           "[TI3A-AA] victim immune: myBreakJ={} > otherBreakJ={} × {} sl={}",
                           new Object[]{
                              String.format("%.0f", myBreakJ),
                              String.format("%.0f", otherBreakJ),
                              ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE,
                              sl.getRuntimeId()
                           }
                        );
                     }

                     return;
                  }

                  double share = Math.min(1, ImpactRuntimeConfig.STRUCTURE_VS_STRUCTURE_SPLIT_COEFFICIENT * otherBreakJ / (myBreakJ + otherBreakJ));
                  effectiveKImpact *= share;
                  if (ImpactRuntimeConfig.LOG_PHASE3A) {
                     LOGGER.info(
                        "[TI3A-AA] hardness split: myBreakJ={} otherBreakJ={} share={} eff={} sl={}",
                        new Object[]{
                           String.format("%.0f", myBreakJ),
                           String.format("%.0f", otherBreakJ),
                           String.format("%.2f", share),
                           String.format("%.1f", effectiveKImpact),
                           sl.getRuntimeId()
                        }
                     );
                  }
               }
            }
         }

         // Keep penetration's face-level budget independent of the reaction on each of the
         // up to nine cells sharing a point contact. A thin pane yields long before the iron.
         TerrainVictim terrainVictim = null;
         if (event.surface().isEmpty() && event.otherRuntimeId() < 0 && ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_TERRAIN_YIELD) {
            terrainVictim = findTerrainVictim(level, event);
            // Do not turn a hole from an earlier strike into a full-strength reaction.
            if (terrainVictim == null && Double.isFinite(event.visX())) return;
         }

         // Only spend the work actually resisted by terrain, after shear and contact validation.
         double speed = StructuralShock.effectiveCrashSpeed(event);
         if (StructuralShock.qualifies(speed, effectiveKImpact)) {
            var supports = new ArrayList<io.github.omegau371.trueimpact.physics.LoadCell>();
            double reaction = 0;
            if (event.otherRuntimeId() >= 0) {
               // The other face has already taken its share above.
               reaction = effectiveKImpact;
            } else if (event.surface().isEmpty()) {
               if (terrainVictim == null) terrainVictim = findTerrainVictim(level, event);
               if (terrainVictim != null) reaction = shockReaction(level, terrainVictim.pos(), effectiveKImpact, event);
            } else {
               for (var cell : event.surface()) {
                  BlockPos ground = new BlockPos(cell.otherX(), cell.otherY(), cell.otherZ());
                  double resisted = shockReaction(level, ground, effectiveKImpact * cell.fraction(), event);
                  if (resisted > 0) {
                     supports.add(new io.github.omegau371.trueimpact.physics.LoadCell(cell.x(),cell.y(),cell.z(),
                        resisted / effectiveKImpact,cell.otherX(),cell.otherY(),cell.otherZ()));
                     reaction += resisted;
                  }
               }
            }
            double spent = SubLevelShockHelper.execute(level, sl, plot, event, localX, localY, localZ,
               speed, Math.min(reaction, effectiveKImpact) * 0.65, supports);
            effectiveKImpact -= spent;
            if (ImpactRuntimeConfig.LOG_PHASE3A && spent > 0) {
               LOGGER.info("[TI-BALANCE] body={} input={} splitReserve={} shear={} yield={} wave={} contact={}",
                  sl.getRuntimeId(), event.kImpact(), reserve, shearWork, available-shearWork-spent-effectiveKImpact,
                  spent, effectiveKImpact);
            }
            if (sl.isRemoved() || (spent > 0 && event.surface().isEmpty() &&
                  accessor.getBlockState(new BlockPos(localX, localY, localZ)).isAir())) return;
         }

         if (!event.surface().isEmpty()) {
            // Broad, level compression is distributed once, without restarting the
            // point-impact 3x3 spread or drilling a penetration column at a corner.
            for (var cell : event.surface()) {
               if (sl.isRemoved()) break;
               BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
               BlockState sample = accessor.getBlockState(pos);
               if (!sample.isAir()) {
                  BlockPos floor = new BlockPos(cell.otherX(), cell.otherY(), cell.otherZ());
                  if (!level.hasChunkAt(floor)) continue;
                  BlockState ground = level.getBlockState(floor);
                  if (ground.isAir()) continue;
                  double work = effectiveKImpact * cell.fraction();
                  if (ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_TERRAIN_YIELD) {
                     var striker = contactMaterial(level, plot.getCenterBlock().offset(pos), sample);
                     var material = DisguisedMaterialResolver.resolve(level, floor, ground);
                     String id = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
                     double share = StrikerTerrainProtection.computeShare(striker, MaterialThresholdProfile.classify(id));
                     if (share < 1 && striker == MaterialThresholdProfile.MaterialClass.METAL) {
                        double strength = BlockHardnessProfile.compressionThresholdJ(material.getDestroySpeed(level, floor),
                           material.getBlock().getExplosionResistance(), id);
                        work = StrikerTerrainProtection.compressionWork(work, share, strength);
                     } else {
                        work *= share;
                     }
                  }
                  applySublevelCellDamage(level, sl, plot, accessor, event, cell.x(), cell.y(), cell.z(), sample, work, null, null, 0);
               }
            }
            return;
         }

         int f1x = 0;
         int f1y = 0;
         int f1z = 0;
         int f2x = 0;
         int f2y = 0;
         int f2z = 0;
         if (hasDir) {
            double ax = Math.abs(idx);
            double ay = Math.abs(idy);
            double az = Math.abs(idz);
            if (ay >= ax && ay >= az) {
               f1x = 1;
               f2z = 1;
            } else if (ax >= az) {
               f1y = 1;
               f2z = 1;
            } else {
               f1x = 1;
               f2y = 1;
            }
         }

         int[][] cells = new int[9][3];
         double[] cellWeights = new double[9];
         BlockState[] cellStates = new BlockState[9];
         int cellCount = 0;
         double totalW = 0.0;
         if (hasDir) {
            for (int u = -1; u <= 1; u++) {
               for (int v = -1; v <= 1; v++) {
                  int cx = localX + u * f1x + v * f2x;
                  int cy = localY + u * f1y + v * f2y;
                  int cz = localZ + u * f1z + v * f2z;
                  BlockState cs = u == 0 && v == 0 ? state : accessor.getBlockState(new BlockPos(cx, cy, cz));
                  if (cs != null && !cs.isAir()) {
                     int d2 = u * u + v * v;
                     double w = d2 == 0 ? 1.0 : (d2 == 1 ? 0.5 : 0.25);
                     cells[cellCount][0] = cx;
                     cells[cellCount][1] = cy;
                     cells[cellCount][2] = cz;
                     cellWeights[cellCount] = w;
                     cellStates[cellCount] = cs;
                     cellCount++;
                     totalW += w;
                  }
               }
            }
         }

         if (cellCount > 0) {
            totalW = Math.max(totalW, 2.0);
         } else {
            cells[0][0] = localX;
            cells[0][1] = localY;
            cells[0][2] = localZ;
            cellWeights[0] = 1.0;
            cellStates[0] = state;
            cellCount = 1;
            totalW = 1.0;
         }

         if (ImpactRuntimeConfig.LOG_PHASE3A_VERBOSE) {
            LOGGER.info(
               "[TI3A-V] faceSpread: center=({},{},{}) solidCells={} totalW={} kTotal={}",
               new Object[]{localX, localY, localZ, cellCount, String.format("%.2f", totalW), String.format("%.2f", effectiveKImpact)}
            );
         }

         double absorbedJ = 0.0;

         for (int c = 0; c < cellCount; c++) {
            absorbedJ += applySublevelCellDamage(
               level, sl, plot, accessor, event, cells[c][0], cells[c][1], cells[c][2], cellStates[c], effectiveKImpact * (cellWeights[c] / totalW), null, terrainVictim, 0
            );
         }

         if (ImpactRuntimeConfig.ENABLE_PENETRATION && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING
            && ImpactRuntimeConfig.GAMEPLAY_MODE.allowsWorldDamage() && ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS
            && event.otherRuntimeId() < 0 && Double.isFinite(event.visX())
            && effectiveKImpact >= ImpactRuntimeConfig.PENETRATION_TRIGGER_J
            && event.massKpg() > 0.0
            && Double.isFinite(event.impactDirX())
            && Double.isFinite(event.impactDirY())
            && Double.isFinite(event.impactDirZ())) {
            var path = Penetration.approach(event.motion(), event.impactDirX(), event.impactDirY(), event.impactDirZ());
            if (path == null || path.incoming() < ImpactRuntimeConfig.PENETRATION_MIN_SPEED_MS
                  || !path.direct(event.motion())) return;
            if (terrainVictim == null) terrainVictim = findTerrainVictim(level, event);
            if (!isTerrainYieldableInFront(level, event, terrainVictim, contactStrikerBreakJ)) return;
            double normalEnergy = path.energy(event.massKpg(), effectiveKImpact);
            double penBudget = Math.min(normalEnergy, ImpactRuntimeConfig.PENETRATION_BUDGET_CAP_J);
            if (penBudget < ImpactRuntimeConfig.PENETRATION_TRIGGER_J) return;
            var footprint = crushPenetrationFootprint(
               level,
               sl,
               plot,
               accessor,
               event,
               localX,
               localY,
               localZ,
               contactStrikerBreakJ,
               terrainVictim,
               penBudget / ImpactRuntimeConfig.PENETRATION_LOSS_FACTOR - absorbedJ,
               path.incoming()
            );
            absorbedJ += footprint.work();
            if (sl.isRemoved()) return;
            double eRem = Penetration.residual(normalEnergy, penBudget, absorbedJ, ImpactRuntimeConfig.PENETRATION_LOSS_FACTOR,
               footprint.thin());
            if (eRem > 50.0) {
               try {
                  RigidBodyHandle handle = RigidBodyHandle.of(sl);
                  if (handle != null && handle.isValid()) {
                     Vector3d cur = handle.getLinearVelocity(new Vector3d());
                     var change = path.restore(footprint.open(), event.massKpg(), eRem,
                        ImpactRuntimeConfig.PENETRATION_MAX_SPEED_MS, cur.x, cur.y, cur.z);
                     if (change == null) return;
                     Vector3d delta = new Vector3d(change.x(), change.y(), change.z());
                     handle.addLinearAndAngularVelocity(delta, new Vector3d());
                     if (ImpactRuntimeConfig.LOG_PHASE3A) {
                        LOGGER.info(
                           "[TI3C] penetrate: sl={} eIn={} absorbed={} eRem={} vInject={} dir=({},{},{})",
                           new Object[]{
                              sl.getRuntimeId(),
                              String.format("%.1f", effectiveKImpact),
                              String.format("%.1f", absorbedJ),
                              String.format("%.1f", eRem),
                              String.format("%.2f", change.target()),
                              String.format("%.2f", event.impactDirX()),
                              String.format("%.2f", event.impactDirY()),
                              String.format("%.2f", event.impactDirZ())
                           }
                        );
                     }
                  }
               } catch (Throwable var47) {
                  LOGGER.warn("[TI3C] velocity reinjection failed: {} {}", var47.getClass().getSimpleName(), var47.getMessage());
               }
            }
         }
      } catch (Throwable var48) {
         LOGGER.warn("[TI] tryBreakSublevelBlock failed: {} {}", var48.getClass().getSimpleName(), var48.getMessage());
      }
   }

   private record PenetrationResult(double work, boolean open, boolean thin) {
      private static final PenetrationResult BLOCKED = new PenetrationResult(0, false, false);
   }

   private record StrikerCell(BlockPos local, BlockState state, BlockState material,
         MaterialThresholdProfile.MaterialClass type, double strength, boolean shoulder) {}

   /** Visit the actual face in plot space, then charge each overlapping world cell only once.
    * Never guess that unvisited columns, unloaded chunks or a failed break are clear. */
   private static PenetrationResult crushPenetrationFootprint(
      ServerLevel level, ServerSubLevel sl, ServerLevelPlot plot, EmbeddedPlotLevelAccessor accessor,
      DeferredSublevelDamageEvent event, int cx, int cy, int cz, double contactStrikerBreakJ,
      TerrainVictim target, double budgetJ, double speed
   ) {
      int radius = ImpactRuntimeConfig.PENETRATION_FOOTPRINT_RADIUS;
      if (radius <= 0 || !(budgetJ > 0) || !Double.isFinite(budgetJ) || sl.isRemoved()) return PenetrationResult.BLOCKED;
      var hit = target.pos();
      var grid = new Vector3d(event.gridDirX(), event.gridDirY(), event.gridDirZ());
      var normal = new Vector3d(event.impactDirX(), event.impactDirY(), event.impactDirZ());
      int localAxis = grid.maxComponent(), axis = normal.maxComponent();
      if (!grid.isFinite() || Math.abs(grid.get(localAxis)) < .9 || Math.abs(normal.get(axis)) < .9)
         return PenetrationResult.BLOCKED;
      int dir = normal.get(axis) > 0 ? 1 : -1;
      int dx = axis == 0 ? dir : 0, dy = axis == 1 ? dir : 0, dz = axis == 2 ? dir : 0;
      BlockPos plotCenter = plot.getCenterBlock();
      var pose = sl.logicalPose();
      var face = new ProjectedFace(
         pose.transformPosition(new Vector3d(plotCenter.getX(), plotCenter.getY(), plotCenter.getZ())),
         pose.transformNormal(new Vector3d(1, 0, 0)), pose.transformNormal(new Vector3d(0, 1, 0)),
         pose.transformNormal(new Vector3d(0, 0, 1)), axis);
      if (!face.valid()) return PenetrationResult.BLOCKED;
      Map<BlockPos, StrikerCell> columns = new LinkedHashMap<>();
      var bounds = plot.getBoundingBox();
      // Tapered strikers have a wider shoulder immediately behind the nose. A brittle sheet
      // must make room for the cross-sections arriving in the next two ticks. This never
      // reaches through an air gap or advances a probe into a second layer.
      int reach = target.matClass() == MaterialThresholdProfile.MaterialClass.BRITTLE
         ? Math.min(3, (int)Math.floor(speed * .1)) : 0;
      for (int depth = 0; depth <= reach; depth++) {
         int back = grid.get(localAxis) > 0 ? -depth : depth;
         double horizon = Math.min(.05, (1 + depth) / speed);
         for (int r = 0; r <= radius; r++) {
            for (int u = -r; u <= r; u++) {
               for (int v = -r; v <= r; v++) {
                  if (Math.max(Math.abs(u), Math.abs(v)) != r) continue;
                  int x = cx + (localAxis == 0 ? back : u);
                  int y = cy + (localAxis == 0 ? u : localAxis == 1 ? back : v);
                  int z = cz + (localAxis == 2 ? back : v);
                  boolean contact = depth == 0 && r == 0;
                  if (!contact && (x < bounds.minX() - plotCenter.getX() || x > bounds.maxX() - plotCenter.getX()
                        || y < bounds.minY() - plotCenter.getY() || y > bounds.maxY() - plotCenter.getY()
                        || z < bounds.minZ() - plotCenter.getZ() || z > bounds.maxZ() - plotCenter.getZ())) continue;
                  BlockPos local = new BlockPos(x, y, z);
                  BlockState state = accessor.getBlockState(local);
                  if (!contact && state.isAir()) continue;
                  BlockPos host = plotCenter.offset(local);
                  if (!contact && state.getCollisionShape(level, host).isEmpty()) continue;
                  StrikerCell cell;
                  if (depth == 0 && r < 2) {
                     // These nine cells already paid their own reaction in the point damage pass.
                     cell = new StrikerCell(local, state, null, null, contactStrikerBreakJ, false);
                  } else {
                     BlockState material = DisguisedMaterialResolver.resolve(level, host, state);
                     String id = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
                     double strength = BlockHardnessProfile.breakThresholdJ(material.getDestroySpeed(level, host),
                        material.getBlock().getExplosionResistance(), id);
                     // Only measured contacts can damage the striker. A shoulder may widen a
                     // brittle aperture but never punch harder than the original tip.
                     cell = depth == 0
                        ? new StrikerCell(local, state, material, MaterialThresholdProfile.classify(id), strength, false)
                        : new StrikerCell(local, state, null, null, Math.min(contactStrikerBreakJ, strength), true);
                  }
                  face.project(x, y, z, event.motion(), horizon, (a, b) -> {
                     BlockPos pos = switch (axis) {
                        case 0 -> new BlockPos(hit.getX(), a, b);
                        case 1 -> new BlockPos(b, hit.getY(), a);
                        default -> new BlockPos(a, b, hit.getZ());
                     };
                     columns.putIfAbsent(pos, cell);
                  });
                  if (columns.size() > 512) return PenetrationResult.BLOCKED;
               }
            }
         }
      }
      if (!columns.containsKey(hit)) return PenetrationResult.BLOCKED;

      // The excavation solver spends one shared budget. Only a finite shield needs
      // a local incident estimate. Do not let empty space dilute a measured strike,
      // or test the same outer cell as several independent, smaller hits.
      boolean guarded = GlueStore.anyCreative(level);
      Map<BlockPos,Integer> spans = guarded ? new HashMap<>() : null;
      int occupied = 0;
      if (guarded) {
         for (var entry : columns.entrySet()) {
            var pos = entry.getKey();
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.isAir() || state.getCollisionShape(level,pos).isEmpty()) continue;
            occupied++;
            spans.merge(entry.getValue().local(),1,Integer::sum);
         }
      }

      ItemStack dropTool = resolveDropTool(event.kImpact());
      int surfaceY = sampleUndisturbedSurfaceY(level, hit.getX(), hit.getZ(), dy != 0);
      double ownCharged = 0, worldCharged = 0;
      int ownBroken = 0, worldBroken = 0;
      boolean open = true, thin = true;
      for (var column : columns.entrySet()) {
         var cell = column.getValue();
         boolean clear = false;
         double previous = 0;
         for (int step = 0; step <= 32; step++) {
            BlockPos wp = column.getKey().offset(step * dx, step * dy, step * dz);
            if (!level.hasChunkAt(wp)) break;
            BlockState ws = level.getBlockState(wp);
            // Never drill across air. A second wall needs a new, measured collision.
            if (ws.isAir() || ws.getCollisionShape(level, wp).isEmpty()) {
               clear = true;
               break;
            }
            if (step > 0) thin = false;
            double remaining = budgetJ - ownCharged - worldCharged;
            double incoming = guarded ? Penetration.incident(budgetJ,occupied,1,previous,remaining) : 0;
            if (guarded && GlueStore.protectedAt(level,wp,GlueRule.DIRECT,incoming)) break;
            BlockState worldMaterial = DisguisedMaterialResolver.resolve(level, wp, ws);
            float wh = worldMaterial.getDestroySpeed(level, wp);
            float wb = worldMaterial.getBlock().getExplosionResistance();
            String wId = BuiltInRegistries.BLOCK.getKey(worldMaterial.getBlock()).toString();
            double victimBreakJ = BlockHardnessProfile.breakThresholdJ(wh, wb, wId);
            var victimClass = MaterialThresholdProfile.classify(wId);
            if (cell.shoulder() && (step > 0 || victimClass != MaterialThresholdProfile.MaterialClass.BRITTLE)) break;
            // A backing layer is not a measured contact with the outer striker.
            if (step == 0 && cell.material() != null && cell.strength() < INDESTRUCTIBLE_BREAK_J
                  && Penetration.affordable(budgetJ, ownCharged, worldCharged, cell.strength())
                  && StrikerTerrainProtection.canCrushOuterCell(cell.type(), victimClass, cell.strength(), victimBreakJ)
                  && destroyOuterCell(level, sl, accessor, event, plotCenter, cell.local(), cell.state(),
                        cell.material(), dropTool, cell.strength(), guarded
                           ? Penetration.incident(budgetJ,occupied,spans.getOrDefault(cell.local(),1),0,remaining) : 0)) {
               ownCharged += cell.strength();
               previous += cell.strength();
               ownBroken++;
            }
            if (wh < 0 || !Double.isFinite(victimBreakJ) || victimBreakJ == Double.MAX_VALUE) break;
            double victimCrackJ = BlockHardnessProfile.crackThresholdJ(wh, wb, wId);
            double conf = ConfinementFactor.compute(ImpactMaterials.neighborCracks(level, wp, 1), victimCrackJ,
               event.impactDirX(), event.impactDirY(), event.impactDirZ());
            double density = MaterialPropertiesProfile.of(wh, wb, victimClass).densityKgM3();
            double effectiveBreakJ = victimBreakJ * (1 + conf) + ConfinementFactor.overburdenEnergyJ(surfaceY - wp.getY(), density);
            if (!(effectiveBreakJ <= cell.strength() * ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE)
                  || !Penetration.affordable(budgetJ, ownCharged, worldCharged, effectiveBreakJ)) break;
            BlockEntity be = dropTool != null && ws.hasBlockEntity() ? level.getBlockEntity(wp) : null;
            if (!ImpactBreak.destroy(level, wp, worldMaterial, Vec3.atCenterOf(wp), null,
                  -event.impactDirX(), -event.impactDirY(), -event.impactDirZ(), effectiveBreakJ,
                  event.fastImpact() ? ImpactBurst.FAST_IMPACT : 0,
                  GlueRule.DIRECT, incoming, java.util.function.UnaryOperator.identity())) break;
            if (dropTool != null) Block.dropResources(ws, level, wp, be, null, dropTool);
            worldCharged += effectiveBreakJ;
            previous += effectiveBreakJ;
            worldBroken++;
         }
         open &= clear;
         if (sl.isRemoved() || ownCharged + worldCharged >= budgetJ) {
            open = false;
            break;
         }
      }
      if (ImpactRuntimeConfig.LOG_PHASE3A) {
         LOGGER.info("[TI3C] footprint: sl={} columns={} open={} thin={} ownBroken={} worldBroken={} ownCharged={} worldCharged={} budget={}",
            sl.getRuntimeId(), columns.size(), open, thin, ownBroken, worldBroken, ownCharged, worldCharged, budgetJ);
      }
      return new PenetrationResult(ownCharged + worldCharged, open && worldBroken > 0, thin);
   }



   private static boolean destroyOuterCell(ServerLevel level, ServerSubLevel sl, EmbeddedPlotLevelAccessor accessor,
      DeferredSublevelDamageEvent event, BlockPos plotCenter, BlockPos local, BlockState state, BlockState material,
      ItemStack dropTool, double work, double incidentJ) {
      BlockPos pos = plotCenter.offset(local);
      if (GlueStore.protectedAt(level, pos, GlueRule.DIRECT, incidentJ)) return false;
      if (sl.isRemoved() || level.getBlockState(pos) != state) return false;
      if (FractureRepair.separateCell(level, sl, pos, state, event, GlueRule.DIRECT, incidentJ) != null) return true;
      if (sl.isRemoved() || level.getBlockState(pos) != state) return false;
      BlockEntity be = dropTool != null && state.hasBlockEntity() ? accessor.getBlockEntity(local) : null;
      if (!SableFeedback.destroy(level, sl, pos, material, event, work, 0, GlueRule.DIRECT, incidentJ)) return false;
      if (dropTool != null) Block.dropResources(state, level, pos, be, null, dropTool);
      if (TRACK_TEST_BREAKS) PHASE3A_BROKEN_SUBLEVELS.add(sl);
      SublevelDamageAccumulator.resetChangedCover(level.dimension().location().toString(),
         sl.getRuntimeId(), local.getX(), local.getY(), local.getZ(), null, breaker -> {});
      return true;
   }

   private static double applySublevelCellDamage(
      ServerLevel level,
      ServerSubLevel sl,
      ServerLevelPlot plot,
      EmbeddedPlotLevelAccessor accessor,
      DeferredSublevelDamageEvent event,
      int localX,
      int localY,
      int localZ,
      BlockState state,
      double cellK,
      double[] shearNormal,
      TerrainVictim pointTarget,
      double shearIncidentJ
   ) {
      boolean shear = shearNormal != null;
      BlockPos target = plot.getCenterBlock().offset(localX, localY, localZ);
      // Earlier cells in the footprint may already have fractured this one.
      if (sl.isRemoved() || level.getBlockState(target) != state || state.getDestroySpeed(level, target) < 0) return 0.0;
      BlockState material = DisguisedMaterialResolver.resolve(level, target, state);
      String blockId = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
      MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(blockId);
      if (pointTarget != null) {
         cellK = StrikerTerrainProtection.cellWork(cellK, mc, pointTarget.matClass(), pointTarget.breakJ());
      }
      int type = shear ? GlueRule.SHEAR : GlueRule.DIRECT;
      double incidentJ = shear ? shearIncidentJ : cellK;
      boolean protectedHit = GlueStore.protectedAt(level,target,type,incidentJ);
      if (protectedHit && shear) return 0;
      float hardness = material.getDestroySpeed(level, target);
      if (hardness < 0) return 0.0;
      float blastResist = material.getBlock().getExplosionResistance();
      double victimCrackJ = BlockHardnessProfile.crackThresholdJ(hardness, blastResist, blockId);
      double baseBreakJ = shear ? jointCapacity(level, target, state, material)
         : event.otherRuntimeId() < 0 ? BlockHardnessProfile.compressionThresholdJ(hardness, blastResist, blockId)
         : BlockHardnessProfile.breakThresholdJ(hardness, blastResist, blockId);
      String identity = state == material ? blockId : BuiltInRegistries.BLOCK.getKey(state.getBlock()) + "|" + blockId;
      if (!protectedHit && state.hasBlockEntity()) {
         SublevelDamageAccumulator.resetChangedCover(event.levelKey(), sl.getRuntimeId(), localX, localY, localZ, identity,
            breaker -> {});
      }
      if (!shear && event.surface().isEmpty()) recordStrikerFace(event.levelKey(), event.visX(), event.visY(), event.visZ(), baseBreakJ);
      if (cellK < ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR * baseBreakJ) {
         if (ImpactRuntimeConfig.LOG_PHASE3A_VERBOSE) {
            LOGGER.info(
               "[TI3A-V] elasticSkip: local=({},{},{}) cellK={} < floor {}×{}",
               new Object[]{
                  localX,
                  localY,
                  localZ,
                  String.format("%.1f", cellK),
                  String.format("%.2f", ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR),
                  String.format("%.1f", baseBreakJ)
               }
            );
         }

         return 0.0;
      } else {
         int confinementRadius = ConfinementFactor.dynamicRadius(cellK);
         double[] neighborCracks = ImpactMaterials.neighborCracks(level, target, confinementRadius);
         // The local direction points out through the striking face. Its reaction loads
         // the blocks behind that face. Shear already supplies its own local normal.
         double confinement = shear
            ? ConfinementFactor.compute(neighborCracks, victimCrackJ, shearNormal[0], shearNormal[1], shearNormal[2])
            : ConfinementFactor.compute(neighborCracks, victimCrackJ, -event.gridDirX(), -event.gridDirY(), -event.gridDirZ());
         double adjustedBreakJ = baseBreakJ * (1.0 + confinement);
         if (!shear && !event.surface().isEmpty()) {
            recordStrikerFace(event.levelKey(), target.getX(), target.getY(), target.getZ(), adjustedBreakJ);
         }
         if (protectedHit) {
            // The glue can prevent cracking while allowing an intact, weakly supported tip to fall.
            if (cellK < adjustedBreakJ) FractureRepair.consider(level, sl, target, state, cellK / adjustedBreakJ, event);
            return 0;
         }
         SublevelDamageAccumulator.AccKey accKey = new SublevelDamageAccumulator.AccKey(event.levelKey(), sl.getRuntimeId(), localX, localY, localZ, mc);
         SublevelDamageAccumulator.Snapshot snap = SublevelDamageAccumulator.accumulate(
            event.levelKey(), sl.getRuntimeId(), localX, localY, localZ, mc, cellK, adjustedBreakJ, level.getGameTime(), identity
         );
         if (ImpactRuntimeConfig.LOG_PHASE3A) {
            LOGGER.info(
               "[TI3A-D] tryBreak sl={} kImpact={} plotCp=({},{},{}) local=({},{},{}) block={} mc={} confinement={} breakJ={} ratio={} state={}",
               new Object[]{
                  sl,
                  String.format("%.2f", cellK),
                  String.format("%.3f", event.cpX()),
                  String.format("%.3f", event.cpY()),
                  String.format("%.3f", event.cpZ()),
                  localX,
                  localY,
                  localZ,
                  blockId,
                  mc,
                  String.format("%.3f", confinement),
                  String.format("%.1f", adjustedBreakJ),
                  String.format("%.3f", snap.ratio()),
                  snap.damageState()
               }
            );
         }

         if (ImpactRuntimeConfig.LOG_PHASE3A_VERBOSE) {
            LOGGER.info(
               "[TI3A-V] calcPath: local=({},{},{}) block={} mc={} hardness={} blast={} crackJ={} baseBreakJ={} confinement={} adjBreakJ={} cellK={} elasticFloorJ={} accRatio={} state={}",
               new Object[]{
                  localX,
                  localY,
                  localZ,
                  blockId,
                  mc,
                  String.format("%.2f", hardness),
                  String.format("%.2f", blastResist),
                  String.format("%.1f", victimCrackJ),
                  String.format("%.1f", baseBreakJ),
                  String.format("%.4f", confinement),
                  String.format("%.1f", adjustedBreakJ),
                  String.format("%.2f", cellK),
                  String.format("%.1f", ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR * adjustedBreakJ),
                  String.format("%.4f", snap.ratio()),
                  snap.damageState()
               }
            );
         }

         if (!shear && snap.damageState() != DamageState.CRITICAL && cellK < adjustedBreakJ) {
            FractureRepair.consider(level, sl, target, state, cellK / adjustedBreakJ, event);
         }
         // A primary failure passes only its excess into the local wave. Neither part
         // can subsequently restore the striker's penetration velocity.
         boolean broken = finishCellDamage(level, sl, plot, accessor, state, cellK, snap, event, type, incidentJ);
         return broken && ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE ? cellK : Math.min(cellK, adjustedBreakJ);
      }
   }

   /** Static loads and section shear may sever one joint, without a second impact wave. */
   public static boolean finishCellDamage(ServerLevel level, ServerSubLevel sl, ServerLevelPlot plot,
         EmbeddedPlotLevelAccessor accessor, BlockState state, double cellK, SublevelDamageAccumulator.Snapshot snap,
         DeferredSublevelDamageEvent event) {
      return finishCellDamage(level, sl, plot, accessor, state, cellK, snap, event,
         event == null ? GlueRule.WEIGHT : GlueRule.DIRECT, event == null ? 0 : cellK);
   }

   private static boolean finishCellDamage(ServerLevel level, ServerSubLevel sl, ServerLevelPlot plot,
         EmbeddedPlotLevelAccessor accessor, BlockState state, double cellK, SublevelDamageAccumulator.Snapshot snap,
         DeferredSublevelDamageEvent event, int type, double incidentJ) {
      boolean shear = type == GlueRule.SHEAR;
      var accKey = snap.key();
      int localX = accKey.localX(), localY = accKey.localY(), localZ = accKey.localZ();
      BlockPos center = plot.getCenterBlock();
      BlockPos absPos = new BlockPos(center.getX() + localX, center.getY() + localY, center.getZ() + localZ);
      if (GlueStore.protectedAt(level, absPos, type, incidentJ)) return false;
      if (snap.damageState() == DamageState.CRITICAL && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING) {
         BlockPos localBlockPos = new BlockPos(localX, localY, localZ);
         ItemStack dropTool = resolveDropTool(cellK);
         BlockEntity be = dropTool != null && state.hasBlockEntity() ? accessor.getBlockEntity(localBlockPos) : null;
         var child = FractureRepair.separateCell(level, sl, absPos, state, event, type, incidentJ);
         boolean broke;
         if (child != null) {
            // Sable's move hook has already migrated the critical hit to the new anchor.
            // It paid for this separation. Do not replay it after the child's ledger restores.
            SublevelDamageAccumulator.removeEntry(new SublevelDamageAccumulator.AccKey(
               accKey.levelKey(), child.getRuntimeId(), 0, 0, 0, accKey.materialClass()));
            broke = true;
         } else {
            if (sl.isRemoved() || level.getBlockState(absPos) != state) return false;
            broke = SableFeedback.destroy(level, sl, absPos, DisguisedMaterialResolver.resolve(level, absPos, state),
               event, cellK, shear ? ImpactBurst.SHEAR : 0, type, incidentJ);
            if (broke && dropTool != null) Block.dropResources(state, level, absPos, be, null, dropTool);
         }
         if (ImpactRuntimeConfig.LOG_PHASE3A) {
            LOGGER.info("[TI3A-D] destroyBlock local=({},{},{}) result={}", new Object[]{localX, localY, localZ, broke});
         }

         if (broke) {
            if (TRACK_TEST_BREAKS) PHASE3A_BROKEN_SUBLEVELS.add(sl);
            SublevelDamageAccumulator.removeEntry(accKey);
            if (!sl.isRemoved() && !shear && event != null && ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE) {
               // Contact filtering uses voxel-centred indices. Stress propagation expects
               // block-space coordinates where the centre of cell 0 is at 0.5.
               double offset = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED ? 0.5 : 0;
               // Opposite rails have independent contact normals. A shared representative
               // point would turn the other rail's vertical compression into lateral tearing.
               boolean floor = !event.surface().isEmpty();
               SubLevelFractureHelper.execute(sl, accessor, level, center, localX, localY, localZ,
                  ImpactBudget.excess(cellK, snap.breakThresholdJ()),
                  floor ? localX + .5 : event.cpX() + offset, floor ? localY : event.cpY() + offset,
                  floor ? localZ + .5 : event.cpZ() + offset, event);
            }

            return true;
         }
      } else if (ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) {
         int progress = CrackOverlayTracker.ratioToProgress(snap.damageState(), snap.ratio());
         SublevelDamageAccumulator.monotonicProgress(accKey, progress);
      }

      return false;
   }

   private static double resolveOtherFaceBreakJ(ServerLevel level, DeferredSublevelDamageEvent event) {
      if (Double.isNaN(event.otherCpX())) return Double.NaN;
      try {
         var other = DamageBodies.get(level, event.otherRuntimeId());
         if (other == null) return Double.NaN;
         var pos = DamageBodies.plotPos(other, Phase3ADamage.faceAwareRound(event.otherCpX()),
            Phase3ADamage.faceAwareRound(event.otherCpY()), Phase3ADamage.faceAwareRound(event.otherCpZ()));
         var state = DamageBodies.state(other, pos);
         if (state == null || state.isAir()) return Double.NaN;
         return ImpactMaterials.breakEnergy(level, pos, DisguisedMaterialResolver.resolve(level, pos, state));
      } catch (RuntimeException | LinkageError unavailable) {
         return Double.NaN;
      }
   }

   private static MaterialThresholdProfile.MaterialClass contactMaterial(ServerLevel level, BlockPos pos, BlockState state) {
      var material = DisguisedMaterialResolver.resolve(level, pos, state);
      return MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString());
   }

   private static double shockReaction(ServerLevel level, BlockPos pos, double work, DeferredSublevelDamageEvent event) {
      if (!(work > 0) || !level.hasChunkAt(pos)) return 0;
      BlockState state = level.getBlockState(pos);
      if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) return 0;
      var cover = DisguisedMaterialResolver.resolve(level, pos, state);
      var id = BuiltInRegistries.BLOCK.getKey(cover.getBlock()).toString();
      var material = MaterialThresholdProfile.classify(id);
      if (material == MaterialThresholdProfile.MaterialClass.BRITTLE)
         return Math.min(work, MaterialThresholdProfile.threshold(material) * MaterialThresholdProfile.breakMultiplier(material));
      if (material != MaterialThresholdProfile.MaterialClass.SOFT_SOIL) return work;
      double crack = BlockHardnessProfile.crackThresholdJ(cover.getDestroySpeed(level, pos),
         cover.getBlock().getExplosionResistance(), id);
      double[] neighbors = ImpactMaterials.neighborCracks(level, pos, 1);
      double confinement = ConfinementFactor.compute(neighbors, crack, event.impactDirX(), event.impactDirY(), event.impactDirZ());
      return StructuralShock.soilReaction(work, confinement);
   }

   private record TerrainVictim(
      BlockPos pos,
      BlockState state,
      float hardness,
      float blastResist,
      double breakJ,
      double crackJ,
      MaterialThresholdProfile.MaterialClass matClass
   ) {}

   private static TerrainVictim findTerrainVictim(ServerLevel level, DeferredSublevelDamageEvent event) {
      double vx = event.visX();
      double vy = event.visY();
      double vz = event.visZ();
      double dx = event.impactDirX();
      double dy = event.impactDirY();
      double dz = event.impactDirZ();
      if (!Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)) {
         return null;
      }

      if (!Double.isFinite(dx) || !Double.isFinite(dy) || !Double.isFinite(dz)) {
         return null;
      }

      BlockPos wp = new BlockPos(Penetration.struckCell(vx, dx), Penetration.struckCell(vy, dy), Penetration.struckCell(vz, dz));
      if (!level.hasChunkAt(wp)) return null;
      BlockState ws = level.getBlockState(wp);
      if (ws.isAir() || ws.getCollisionShape(level, wp).isEmpty()) {
         var hit = DeferredDamageQueue.contactAtSeam(event);
         if (hit == null) return null;
         wp = new BlockPos(hit.posX(), hit.posY(), hit.posZ());
         if (!level.hasChunkAt(wp)) return null;
         ws = level.getBlockState(wp);
         if (!BuiltInRegistries.BLOCK.getKey(ws.getBlock()).toString().equals(hit.victimBlock())
            || ws.getCollisionShape(level, wp).isEmpty()) return null;
      }
      BlockState worldMaterial = DisguisedMaterialResolver.resolve(level, wp, ws);
      float wh = worldMaterial.getDestroySpeed(level, wp);
      float wb = worldMaterial.getBlock().getExplosionResistance();
      String wId = BuiltInRegistries.BLOCK.getKey(worldMaterial.getBlock()).toString();
      double victimBreakJ = BlockHardnessProfile.breakThresholdJ(wh, wb, wId);
      if (!Double.isFinite(victimBreakJ)) return null;
      double victimCrackJ = BlockHardnessProfile.crackThresholdJ(wh, wb, wId);
      return new TerrainVictim(wp, ws, wh, wb, victimBreakJ, victimCrackJ, MaterialThresholdProfile.classify(wId));
   }

   private static boolean isTerrainYieldableInFront(ServerLevel level, DeferredSublevelDamageEvent event, TerrainVictim victim, double strikerBreakJ) {
      if (victim == null) {
         return false;
      }

      double[] nCracks = ImpactMaterials.neighborCracks(level, victim.pos(), 1);
      double conf = ConfinementFactor.compute(
         nCracks, victim.crackJ(), event.impactDirX(), event.impactDirY(), event.impactDirZ()
      );
      boolean verticalTravel = Math.abs(event.impactDirY()) >= Math.abs(event.impactDirX())
         && Math.abs(event.impactDirY()) >= Math.abs(event.impactDirZ());
      int undisturbedSurfaceY = sampleUndisturbedSurfaceY(level, victim.pos().getX(), victim.pos().getZ(), verticalTravel);
      double overburdenDepth = (double)(undisturbedSurfaceY - victim.pos().getY());
      double victimDensity = MaterialPropertiesProfile.of(victim.hardness(), victim.blastResist(), victim.matClass()).densityKgM3();
      double overburdenJ = ConfinementFactor.overburdenEnergyJ(overburdenDepth, victimDensity);
      double effectiveBreakJ = victim.breakJ() * (1.0 + conf) + overburdenJ;
      return effectiveBreakJ <= strikerBreakJ * ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE;
   }

   private static int sampleUndisturbedSurfaceY(ServerLevel level, int columnX, int columnZ, boolean verticalTravel) {
      int margin = ImpactRuntimeConfig.PENETRATION_FOOTPRINT_RADIUS + 3;
      int obX = columnX + (verticalTravel ? margin : 0);
      int obZ = columnZ + (verticalTravel ? 0 : margin);
      return level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, obX, obZ);
   }

   private static boolean hasSolidTerrainAlongImpact(ServerLevel level, double vx, double vy, double vz, double dirX, double dirY, double dirZ) {
      boolean hasDir = Double.isFinite(dirX) && Double.isFinite(dirY) && Double.isFinite(dirZ) && (dirX != 0.0 || dirY != 0.0 || dirZ != 0.0);
      int maxSteps = hasDir ? 4 : 0;

      for (int step = 0; step <= maxSteps; step++) {
         int bx = (int)Math.floor(vx + (double)step * dirX);
         int by = (int)Math.floor(vy + (double)step * dirY);
         int bz = (int)Math.floor(vz + (double)step * dirZ);

         for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
               for (int dz = -1; dz <= 1; dz++) {
                  BlockPos p = new BlockPos(bx + dx, by + dy, bz + dz);
                  if (level.hasChunkAt(p) && !level.getBlockState(p).isAir()) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static int[] findInwardFallbackLocal(EmbeddedPlotLevelAccessor accessor, int lx, int ly, int lz, double impDirX, double impDirY, double impDirZ) {
      boolean hasDir = Double.isFinite(impDirX) && Double.isFinite(impDirY) && Double.isFinite(impDirZ);
      if (hasDir) {
         double ax = Math.abs(impDirX);
         double ay = Math.abs(impDirY);
         double az = Math.abs(impDirZ);
         int dx = 0;
         int dy = 0;
         int dz = 0;
         if (ay >= ax && ay >= az) {
            dy = impDirY > 0.0 ? -1 : 1;
         } else if (ax >= az) {
            dx = impDirX > 0.0 ? -1 : 1;
         } else {
            dz = impDirZ > 0.0 ? -1 : 1;
         }

         BlockState s1 = accessor.getBlockState(new BlockPos(lx + dx, ly + dy, lz + dz));
         if (s1 != null && !s1.isAir()) {
            return new int[]{lx + dx, ly + dy, lz + dz};
         }
      }

      int[][] nb = new int[][]{{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

      for (int[] n : nb) {
         BlockState s = accessor.getBlockState(new BlockPos(lx + n[0], ly + n[1], lz + n[2]));
         if (s != null && !s.isAir()) {
            return new int[]{lx + n[0], ly + n[1], lz + n[2]};
         }
      }

      return null;
   }

   public static ItemStack resolveDropTool(double kImpact) {
      try {
         Item item = switch (TrueImpactConfig.DROP_MODE.get()) {
            case DISABLED -> null;
            case ALL -> Items.NETHERITE_PICKAXE;
            case BY_FORCE -> toolForEnergy(kImpact);
         };
         if (item == null) return null;
         double chance = TrueImpactConfig.DROP_CHANCE.get();
         if (chance < 1 && ThreadLocalRandom.current().nextDouble() >= chance) return null;
         return new ItemStack(item);
      } catch (IllegalStateException unavailable) {
         return new ItemStack(Items.NETHERITE_PICKAXE);
      }
   }

   private static Item toolForEnergy(double energy) {
      if (energy <= TrueImpactConfig.NETHERITE_PICKAXE_MAX_J.get()) return Items.NETHERITE_PICKAXE;
      if (energy <= TrueImpactConfig.DIAMOND_PICKAXE_MAX_J.get()) return Items.DIAMOND_PICKAXE;
      if (energy <= TrueImpactConfig.IRON_PICKAXE_MAX_J.get()) return Items.IRON_PICKAXE;
      if (energy <= TrueImpactConfig.STONE_PICKAXE_MAX_J.get()) return Items.STONE_PICKAXE;
      if (energy <= TrueImpactConfig.WOODEN_PICKAXE_MAX_J.get()) return Items.WOODEN_PICKAXE;
      return null;
   }

   private static void dropDebris(ServerLevel level, int x, int y, int z) {
      BlockPos pos = new BlockPos(x, y, z);
      if (level.hasChunkAt(pos)) {
         Item item = level.getBlockState(pos).getBlock().asItem();
         if (item != Items.AIR) {
            ItemEntity entity = new ItemEntity(level, (double)x + 0.5, (double)y + 0.5, (double)z + 0.5, new ItemStack(item, 1));
            entity.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.1, level.random.nextDouble() * 0.05 + 0.05, (level.random.nextDouble() - 0.5) * 0.1);
            level.addFreshEntity(entity);
         }
      }
   }

   private static void emitPracticeFeedback(ServerLevel level, ServerSubLevel sl, DeferredSublevelDamageEvent event) {
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK) return;
      var accessor = sl.getPlot().getEmbeddedLevelAccessor();
      BlockPos local = new BlockPos(Phase3ADamage.faceAwareRound(event.cpX()),
         Phase3ADamage.faceAwareRound(event.cpY()), Phase3ADamage.faceAwareRound(event.cpZ()));
      if (accessor.getBlockState(local).isAir()) {
         int[] found = findInwardFallbackLocal(accessor, local.getX(), local.getY(), local.getZ(),
            event.gridDirX(), event.gridDirY(), event.gridDirZ());
         if (found == null) return;
         local = new BlockPos(found[0], found[1], found[2]);
      }
      BlockPos abs = sl.getPlot().getCenterBlock().offset(local);
      BlockState state = DisguisedMaterialResolver.resolve(level, abs, accessor.getBlockState(local));
      if (!state.isAir() && DamageFeedbackTracker.shouldEmit(event.levelKey(), abs.getX(), abs.getY(), abs.getZ(),
         DamageState.CRITICAL, level.getServer().getTickCount())) {
         SableFeedback.cell(level, sl, abs, state, event, event.kImpact(), 0);
      }
   }

   private static void collectContactDust(ServerLevel level, DeferredDamageEvent hit, List<DeferredDamageEvent> contacts) {
      if (level == null || level.players().isEmpty() || !(hit.kImpact() > 0)
            || contacts.size() >= 2 * DamageFeedbackTracker.remainingBudget(level.getServer().getTickCount())) return;
      for (var viewer : level.players()) {
         if (viewer.distanceToSqr(hit.posX() + 0.5, hit.posY() + 0.5, hit.posZ() + 0.5) <= 48 * 48) {
            contacts.add(hit);
            return;
         }
      }
   }

   private static void emitContactDust(MinecraftServer server, DeferredDamageEvent hit) {
      ServerLevel level = findLevel(server, hit.levelKey());
      if (level == null || level.players().isEmpty()) return;
      BlockPos pos = new BlockPos(hit.posX(), hit.posY(), hit.posZ());
      if (!level.hasChunkAt(pos)) return;
      // Recheck after compaction, penetration or another strike may have changed the target.
      BlockState state = level.getBlockState(pos);
      if (!state.getFluidState().isEmpty() || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(hit.victimBlock())) return;
      BlockState surface = DisguisedMaterialResolver.resolve(level, pos, state);
      if (!ImpactBurst.drySolid(surface) || !surface.shouldSpawnTerrainParticles()
            || !DamageFeedbackTracker.shouldEmitDust(hit, server.getTickCount())) return;
      ImpactFeedback.offer(level, surface, Vec3.atCenterOf(pos), null, -hit.impactDirX(), -hit.impactDirY(),
         -hit.impactDirZ(), hit.kImpact(), ImpactBurst.DUST_ONLY | (hit.fastImpact() ? ImpactBurst.FAST_IMPACT : 0));
   }

   private static void emitDamageFeedback(ServerLevel level, DeferredDamageEvent hit) {
      BlockPos pos = new BlockPos(hit.posX(), hit.posY(), hit.posZ());
      if (level.hasChunkAt(pos)) {
         BlockState surface = DisguisedMaterialResolver.resolve(level, pos, level.getBlockState(pos));
         ImpactFeedback.offer(level, surface, Vec3.atCenterOf(pos), null, -hit.impactDirX(),
            -hit.impactDirY(), -hit.impactDirZ(), hit.kImpact(), hit.fastImpact() ? ImpactBurst.FAST_IMPACT : 0);
      }
   }

   private static ServerLevel findLevel(MinecraftServer server, String levelKey) {
      for (ServerLevel l : server.getAllLevels()) {
         if (l.dimension().location().toString().equals(levelKey)) {
            return l;
         }
      }

      return null;
   }

   private static void onConfigLoad(Loading event) {
      if (event.getConfig().getSpec() == TrueImpactConfig.SPEC) {
         applyConfig();
      }
   }

   private static void onConfigReload(Reloading event) {
      if (event.getConfig().getSpec() == TrueImpactConfig.SPEC) {
         applyConfig();
      }
   }

   /** Server command overrides expire on reload or when the server config is loaded for a new world. */
   public static void setGameplayMode(GameplayMode mode) {
      if (ImpactRuntimeConfig.GAMEPLAY_MODE != mode) {
         // An impact captured under one mode must never be applied under a more destructive one.
         DeferredDamageQueue.clear();
         DeferredWorldContactQueue.clear();
         DeferredSublevelDamageQueue.clear();
         DeferredContraptionDamageQueue.clear();
         ShearContacts.clear();
      }
      ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = TrueImpactConfig.ENABLE_DRIVING_PROTECTION.get();
      ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = mode.minimumNormalSpeed(TrueImpactConfig.DRIVING_MIN_NORMAL_SPEED_MS.get());
      ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR = mode.shearEnabled(TrueImpactConfig.ENABLE_IMPACT_SHEAR.get());
      ImpactRuntimeConfig.GAMEPLAY_MODE = mode;
   }

   private static void applyConfig() {
      setGameplayMode(TrueImpactConfig.GAMEPLAY_MODE.get().mode());
      ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE = TrueImpactConfig.ENABLE_STRESS_SYSTEM.get();
      ImpactRuntimeConfig.PREFER_FRACTURE = TrueImpactConfig.FAILURE_PRIORITY.get() == TrueImpactConfig.FailurePriority.FRACTURE;
      ImpactRuntimeConfig.STATIC_STRESS = new ImpactRuntimeConfig.StaticStress(
         TrueImpactConfig.ENABLE_STATIC_SELF_STRESS.get(), TrueImpactConfig.STRESS_PLAYER_BUILT_STRUCTURES.get(),
         TrueImpactConfig.STRESS_CHECK_INTERVAL_TICKS.get(), TrueImpactConfig.STRESS_MAX_BLOCKS_PER_TICK.get(),
         TrueImpactConfig.STRESS_BRITTLE_MATERIAL_SCALE.get(),
         (int)Math.ceil(TrueImpactConfig.STRESS_SUPPORT_GRACE_MINUTES.get() * 1200),
         TrueImpactConfig.LOG_STATIC_STRESS.get());
      ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = (Boolean)TrueImpactConfig.ENABLE_BLOCK_BREAKING.get();
      ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = (Boolean)TrueImpactConfig.ENABLE_DAMAGE_ACCUMULATION.get();
      ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS = (Boolean)TrueImpactConfig.ENABLE_WORLD_BLOCK_DAMAGE.get();
      ImpactRuntimeConfig.ENABLE_COMPACTION = (Boolean)TrueImpactConfig.ENABLE_COMPACTION.get();
      List<CompactionRule> parsedRules = new ArrayList<>();

      for (String line : (List<? extends String>)TrueImpactConfig.COMPACTION_RULES.get()) {
         CompactionRule rule = CompactionRule.parse(line);
         if (rule != null) {
            parsedRules.add(rule);
         } else {
            LOGGER.warn("[TI] Ignoring malformed compactionRules entry: {}", line);
         }
      }

      ImpactRuntimeConfig.COMPACTION_RULES = List.copyOf(parsedRules);
      List<BlockStrengthOverride> parsedOverrides = new ArrayList<>();

      for (String linex : (List<? extends String>)TrueImpactConfig.BLOCK_STRENGTH_OVERRIDES.get()) {
         BlockStrengthOverride override = BlockStrengthOverride.parse(linex);
         if (override != null) {
            parsedOverrides.add(override);
         } else {
            LOGGER.warn("[TI] Ignoring malformed blockStrengthOverrides entry: {}", linex);
         }
      }

      ImpactRuntimeConfig.BLOCK_STRENGTH_OVERRIDES = List.copyOf(parsedOverrides);
      ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE = (Boolean)TrueImpactConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE.get();
      ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_STRUCTURE = (Boolean)TrueImpactConfig.ENABLE_STRUCTURE_VS_STRUCTURE.get();
      ImpactRuntimeConfig.ENABLE_CREATE_INTERACTION = (Boolean)TrueImpactConfig.ENABLE_CREATE_INTERACTION.get();
      ImpactRuntimeConfig.CONTRAPTION_ANCHOR_STRENGTH_MULTIPLIER = (Double)TrueImpactConfig.CONTRAPTION_ANCHOR_STRENGTH_MULTIPLIER.get();
      ImpactRuntimeConfig.TRAIN_DERAIL_THRESHOLD_J = (Double)TrueImpactConfig.TRAIN_DERAIL_THRESHOLD_J.get();
      ImpactRuntimeConfig.MINECART_KILL_THRESHOLD_J = (Double)TrueImpactConfig.MINECART_KILL_THRESHOLD_J.get();
      ImpactRuntimeConfig.ENABLE_HANDLE_MASS_GRADIENT = (Boolean)TrueImpactConfig.ENABLE_HANDLE_MASS_GRADIENT.get();
      ImpactRuntimeConfig.PLAYER_DEFAULT_MASS_KG = (Double)TrueImpactConfig.PLAYER_DEFAULT_MASS_KG.get();
      SableImpactCapture.GLOBAL_DETECTION_THRESHOLD_J = (Double)TrueImpactConfig.DETECTION_THRESHOLD_J.get();
      CrackOverlayTracker.PER_BLOCK_UPDATE_COOLDOWN_TICKS = (Integer)TrueImpactConfig.CRACK_UPDATE_COOLDOWN_TICKS.get();
      ImpactRuntimeConfig.CRACK_COEFF = (Double)TrueImpactConfig.CRACK_COEFFICIENT.get();
      ImpactRuntimeConfig.CRACK_EXPONENT = (Double)TrueImpactConfig.CRACK_EXPONENT.get();
      ImpactRuntimeConfig.CRACK_MIN = (Double)TrueImpactConfig.CRACK_MIN_J.get();
      ImpactRuntimeConfig.CRACK_MAX = (Double)TrueImpactConfig.CRACK_MAX_J.get();
      ImpactRuntimeConfig.BREAK_BASE = (Double)TrueImpactConfig.BREAK_BASE_MULTIPLIER.get();
      ImpactRuntimeConfig.BREAK_COEFF = (Double)TrueImpactConfig.BREAK_COEFFICIENT.get();
      ImpactRuntimeConfig.BREAK_EXPONENT = (Double)TrueImpactConfig.BREAK_EXPONENT.get();
      ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE = (Double)TrueImpactConfig.STRIKER_YIELD_TOLERANCE.get();
      ImpactRuntimeConfig.STRUCTURE_VS_STRUCTURE_SPLIT_COEFFICIENT = (Double)TrueImpactConfig.STRUCTURE_VS_STRUCTURE_SPLIT_COEFFICIENT.get();
      ImpactRuntimeConfig.CONFINEMENT_PER_FACE_CAP = (Double)TrueImpactConfig.CONFINEMENT_PER_FACE_CAP.get();
      ImpactRuntimeConfig.CONFINEMENT_DIRECTION_BASE = (Double)TrueImpactConfig.CONFINEMENT_DIRECTION_BASE.get();
      ImpactRuntimeConfig.CONFINEMENT_DIRECTION_AMPLITUDE = (Double)TrueImpactConfig.CONFINEMENT_DIRECTION_AMPLITUDE.get();
      ImpactRuntimeConfig.OVERBURDEN_EFFICIENCY = (Double)TrueImpactConfig.OVERBURDEN_EFFICIENCY.get();
      ImpactRuntimeConfig.SOFT_SOIL_THRESHOLD_J = (Double)TrueImpactConfig.SOFT_SOIL_THRESHOLD_J.get();
      ImpactRuntimeConfig.BRITTLE_THRESHOLD_J = (Double)TrueImpactConfig.BRITTLE_THRESHOLD_J.get();
      ImpactRuntimeConfig.WOOD_THRESHOLD_J = (Double)TrueImpactConfig.WOOD_THRESHOLD_J.get();
      ImpactRuntimeConfig.STONE_THRESHOLD_J = (Double)TrueImpactConfig.STONE_THRESHOLD_J.get();
      ImpactRuntimeConfig.METAL_THRESHOLD_J = (Double)TrueImpactConfig.METAL_THRESHOLD_J.get();
      ImpactRuntimeConfig.HIGH_STRENGTH_THRESHOLD_J = (Double)TrueImpactConfig.HIGH_STRENGTH_THRESHOLD_J.get();
      ImpactRuntimeConfig.GENERIC_THRESHOLD_J = (Double)TrueImpactConfig.GENERIC_THRESHOLD_J.get();
      ImpactRuntimeConfig.FEEDBACK_COOLDOWN_TICKS = (Integer)TrueImpactConfig.FEEDBACK_COOLDOWN_TICKS.get();
      ImpactRuntimeConfig.FEEDBACK_BUDGET_PER_TICK = (Integer)TrueImpactConfig.FEEDBACK_BUDGET_PER_TICK.get();

      try {
         ImpactRuntimeConfig.LOG_BLOCK_CALLBACK = (Boolean)TrueImpactConfig.LOG_BLOCK_CALLBACK.get();
         ImpactRuntimeConfig.LOG_PATH1 = (Boolean)TrueImpactConfig.LOG_PATH1.get();
         ImpactRuntimeConfig.LOG_PHASE3A = (Boolean)TrueImpactConfig.LOG_PHASE3A.get();
         ImpactRuntimeConfig.LOG_PHASE4A = (Boolean)TrueImpactConfig.LOG_PHASE4A.get();
         ImpactRuntimeConfig.LOG_IMPACT_CAPTURE = (Boolean)TrueImpactConfig.LOG_IMPACT_CAPTURE.get();
         ImpactRuntimeConfig.LOG_BODY_SNAPSHOT = (Boolean)TrueImpactConfig.LOG_BODY_SNAPSHOT.get();
         ImpactRuntimeConfig.LOG_ENERGY_SUMMARY = (Boolean)TrueImpactConfig.LOG_ENERGY_SUMMARY.get();
         ImpactRuntimeConfig.LOG_PHASE3A_VERBOSE = (Boolean)TrueImpactConfig.LOG_PHASE3A_VERBOSE.get();
      } catch (Throwable var5) {
      }

      try {
         ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR = (Double)TrueImpactConfig.SUBLEVEL_ELASTIC_FLOOR.get();
         ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = (Integer)TrueImpactConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS.get();
         ImpactRuntimeConfig.SUBLEVEL_MAX_DELTA_V_MS = (Double)TrueImpactConfig.SUBLEVEL_MAX_DELTA_V_MS.get();
         ImpactRuntimeConfig.ENABLE_PENETRATION = (Boolean)TrueImpactConfig.ENABLE_PENETRATION.get();
         ImpactRuntimeConfig.PENETRATION_TRIGGER_J = (Double)TrueImpactConfig.PENETRATION_TRIGGER_J.get();
         ImpactRuntimeConfig.PENETRATION_MAX_SPEED_MS = (Double)TrueImpactConfig.PENETRATION_MAX_SPEED_MS.get();
         ImpactRuntimeConfig.PENETRATION_MIN_SPEED_MS = (Double)TrueImpactConfig.PENETRATION_MIN_SPEED_MS.get();
         ImpactRuntimeConfig.PENETRATION_LOSS_FACTOR = (Double)TrueImpactConfig.PENETRATION_LOSS_FACTOR.get();
         ImpactRuntimeConfig.PENETRATION_FOOTPRINT_RADIUS = (Integer)TrueImpactConfig.PENETRATION_FOOTPRINT_RADIUS.get();
         ImpactRuntimeConfig.PENETRATION_BUDGET_CAP_J = (Double)TrueImpactConfig.PENETRATION_BUDGET_CAP_J.get();
      } catch (Throwable var4) {
      }

      LOGGER.info(
         "[TI] Config applied: breaking={} accumulation={} worldDamage={} threshold={}J",
         new Object[]{
            ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING,
            ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION,
            ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS,
            SableImpactCapture.GLOBAL_DETECTION_THRESHOLD_J
         }
      );
   }

   private void onServerStopped(ServerStoppedEvent event) {
      if (DistInfo.isSableLoaded()) { SubLevelShockHelper.clear(); FractureRepair.clear(); }
      DamageSession.close(event.getServer());
      // A diagnostic reset must not erase persistent gameplay damage.
      BlockDamageAccumulator.clear();
      SublevelDamageAccumulator.clear();
      DiagnosticStateManager.clearAll();
      LOGGER.info("True Impact: diagnostic state cleared on server stop");
   }

   private static final class ServerLevelBlockView implements BlockView {
      private final ServerLevel level;

      ServerLevelBlockView(ServerLevel level) {
         this.level = level;
      }

      @Override
      public boolean hasChunkAt(int x, int y, int z) {
         return this.level.hasChunkAt(new BlockPos(x, y, z));
      }

      @Override
      public String getBlockId(int x, int y, int z) {
         BlockPos pos = new BlockPos(x, y, z);
         ResourceLocation loc = BuiltInRegistries.BLOCK.getKey(this.level.getBlockState(pos).getBlock());
         return loc != null ? loc.toString() : "minecraft:air";
      }

      @Override
      public boolean setBlock(int x, int y, int z, String targetBlockId) {
         ResourceLocation loc = ResourceLocation.tryParse(targetBlockId);
         if (loc == null) {
            return false;
         } else {
            Optional<Block> blockOpt = BuiltInRegistries.BLOCK.getOptional(loc);
            return blockOpt.isEmpty() ? false : this.level.setBlockAndUpdate(new BlockPos(x, y, z), blockOpt.get().defaultBlockState());
         }
      }
   }
}
