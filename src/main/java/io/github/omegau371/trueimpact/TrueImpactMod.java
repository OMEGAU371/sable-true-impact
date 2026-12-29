package io.github.omegau371.trueimpact;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.KinematicContraption;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.EmbeddedPlotLevelAccessor;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import io.github.omegau371.trueimpact.command.DamageCommand;
import io.github.omegau371.trueimpact.command.GameplayModeCommand;
import io.github.omegau371.trueimpact.command.PerfCommand;
import io.github.omegau371.trueimpact.command.StressCommand;
import io.github.omegau371.trueimpact.sable.StaticStressSystem;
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
import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.BlockStrengthOverride;
import io.github.omegau371.trueimpact.damage.BlockView;
import io.github.omegau371.trueimpact.damage.CompactionRule;
import io.github.omegau371.trueimpact.damage.ConfinementFactor;
import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.DamageFeedbackTracker;
import io.github.omegau371.trueimpact.damage.DamageState;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageEvent;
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
import io.github.omegau371.trueimpact.sable.ContraptionContact;
import io.github.omegau371.trueimpact.sable.SableEventBridge;
import io.github.omegau371.trueimpact.sable.SableImpactCapture;
import io.github.omegau371.trueimpact.stress.SubLevelFractureHelper;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
import java.util.StringJoiner;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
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
   private static final Map<String, Double> STRIKER_FACE_BREAK_J = new HashMap<>();
   private static final double INDESTRUCTIBLE_BREAK_J = 1.0E9;
   private static final Map<BlockDamageAccumulator.AccKey, Double> ANCHOR_DAMAGE = new HashMap<>();
   private static final Map<Integer, double[][]> CONTRAPTION_BLOCK_CACHE = new HashMap<>();

   private static void recordStrikerFace(String levelKey, double visX, double visY, double visZ, double strikerBreakJ) {
      if (Double.isFinite(visX) && Double.isFinite(strikerBreakJ)) {
         String key = levelKey + ":" + BlockPos.asLong((int)Math.floor(visX), (int)Math.floor(visY), (int)Math.floor(visZ));
         STRIKER_FACE_BREAK_J.merge(key, strikerBreakJ, Math::max);
      }
   }

   private static double lookupStrikerFaceBreakJ(String levelKey, int bx, int by, int bz) {
      if (STRIKER_FACE_BREAK_J.isEmpty()) {
         return 0.0;
      } else {
         double best = 0.0;

         for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
               for (int dz = -2; dz <= 2; dz++) {
                  Double v = STRIKER_FACE_BREAK_J.get(levelKey + ":" + BlockPos.asLong(bx + dx, by + dy, bz + dz));
                  if (v != null && v > best) {
                     best = v;
                  }
               }
            }
         }

         return best;
      }
   }

   public TrueImpactMod(IEventBus modBus, ModContainer container) {
      container.registerConfig(Type.SERVER, TrueImpactConfig.SPEC);
      LOGGER.info("True Impact {} initializing", TrueImpactVersion.VERSION);
      modBus.addListener(TrueImpactMod::onConfigLoad);
      modBus.addListener(TrueImpactMod::onConfigReload);
      NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
      NeoForge.EVENT_BUS.addListener(this::onBlockBreak);
      NeoForge.EVENT_BUS.addListener(this::onServerTick);
      NeoForge.EVENT_BUS.addListener(this::onServerTickPost);
      NeoForge.EVENT_BUS.addListener(this::onServerStopped);
      DiagnosticStateManager.registerFlushHook(BlockDamageAccumulator::clear);
      DiagnosticStateManager.registerFlushHook(DamageFeedbackTracker::clear);
      DiagnosticStateManager.registerFlushHook(MaterialResponsePlanner::clear);
      DiagnosticStateManager.registerFlushHook(CrackOverlayTracker::clear);
      if (DistInfo.isSableLoaded()) DiagnosticStateManager.registerFlushHook(StaticStressSystem::clear);
      DiagnosticStateManager.registerFlushHook(SublevelDamageAccumulator::clear);
      DiagnosticStateManager.registerFlushHook(ShearContacts::clear);
      DiagnosticStateManager.registerFlushHook(DeferredContraptionDamageQueue::clear);
      DiagnosticStateManager.registerFlushHook(ANCHOR_DAMAGE::clear);
      DiagnosticStateManager.registerFlushHook(ImpactPerformance::clear);
      DiagnosticStateManager.registerFlushHook(CONTRAPTION_BLOCK_CACHE::clear);
      if (DistInfo.isSableLoaded()) {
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
         BlockPos var8 = event.getPos();
         String levelKey = level.dimension().location().toString();
         String blockId = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()).toString();
         BlockDamageAccumulator.AccKey key = new BlockDamageAccumulator.AccKey(levelKey, var8.getX(), var8.getY(), var8.getZ(), blockId);
         int breakerId = CrackOverlayTracker.removeEntry(key);
         if (breakerId != Integer.MIN_VALUE) {
            level.destroyBlockProgress(breakerId, var8, -1);
         }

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
         int var4 = ExperimentLog.logDroppedSummaryIfNeeded();
      }
   }

   private void onServerTickPost(Post event) {
      ImpactPerformance.beginDamage();
      try {
         processDamage(event);
         // Re-evaluate supports after all terrain, penetration and structure mutations this tick.
         if (DistInfo.isSableLoaded()) StaticStressSystem.tick(event.getServer());
      } finally {
         ImpactPerformance.finishTick();
      }
   }

   private void processDamage(Post event) {
      STRIKER_FACE_BREAK_J.clear();
      if (DistInfo.isSableLoaded()) {
         shearCellsLeft = SectionShear.MAX_CELLS;
         try {
            applyDeferredSublevelDamage(event.getServer());
         } finally {
            ShearContacts.clear();
         }
         applyDeferredContraptionDamage(event.getServer());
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
                  emitDamageFeedback(level, hit.posX(), hit.posY(), hit.posZ(), DamageState.CRITICAL);
               }
            }
         }
         return;
      }
      if (!events.isEmpty()) {
         if (ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS || ImpactRuntimeConfig.ENABLE_COMPACTION) {
            MinecraftServer server = event.getServer();
            if (ImpactRuntimeConfig.LOG_ENERGY_SUMMARY && !events.isEmpty()) {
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

            for (DeferredDamageEvent raw : events) {
               DeferredDamageEvent e = raw;
               String materialId = raw.victimBlock();
               double victimBaseBreakJ = raw.threshold();
               ServerLevel level = findLevel(server, raw.levelKey());
               if (level != null) {
                  BlockPos checkPos = new BlockPos(raw.posX(), raw.posY(), raw.posZ());
                  if (level.hasChunkAt(checkPos)) {
                     BlockState current = level.getBlockState(checkPos);
                     String currentId = BuiltInRegistries.BLOCK.getKey(current.getBlock()).toString();
                     if (!currentId.equals(raw.victimBlock())) {
                        BlockDamageAccumulator.AccKey staleKey = new BlockDamageAccumulator.AccKey(
                           raw.levelKey(), raw.posX(), raw.posY(), raw.posZ(), raw.victimBlock()
                        );
                        BlockDamageAccumulator.removeEntry(staleKey);
                        MaterialResponsePlanner.forget(staleKey);
                        int staleBreakerId = CrackOverlayTracker.removeEntry(staleKey);
                        if (staleBreakerId != Integer.MIN_VALUE) {
                           level.destroyBlockProgress(staleBreakerId, checkPos, -1);
                        }
                        continue;
                     }

                     // Read block entities only after the server has revalidated the actual victim.
                     BlockState material = DisguisedMaterialResolver.resolve(level, checkPos, current);
                     materialId = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
                     float hardness = material.getDestroySpeed(level, checkPos);
                     if (hardness < 0.0F) continue;
                     float blastResist = material.getBlock().getExplosionResistance();
                     double baseThreshold = BlockHardnessProfile.breakThresholdJ(hardness, blastResist, materialId);
                     double victimCrack = BlockHardnessProfile.crackThresholdJ(hardness, blastResist, materialId);
                     int confinementRadius = ConfinementFactor.dynamicRadius(raw.kImpact());
                     double[] neighborCracks = sampleNeighborCrackThresholds(level, checkPos, confinementRadius);
                     double confinement = ConfinementFactor.compute(neighborCracks, victimCrack, raw.impactDirX(), raw.impactDirY(), raw.impactDirZ());
                     victimBaseBreakJ = baseThreshold;
                     e = raw.withMaterial(MaterialThresholdProfile.classify(materialId), baseThreshold * (1.0 + confinement));
                  }
               }

               double strikerBreakJ = lookupStrikerFaceBreakJ(e.levelKey(), e.posX(), e.posY(), e.posZ());
               if (strikerBreakJ > 0.0) {
                  if (victimBaseBreakJ > strikerBreakJ * ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE) {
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
                     int breaker = CrackOverlayTracker.removeEntry(key);
                     if (breaker != Integer.MIN_VALUE) {
                        level.destroyBlockProgress(breaker, new BlockPos(key.posX(), key.posY(), key.posZ()), -1);
                     }
                  }) : null;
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
                           blockBroken = level.destroyBlock(breakPos, false);
                           if (blockBroken) {
                              if (dropTool != null) Block.dropResources(bs, level, breakPos, be, null, dropTool);
                              level.destroyBlockProgress(CrackOverlayTracker.fakeBreakerIdFor(snap.key()), breakPos, -1);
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
                  if (level != null && DamageFeedbackTracker.shouldEmit(e.levelKey(), e.posX(), e.posY(), e.posZ(), snap.damageState(), (long)server.getTickCount())) {
                     emitDamageFeedback(level, e.posX(), e.posY(), e.posZ(), snap.damageState());
                  }

                  if (!blockBroken && level != null) {
                     int crackProgress = CrackOverlayTracker.tryUpdate(snap.key(), snap.damageState(), snap.ratio(), (long)server.getTickCount());
                     if (crackProgress >= 0) {
                        applyCrackOverlay(level, snap.key(), crackProgress);
                     }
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
                     List<ServerSubLevel> allSubs = container.getAllSubLevels();

                     for (DeferredSublevelDamageEvent event : events) {
                        if (event.otherRuntimeId() >= 0 && !ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_STRUCTURE) continue;
                        if (lk.equals(event.levelKey())) {
                           boolean found = false;

                           for (ServerSubLevel sl : allSubs) {
                              if (sl.getRuntimeId() == event.sublevelRuntimeId()) {
                                 found = true;
                                 if (ImpactRuntimeConfig.LOG_PHASE3A) {
                                    LOGGER.info(
                                       "[TI3A-D] matched sl={} removed={} kImpact={}", new Object[]{sl, sl.isRemoved(), String.format("%.2f", event.kImpact())}
                                    );
                                 }

                                 if (!sl.isRemoved()) {
                                    if (mode.allowsStructureDamage()) {
                                       tryBreakSublevelBlock(level, sl, event);
                                    } else {
                                       emitPracticeFeedback(level, sl, event);
                                    }
                                 }
                                 break;
                              }
                           }

                           if (!found && ImpactRuntimeConfig.LOG_PHASE3A) {
                              LOGGER.info("[TI3A-D] no sl found for runtimeId={} levelKey={}", event.sublevelRuntimeId(), event.levelKey());
                           }
                        }
                     }
                  }
               }
            } catch (Throwable var12) {
               LOGGER.warn("[TI] Phase 3A sublevel damage failed: {}", var12.getMessage());
            }
         }
      }
   }

   private static void applyDeferredContraptionDamage(MinecraftServer server) {
      List<DeferredContraptionDamageEvent> events = DeferredContraptionDamageQueue.drainAll();
      ImpactPerformance.contraption(events.size());
      if (!events.isEmpty()) {
         if (ImpactRuntimeConfig.GAMEPLAY_MODE.allowsWorldDamage() && ImpactRuntimeConfig.ENABLE_CREATE_INTERACTION
            && ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING) {
            Map<String, DeferredContraptionDamageEvent> merged = new LinkedHashMap<>();

            for (DeferredContraptionDamageEvent e : events) {
               String key = e.levelKey() + ":" + e.sublevelRuntimeId();
               // The same strike may be reported by both the physics step and the callback.
               merged.merge(key, e, (a, b) -> a.requireContact() || b.requireContact()
                  ? (a.kImpact() >= b.kImpact() ? a : b) : a.withEnergy(a.kImpact() + b.kImpact()));
            }

            if (ImpactRuntimeConfig.LOG_PHASE4A) {
               LOGGER.info("[TI4A] applyDeferred: {} raw → {} merged, ENABLE_CREATE_INTERACTION=true", events.size(), merged.size());
            }

            try {
               for (ServerLevel level : server.getAllLevels()) {
                  String lk = level.dimension().location().toString();

                  for (DeferredContraptionDamageEvent event : merged.values()) {
                     if (lk.equals(event.levelKey())) {
                        tryDamageContraption(level, event.withEnergy(event.kImpact() * ImpactRuntimeConfig.GAMEPLAY_MODE.damageScale()));
                     }
                  }
               }
            } catch (Throwable var8) {
               LOGGER.warn("[TI4A] applyDeferredContraptionDamage failed: {}", var8.getMessage());
            }
         }
      }
   }

   private static void tryDamageContraption(ServerLevel level, DeferredContraptionDamageEvent event) {
      try {
         double wx = event.worldX();
         double wy = event.worldY();
         double wz = event.worldZ();
         if (!Double.isFinite(wx) || !Double.isFinite(wy) || !Double.isFinite(wz)) {
            return;
         }

         AABB searchBox = event.requireContact()
            ? new AABB(wx - 0.5, wy - 0.5, wz - 0.5, wx + 0.5, wy + 0.5, wz + 0.5)
            : new AABB(wx - 3.0, wy - 10.0, wz - 3.0, wx + 3.0, wy + 2.0, wz + 3.0);
         List<Entity> nearby = level.getEntities((Entity)null, searchBox, e -> {
            if (e instanceof KinematicContraption kc && kc.sable$isValid()) {
               return true;
            }

            return false;
         });
         if (ImpactRuntimeConfig.LOG_PHASE4A) {
            LOGGER.info(
               "[TI4A] AABB search at ({},{},{}) → {} KinematicContraption entities",
               new Object[]{String.format("%.1f", wx), String.format("%.1f", wy), String.format("%.1f", wz), nearby.size()}
            );
         }

         for (Entity entity : nearby) {
            if (event.requireContact() && !ContraptionContact.intersects((KinematicContraption) entity, event)) continue;
            if (isClassNamed(entity, "com.simibubi.create.content.trains.entity.CarriageContraptionEntity")) {
               tryDerailTrain(level, entity, event.kImpact(), ImpactRuntimeConfig.TRAIN_DERAIL_THRESHOLD_J);
               break;
            }

            if (isClassNamed(entity, "com.simibubi.create.content.contraptions.OrientedContraptionEntity")) {
               tryKillMinecartVehicle(level, entity, event.kImpact(), ImpactRuntimeConfig.MINECART_KILL_THRESHOLD_J);
               break;
            }

            BlockPos anchor = getContraptionAnchor(entity);
            if (anchor != null) {
               if (!level.hasChunkAt(anchor)) continue;
               BlockState anchorState = level.getBlockState(anchor);
               if (!anchorState.isAir()) {
                  double[][] contraptionBlocks = getContraptionBlocks(level, entity);
                  double localCX = event.worldX() - entity.getX();
                  double localCY = event.worldY() - entity.getY();
                  double localCZ = event.worldZ() - entity.getZ();
                  double minDistSq = Double.MAX_VALUE;
                  double structureStrength = 0.0;

                  for (double[] b : contraptionBlocks) {
                     double dx = b[0] - localCX;
                     double dy = b[1] - localCY;
                     double dz = b[2] - localCZ;
                     double dSq = dx * dx + dy * dy + dz * dz;
                     if (dSq < minDistSq) {
                        minDistSq = dSq;
                     }

                     structureStrength += b[3];
                  }

                  if (event.requireContact() || contraptionBlocks.length == 0 || minDistSq <= 9.0) {
                     float anchorHardness = anchorState.getDestroySpeed(level, anchor);
                     float anchorBlastResist = anchorState.getBlock().getExplosionResistance();
                     String anchorId = BuiltInRegistries.BLOCK.getKey(anchorState.getBlock()).toString();
                     double anchorBreakJ = BlockHardnessProfile.breakThresholdJ(anchorHardness, anchorBlastResist, anchorId);
                     double anchorThreshold = (structureStrength + anchorBreakJ) * ImpactRuntimeConfig.CONTRAPTION_ANCHOR_STRENGTH_MULTIPLIER;
                     if (!Double.isFinite(anchorThreshold)) {
                        if (ImpactRuntimeConfig.LOG_PHASE4A) {
                           LOGGER.info("[TI4A] anchor at {} is indestructible (hardness={}), skipping", anchor, anchorHardness);
                        }
                     } else {
                        if (ImpactRuntimeConfig.LOG_PHASE4A) {
                           LOGGER.info(
                              "[TI4A] localContact=({},{},{}) structStr={}J anchor={}J threshold={}J",
                              new Object[]{
                                 String.format("%.2f", localCX),
                                 String.format("%.2f", localCY),
                                 String.format("%.2f", localCZ),
                                 String.format("%.1f", structureStrength),
                                 String.format("%.1f", anchorBreakJ),
                                 String.format("%.1f", anchorThreshold)
                              }
                           );
                        }

                        String blockId = BuiltInRegistries.BLOCK.getKey(anchorState.getBlock()).toString();
                        BlockDamageAccumulator.AccKey anchorKey = new BlockDamageAccumulator.AccKey(
                           event.levelKey(), anchor.getX(), anchor.getY(), anchor.getZ(), blockId
                        );
                        double accumulated = ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION
                           ? ANCHOR_DAMAGE.merge(anchorKey, event.kImpact(), Double::sum) : event.kImpact();
                        double ratio = accumulated / anchorThreshold;
                        DamageState state = DamageState.of(ratio);
                        int progress = CrackOverlayTracker.tryUpdate(anchorKey, state, ratio, level.getGameTime());
                        if (progress >= 0) {
                           level.destroyBlockProgress(CrackOverlayTracker.fakeBreakerIdFor(anchorKey), anchor, progress);
                        }

                        if (ImpactRuntimeConfig.LOG_PHASE4A) {
                           LOGGER.info(
                              "[TI4A] anchor kImpact={} accumulated={}/{}J ratio={} state={} pos={}",
                              new Object[]{
                                 String.format("%.1f", event.kImpact()),
                                 String.format("%.1f", accumulated),
                                 String.format("%.1f", anchorThreshold),
                                 String.format("%.2f", ratio),
                                 state,
                                 anchor
                              }
                           );
                        }

                        if (ratio >= 1.0) {
                           level.destroyBlockProgress(CrackOverlayTracker.fakeBreakerIdFor(anchorKey), anchor, -1);
                           level.destroyBlock(anchor, false);
                           ANCHOR_DAMAGE.remove(anchorKey);
                           if (ImpactRuntimeConfig.LOG_PHASE4A) {
                              LOGGER.info(
                                 "[TI4A] anchor destroyed (accumulated={}J / threshold={}J) at {}",
                                 new Object[]{String.format("%.1f", accumulated), String.format("%.1f", anchorThreshold), anchor}
                              );
                           }
                        }
                     }
                  } else if (ImpactRuntimeConfig.LOG_PHASE4A) {
                     LOGGER.info("[TI4A] false contact: nearest block {:.2f} blocks away, skipping", Math.sqrt(minDistSq));
                  }
                  break;
               }
            }
         }
      } catch (Throwable var40) {
         LOGGER.warn("[TI4A] tryDamageContraption failed: {} {}", var40.getClass().getSimpleName(), var40.getMessage());
      }
   }

   private static void applyDeferredWorldContacts(MinecraftServer server) {
      List<DeferredWorldContactEvent> contacts = DeferredWorldContactQueue.drainAll();
      ImpactPerformance.contacts(contacts.size());
      if (ImpactRuntimeConfig.GAMEPLAY_MODE == GameplayMode.COMBAT) return;
      if (!contacts.isEmpty()) {
         Map<String, DeferredWorldContactEvent> merged = new LinkedHashMap<>();

         for (DeferredWorldContactEvent c : contacts) {
            int bx = (int)Math.floor(c.worldCpX());
            int by = (int)Math.floor(c.worldCpY() - 0.1);
            int bz = (int)Math.floor(c.worldCpZ());
            String key = c.levelKey() + ":" + BlockPos.asLong(bx, by, bz);
            DeferredWorldContactEvent prev = merged.get(key);
            if (prev == null) {
               merged.put(key, c);
            } else {
               merged.put(key, new DeferredWorldContactEvent(prev.levelKey(), prev.worldCpX(), prev.worldCpY(), prev.worldCpZ(), prev.kImpact() + c.kImpact()));
            }
         }

         for (DeferredWorldContactEvent cx : merged.values()) {
            int bx = (int)Math.floor(cx.worldCpX());
            int by = (int)Math.floor(cx.worldCpY() - 0.1);
            int bz = (int)Math.floor(cx.worldCpZ());

            for (ServerLevel level : server.getAllLevels()) {
               if (cx.levelKey().equals(level.dimension().location().toString())) {
                  BlockPos pos = new BlockPos(bx, by, bz);
                  if (level.hasChunkAt(pos)) {
                     BlockState state = level.getBlockState(pos);
                     if (!state.isAir()) {
                        String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                        MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(blockId);
                        double threshold = MaterialThresholdProfile.threshold(mc) * MaterialThresholdProfile.breakMultiplier(mc);
                        double worldMult = 1.0;

                        try {
                           worldMult = TrueImpactConfig.effectiveWorldBlockMultiplier();
                        } catch (Throwable var19) {
                        }

                        DeferredDamageQueue.enqueue(
                           new DeferredDamageEvent(
                              (long)server.getTickCount(),
                              cx.levelKey(),
                              blockId,
                              bx,
                              by,
                              bz,
                              mc,
                              cx.kImpact() * worldMult,
                              threshold,
                              VictimInfo.Source.CONTACT_POINT_SAMPLE,
                              VictimInfo.Confidence.APPROX
                           )
                        );
                     }
                  }
                  break;
               }
            }
         }
      }
   }

   private static void tryDerailTrain(ServerLevel level, Entity entity, double kImpact, double threshold) {
      try {
         if (ImpactRuntimeConfig.LOG_PHASE4A) {
            LOGGER.info("[TI4A-TRAIN] CarriageContraptionEntity hit kImpact={} threshold={}", String.format("%.1f", kImpact), threshold);
         }

         BlockPos foot = entity.blockPosition();
         boolean trackDestroyed = false;

         for (int dy = 0; dy >= -2; dy--) {
            BlockPos candidate = foot.offset(0, dy, 0);
            BlockState trackState = level.getBlockState(candidate);
            if (!trackState.isAir()) {
               try {
                  VoxelShape shape = trackState.getCollisionShape(level, candidate, CollisionContext.empty());
                  boolean isThinOrEmpty = shape.isEmpty() || shape.bounds().maxY < 0.5;
                  if (!isThinOrEmpty) {
                     break;
                  }

                  String trackId = BuiltInRegistries.BLOCK.getKey(trackState.getBlock()).toString();
                  String lk = level.dimension().location().toString();
                  float hardness = trackState.getDestroySpeed(level, candidate);
                  float blastRes = trackState.getBlock().getExplosionResistance();
                  double crackJ = BlockHardnessProfile.crackThresholdJ(hardness, blastRes, trackId);
                  double baseBreakJ = BlockHardnessProfile.breakThresholdJ(hardness, blastRes, trackId);
                  if (!Double.isFinite(baseBreakJ)) {
                     break;
                  }

                  double[] neighborCracks = sampleNeighborCrackThresholds(level, candidate);
                  double confinement = ConfinementFactor.compute(neighborCracks, crackJ);
                  double adjBreakJ = baseBreakJ * (1.0 + confinement);
                  MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(trackId);
                  DeferredDamageEvent fakeEv = new DeferredDamageEvent(
                     level.getGameTime(),
                     lk,
                     trackId,
                     candidate.getX(),
                     candidate.getY(),
                     candidate.getZ(),
                     mc,
                     kImpact,
                     adjBreakJ,
                     VictimInfo.Source.CONTACT_POINT_SAMPLE,
                     VictimInfo.Confidence.EXACT
                  );
                  BlockDamageAccumulator.accumulate(fakeEv);
                  BlockDamageAccumulator.Snapshot trackSnap = BlockDamageAccumulator.getSnapshot(
                     lk, candidate.getX(), candidate.getY(), candidate.getZ(), trackId
                  );
                  if (trackSnap == null) {
                     break;
                  }

                  BlockDamageAccumulator.AccKey trackKey = new BlockDamageAccumulator.AccKey(lk, candidate.getX(), candidate.getY(), candidate.getZ(), trackId);
                  int progress = CrackOverlayTracker.tryUpdate(trackKey, trackSnap.damageState(), trackSnap.ratio(), level.getGameTime());
                  if (progress >= 0) {
                     level.destroyBlockProgress(CrackOverlayTracker.fakeBreakerIdFor(trackKey), candidate, progress);
                  }

                  if (ImpactRuntimeConfig.LOG_PHASE4A) {
                     LOGGER.info(
                        "[TI4A-TRAIN] track={} pos={} kImpact={} accumulated={}J ratio={} state={}",
                        new Object[]{
                           trackId,
                           candidate,
                           String.format("%.1f", kImpact),
                           String.format("%.1f", trackSnap.accumulatedEffectiveDamageJ()),
                           String.format("%.3f", trackSnap.ratio()),
                           trackSnap.damageState()
                        }
                     );
                  }

                  if (!(kImpact >= threshold) && trackSnap.damageState() != DamageState.CRITICAL) {
                     break;
                  }

                  level.destroyBlockProgress(CrackOverlayTracker.fakeBreakerIdFor(trackKey), candidate, -1);
                  Block.dropResources(trackState, level, candidate, null, null, ItemStack.EMPTY);
                  level.destroyBlock(candidate, false);
                  BlockDamageAccumulator.removeEntry(trackKey);
                  trackDestroyed = true;
                  if (ImpactRuntimeConfig.LOG_PHASE4A) {
                     LOGGER.info("[TI4A-TRAIN] track DESTROYED at {}", candidate);
                  }
                  break;
               } catch (Throwable var31) {
               }
            }
         }

         if (kImpact < threshold) {
            return;
         }

         Field carriageField = findField(entity.getClass(), "carriage");
         if (carriageField == null) {
            LOGGER.warn("[TI4A-TRAIN] no 'carriage' field on {}", entity.getClass().getSimpleName());
            return;
         }

         carriageField.setAccessible(true);
         Object carriage = carriageField.get(entity);
         if (carriage == null) {
            LOGGER.warn("[TI4A-TRAIN] 'carriage' field is null");
            return;
         }

         Object derailTarget = carriage;
         Field derailedField = findField(carriage.getClass(), "derailed");
         if (derailedField == null || derailedField.getType() != boolean.class && derailedField.getType() != Boolean.class) {
            Field trainField = findField(carriage.getClass(), "train");
            if (trainField != null) {
               trainField.setAccessible(true);
               Object train = trainField.get(carriage);
               if (train != null) {
                  derailTarget = train;
                  derailedField = findField(train.getClass(), "derailed");
                  if (derailedField != null && derailedField.getType() != boolean.class && derailedField.getType() != Boolean.class) {
                     derailedField = null;
                  }
               }
            }
         }

         if (derailedField == null) {
            StringJoiner fields = new StringJoiner(", ");

            for (Class<?> c = derailTarget.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
               for (Field f : c.getDeclaredFields()) {
                  fields.add(f.getType().getSimpleName() + " " + f.getName());
               }
            }

            LOGGER.warn("[TI4A-TRAIN] no boolean 'derailed' on {} — fields: {}", derailTarget.getClass().getSimpleName(), fields);
            return;
         }

         derailedField.setAccessible(true);
         derailedField.set(derailTarget, true);
         if (ImpactRuntimeConfig.LOG_PHASE4A) {
            LOGGER.info("[TI4A-TRAIN] train derailed (field on {}) at {}", derailTarget.getClass().getSimpleName(), entity.position());
         }
      } catch (Throwable var32) {
         LOGGER.warn("[TI4A-TRAIN] tryDerailTrain failed: {} {}", var32.getClass().getSimpleName(), var32.getMessage());
      }
   }

   private static void tryKillMinecartVehicle(ServerLevel level, Entity entity, double kImpact, double threshold) {
      try {
         if (ImpactRuntimeConfig.LOG_PHASE4A) {
            LOGGER.info("[TI4A-CART] OrientedContraptionEntity hit kImpact={} threshold={}", String.format("%.1f", kImpact), threshold);
         }

         if (kImpact < threshold) {
            return;
         }

         Entity vehicle = entity.getVehicle();
         if (vehicle == null) {
            LOGGER.warn("[TI4A-CART] no vehicle on OrientedContraptionEntity at {}", entity.position());
            return;
         }

         vehicle.hurt(level.damageSources().generic(), Float.MAX_VALUE);
         if (ImpactRuntimeConfig.LOG_PHASE4A) {
            LOGGER.info("[TI4A-CART] vehicle {} destroyed at {}", vehicle.getClass().getSimpleName(), vehicle.position());
         }
      } catch (Throwable var7) {
         LOGGER.warn("[TI4A-CART] tryKillMinecartVehicle failed: {} {}", var7.getClass().getSimpleName(), var7.getMessage());
      }
   }

   private static boolean isClassNamed(Object obj, String targetClassName) {
      for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
         if (c.getName().equals(targetClassName)) {
            return true;
         }
      }

      return false;
   }

   private static BlockPos getContraptionAnchor(Entity entity) {
      try {
         for (String name : new String[]{"controllerPos", "anchor"}) {
            Field f = findField(entity.getClass(), name);
            if (f != null && f.getType() == BlockPos.class) {
               f.setAccessible(true);
               Object val = f.get(entity);
               if (val instanceof BlockPos) {
                  return (BlockPos)val;
               }
            }
         }

         LOGGER.warn("[TI4A] getContraptionAnchor: no anchor field found on {}", entity.getClass().getSimpleName());
         return null;
      } catch (Throwable var8) {
         LOGGER.warn("[TI4A] getContraptionAnchor failed: {} {}", var8.getClass().getSimpleName(), var8.getMessage());
         return null;
      }
   }

   private static Field findField(Class<?> clazz, String name) {
      while (clazz != null && clazz != Object.class) {
         try {
            return clazz.getDeclaredField(name);
         } catch (NoSuchFieldException var3) {
            clazz = clazz.getSuperclass();
         }
      }

      return null;
   }

   private static Method findMethod(Class<?> clazz, String name) {
      while (clazz != null && clazz != Object.class) {
         try {
            return clazz.getDeclaredMethod(name);
         } catch (NoSuchMethodException var3) {
            clazz = clazz.getSuperclass();
         }
      }

      return null;
   }

   private static double[][] getContraptionBlocks(ServerLevel level, Entity entity) {
      return CONTRAPTION_BLOCK_CACHE.computeIfAbsent(entity.getId(), id -> {
         try {
            Field contraptionField = findField(entity.getClass(), "contraption");
            if (contraptionField == null) {
               return new double[0][0];
            } else {
               contraptionField.setAccessible(true);
               Object contraption = contraptionField.get(entity);
               if (contraption == null) {
                  return new double[0][0];
               } else {
                  Map<?, ?> blocks = null;
                  Method getBlocks = findMethod(contraption.getClass(), "getBlocks");
                  if (getBlocks != null) {
                     getBlocks.setAccessible(true);
                     if (getBlocks.invoke(contraption) instanceof Map<?, ?> m) {
                        blocks = m;
                     }
                  }

                  if (blocks == null) {
                     Field bf = findField(contraption.getClass(), "blocks");
                     if (bf != null) {
                        bf.setAccessible(true);
                        if (bf.get(contraption) instanceof Map<?, ?> m) {
                           blocks = m;
                        }
                     }
                  }

                  if (blocks != null && !blocks.isEmpty()) {
                     double[][] rows = new double[blocks.size()][4];
                     int i = 0;

                     for (Entry<?, ?> entry : blocks.entrySet()) {
                        Object patt0$temp = entry.getKey();
                        if (patt0$temp instanceof BlockPos) {
                           BlockPos bp = (BlockPos)patt0$temp;
                           Field stateField = findField(entry.getValue().getClass(), "state");
                           if (stateField != null) {
                              stateField.setAccessible(true);
                              if (stateField.get(entry.getValue()) instanceof BlockState bs) {
                                 float hardness = bs.getDestroySpeed(level, BlockPos.ZERO);
                                 float blastResist = bs.getBlock().getExplosionResistance();
                                 String bsId = BuiltInRegistries.BLOCK.getKey(bs.getBlock()).toString();
                                 double breakJ = BlockHardnessProfile.breakThresholdJ(hardness, blastResist, bsId);
                                 rows[i][0] = (double)bp.getX();
                                 rows[i][1] = (double)bp.getY();
                                 rows[i][2] = (double)bp.getZ();
                                 rows[i][3] = Double.isFinite(breakJ) ? breakJ : 0.0;
                                 i++;
                              }
                           }
                        }
                     }

                     double[][] trimmed = Arrays.copyOf(rows, i);
                     if (ImpactRuntimeConfig.LOG_PHASE4A) {
                        LOGGER.info("[TI4A] block cache built: {} blocks for entity {}", i, id);
                     }

                     return trimmed;
                  } else {
                     return new double[0][0];
                  }
               }
            }
         } catch (Throwable var20) {
            LOGGER.warn("[TI4A] getContraptionBlocks failed: {} {}", var20.getClass().getSimpleName(), var20.getMessage());
            return new double[0][0];
         }
      });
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

   private static double applyImpactShear(ServerLevel level, ServerSubLevel sl, DeferredSublevelDamageEvent event) {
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
      List<SectionShear.Cell> cells = new ArrayList<>();
      for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
         var chunk = plot.getChunk(plot.toLocal(new net.minecraft.world.level.ChunkPos(pos)));
         if (chunk == null) continue;
         BlockState state = chunk.getBlockState(pos);
         if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) continue;
         BlockState material = DisguisedMaterialResolver.resolve(level, pos, state);
         double capacity = jointCapacity(level, pos, state, material);
         double mass = PhysicsBlockPropertyHelper.getMass(level, pos, state);
         cells.add(new SectionShear.Cell(pos.getX()-center.getX(), pos.getY()-center.getY(), pos.getZ()-center.getZ(), mass, capacity));
      }
      var scaled = new SectionShear.Load(hit.force() * TrueImpactConfig.effectivePhysicsStructureMultiplier(),
         hit.normal(), hit.low(), hit.high());
      SectionShear.Cut cut = SectionShear.select(cells, scaled, event.kImpact());
      if (ImpactRuntimeConfig.LOG_PHASE3A) {
         LOGGER.info("[TI-SHEAR] sl={} cells={} force={} low={} high={} cut={}", sl.getRuntimeId(), cells.size(),
            scaled.force(), java.util.Arrays.toString(hit.low()), java.util.Arrays.toString(hit.high()), cut);
      }
      if (cut == null) return 0;
      for (SectionShear.Cell cell : cut.cells()) {
         if (sl.isRemoved()) break;
         BlockState state = level.getBlockState(center.offset(cell.x(), cell.y(), cell.z()));
         if (!state.isAir()) applySublevelCellDamage(level, sl, plot, plot.getEmbeddedLevelAccessor(), event,
            cell.x(), cell.y(), cell.z(), state, cut.workJ() / cut.cells().size(), hit.normal());
      }
      return cut.workJ();
   }

   private static void tryBreakSublevelBlock(ServerLevel level, ServerSubLevel sl, DeferredSublevelDamageEvent event) {
      try {
         double shearWork = applyImpactShear(level, sl, event);
         if (sl.isRemoved()) return;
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

         ServerLevelPlot plot = sl.getPlot();
         EmbeddedPlotLevelAccessor accessor = plot.getEmbeddedLevelAccessor();
         int localX = Phase3ADamage.faceAwareRound(event.cpX());
         int localY = Phase3ADamage.faceAwareRound(event.cpY());
         int localZ = Phase3ADamage.faceAwareRound(event.cpZ());
         BlockState state = accessor.getBlockState(new BlockPos(localX, localY, localZ));
         BlockState contactState = state;
         double effectiveKImpact = event.kImpact() - shearWork;
         if (state.isAir()) {
            long ghostKey = (long)sl.getRuntimeId() << 36 ^ (long)(localX & 4095) << 24 ^ (long)(localY & 4095) << 12 ^ (long)(localZ & 4095);
            Long lastHandled = GHOST_CONTACT_LAST_HANDLED.get(ghostKey);
            if (lastHandled != null && event.serverTick() - lastHandled < 20L) {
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

                  double share = ImpactRuntimeConfig.STRUCTURE_VS_STRUCTURE_SPLIT_COEFFICIENT * otherBreakJ / (myBreakJ + otherBreakJ);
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

         if (event.otherRuntimeId() < 0 && ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_TERRAIN_YIELD) {
            TerrainVictim terrainVictim = findTerrainVictimAhead(level, event, 1);
            if (terrainVictim != null) {
               String strikerId = BuiltInRegistries.BLOCK.getKey(contactState.getBlock()).toString();
               MaterialThresholdProfile.MaterialClass strikerClass = MaterialThresholdProfile.classify(strikerId);
               double terrainShare = StrikerTerrainProtection.computeShare(
                  strikerClass,
                  terrainVictim.matClass(),
                  ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE,
                  ImpactRuntimeConfig.STRUCTURE_VS_TERRAIN_SPLIT_COEFFICIENT
               );
               effectiveKImpact *= terrainShare;
               if (ImpactRuntimeConfig.LOG_PHASE3A) {
                  LOGGER.info(
                     "[TI3A-TS] terrain split: striker={} victim={} share={} eff={} sl={}",
                     new Object[]{
                        strikerClass,
                        terrainVictim.matClass(),
                        String.format("%.2f", terrainShare),
                        String.format("%.1f", effectiveKImpact),
                        sl.getRuntimeId()
                     }
                  );
               }
            }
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
               level, sl, plot, accessor, event, cells[c][0], cells[c][1], cells[c][2], cellStates[c], effectiveKImpact * (cellWeights[c] / totalW), null
            );
         }

         boolean terrainYieldable = isTerrainYieldableInFront(level, event, contactStrikerBreakJ);
         if (ImpactRuntimeConfig.ENABLE_PENETRATION && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING
            && ImpactRuntimeConfig.GAMEPLAY_MODE.allowsWorldDamage() && ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS
            && Double.isFinite(event.visX())
            && terrainYieldable
            && effectiveKImpact >= ImpactRuntimeConfig.PENETRATION_TRIGGER_J
            && event.massKpg() > 0.0
            && effectiveKImpact >= 0.5 * event.massKpg() * ImpactRuntimeConfig.PENETRATION_MIN_SPEED_MS * ImpactRuntimeConfig.PENETRATION_MIN_SPEED_MS
            && Double.isFinite(event.impactDirX())
            && Double.isFinite(event.impactDirY())
            && Double.isFinite(event.impactDirZ())) {
            double penBudget = Math.min(effectiveKImpact, ImpactRuntimeConfig.PENETRATION_BUDGET_CAP_J);
            absorbedJ += crushPenetrationFootprint(
               level,
               sl,
               plot,
               accessor,
               event,
               localX,
               localY,
               localZ,
               contactStrikerBreakJ,
               penBudget / ImpactRuntimeConfig.PENETRATION_LOSS_FACTOR - absorbedJ
            );
            double eRem = penBudget - absorbedJ * ImpactRuntimeConfig.PENETRATION_LOSS_FACTOR;
            if (eRem > 50.0) {
               double vTarget = Math.min(Math.sqrt(2.0 * eRem / event.massKpg()), ImpactRuntimeConfig.PENETRATION_MAX_SPEED_MS);

               try {
                  RigidBodyHandle handle = RigidBodyHandle.of(sl);
                  if (handle != null && handle.isValid()) {
                     Vector3d cur = handle.getLinearVelocity(new Vector3d());
                     Vector3d delta = new Vector3d(
                        event.impactDirX() * vTarget - cur.x, event.impactDirY() * vTarget - cur.y, event.impactDirZ() * vTarget - cur.z
                     );
                     handle.addLinearAndAngularVelocity(delta, new Vector3d());
                     if (ImpactRuntimeConfig.LOG_PHASE3A) {
                        LOGGER.info(
                           "[TI3C] penetrate: sl={} eIn={} absorbed={} eRem={} vInject={} dir=({},{},{})",
                           new Object[]{
                              sl.getRuntimeId(),
                              String.format("%.1f", effectiveKImpact),
                              String.format("%.1f", absorbedJ),
                              String.format("%.1f", eRem),
                              String.format("%.2f", vTarget),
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

   private static double crushPenetrationFootprint(
      ServerLevel level,
      ServerSubLevel sl,
      ServerLevelPlot plot,
      EmbeddedPlotLevelAccessor accessor,
      DeferredSublevelDamageEvent event,
      int cx,
      int cy,
      int cz,
      double contactStrikerBreakJ,
      double budgetJ
   ) {
      int radius = ImpactRuntimeConfig.PENETRATION_FOOTPRINT_RADIUS;
      if (radius <= 0 || budgetJ <= 0.0) {
         return 0.0;
      } else if (Double.isFinite(event.gridDirX()) && Double.isFinite(event.visX())) {
         double align = event.gridDirX() * event.impactDirX() + event.gridDirY() * event.impactDirY() + event.gridDirZ() * event.impactDirZ();
         if (align < 0.9) {
            return 0.0;
         } else {
            double ax = Math.abs(event.gridDirX());
            double ay = Math.abs(event.gridDirY());
            double az = Math.abs(event.gridDirZ());
            int f1x = 0;
            int f1y = 0;
            int f1z = 0;
            int f2x = 0;
            int f2y = 0;
            int f2z = 0;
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

            BlockPos plotCenter = plot.getCenterBlock();
            int wbx = (int)Math.floor(event.visX());
            int wby = (int)Math.floor(event.visY() - 0.1);
            int wbz = (int)Math.floor(event.visZ());
            ItemStack dropTool = resolveDropTool(event.kImpact());
            double wax = Math.abs(event.impactDirX());
            double way = Math.abs(event.impactDirY());
            double waz = Math.abs(event.impactDirZ());
            int dwx = 0;
            int dwy = 0;
            int dwz = 0;
            if (way >= wax && way >= waz) {
               dwy = event.impactDirY() > 0.0 ? 1 : -1;
            } else if (wax >= waz) {
               dwx = event.impactDirX() > 0.0 ? 1 : -1;
            } else {
               dwz = event.impactDirZ() > 0.0 ? 1 : -1;
            }

            int undisturbedSurfaceY = sampleUndisturbedSurfaceY(level, wbx, wbz, dwy != 0);
            double ownCharged = 0.0;
            double worldCharged = 0.0;
            int processed = 0;
            int ownBroken = 0;
            int worldBroken = 0;

            label189:
            for (int r = 0; r <= radius; r++) {
               for (int u = -r; u <= r; u++) {
                  for (int v = -r; v <= r; v++) {
                     if (Math.max(Math.abs(u), Math.abs(v)) == r) {
                        if (ownCharged >= budgetJ && worldCharged >= budgetJ || ++processed > 512) {
                           break label189;
                        }

                        int gx = cx + u * f1x + v * f2x;
                        int gy = cy + u * f1y + v * f2y;
                        int gz = cz + u * f1z + v * f2z;
                        double columnStrikerBreakJ = contactStrikerBreakJ;
                        BlockPos localPos = new BlockPos(gx, gy, gz);

                        BlockState os;
                        try {
                           os = accessor.getBlockState(localPos);
                        } catch (Throwable var83) {
                           os = null;
                        }

                        if (r >= 2 && os != null && !os.isAir()) {
                           BlockPos hostPos = plotCenter.offset(localPos);
                           BlockState ownMaterial = DisguisedMaterialResolver.resolve(level, hostPos, os);
                           float oh = ownMaterial.getDestroySpeed(level, hostPos);
                           float ob = ownMaterial.getBlock().getExplosionResistance();
                           String ownId = BuiltInRegistries.BLOCK.getKey(ownMaterial.getBlock()).toString();
                           double ownBreakJ = BlockHardnessProfile.breakThresholdJ(oh, ob, ownId);
                           columnStrikerBreakJ = ownBreakJ;
                           if (ownBreakJ < 1.0E9 && ownCharged < budgetJ) {
                              BlockPos absPos = new BlockPos(plotCenter.getX() + gx, plotCenter.getY() + gy, plotCenter.getZ() + gz);
                              BlockEntity be = dropTool != null && os.hasBlockEntity() ? accessor.getBlockEntity(localPos) : null;

                              boolean broke = false;

                              try {
                                 broke = accessor.destroyBlock(localPos, false, null, 512);
                              } catch (Throwable var82) {
                              }

                              if (broke) {
                                 if (dropTool != null) Block.dropResources(os, level, absPos, be, null, dropTool);
                                 ownCharged += ownBreakJ;
                                 ownBroken++;
                                 if (TRACK_TEST_BREAKS) PHASE3A_BROKEN_SUBLEVELS.add(sl);
                                 SublevelDamageAccumulator.resetChangedCover(level.dimension().location().toString(),
                                    sl.getRuntimeId(), gx, gy, gz, null, breaker -> level.destroyBlockProgress(breaker, absPos, -1));
                              }
                           }
                        }

                        boolean columnLoaded = r == 0 || os != null && !os.isAir();
                        if (columnLoaded && !(worldCharged >= budgetJ)) {
                           for (int step = 0; step <= 32 && worldCharged < budgetJ; step++) {
                              BlockPos wp = new BlockPos(
                                 wbx + u * f1x + v * f2x + step * dwx, wby + u * f1y + v * f2y + step * dwy, wbz + u * f1z + v * f2z + step * dwz
                              );
                              if (!level.hasChunkAt(wp)) {
                                 break;
                              }

                              BlockState ws = level.getBlockState(wp);
                              if (!ws.isAir()) {
                                 BlockState worldMaterial = DisguisedMaterialResolver.resolve(level, wp, ws);
                                 float wh = worldMaterial.getDestroySpeed(level, wp);
                                 float wb = worldMaterial.getBlock().getExplosionResistance();
                                 String wId = BuiltInRegistries.BLOCK.getKey(worldMaterial.getBlock()).toString();
                                 double victimBreakJ = BlockHardnessProfile.breakThresholdJ(wh, wb, wId);
                                 if (wh < 0 || !Double.isFinite(victimBreakJ) || victimBreakJ == Double.MAX_VALUE) {
                                    break;
                                 }

                                 double victimCrackJ = BlockHardnessProfile.crackThresholdJ(wh, wb, wId);
                                 double[] nCracks = sampleNeighborCrackThresholds(level, wp, 1);
                                 double conf = ConfinementFactor.compute(nCracks, victimCrackJ, event.impactDirX(), event.impactDirY(), event.impactDirZ());
                                 double overburdenDepth = (double)(undisturbedSurfaceY - wp.getY());
                                 MaterialThresholdProfile.MaterialClass victimClass = MaterialThresholdProfile.classify(wId);
                                 double victimDensity = MaterialPropertiesProfile.of(wh, wb, victimClass).densityKgM3();
                                 double overburdenJ = ConfinementFactor.overburdenEnergyJ(overburdenDepth, victimDensity);
                                 double effectiveBreakJ = victimBreakJ * (1.0 + conf) + overburdenJ;
                                 if (!(effectiveBreakJ <= columnStrikerBreakJ * ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE)) {
                                    break;
                                 }

                                 BlockEntity be = dropTool != null && ws.hasBlockEntity() ? level.getBlockEntity(wp) : null;
                                 if (!level.destroyBlock(wp, false)) break;
                                 if (dropTool != null) Block.dropResources(ws, level, wp, be, null, dropTool);

                                 worldCharged += effectiveBreakJ;
                                 worldBroken++;
                              }
                           }
                        }
                     }
                  }
               }
            }

            if (ImpactRuntimeConfig.LOG_PHASE3A && (ownBroken > 0 || worldBroken > 0)) {
               LOGGER.info(
                  "[TI3C] footprint: sl={} radius={} ownBroken={} worldBroken={} ownCharged={} worldCharged={} budget={}",
                  new Object[]{
                     sl.getRuntimeId(),
                     radius,
                     ownBroken,
                     worldBroken,
                     String.format("%.1f", ownCharged),
                     String.format("%.1f", worldCharged),
                     String.format("%.1f", budgetJ)
                  }
               );
            }

            return ownCharged + worldCharged;
         }
      } else {
         return 0.0;
      }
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
      double[] shearNormal
   ) {
      boolean shear = shearNormal != null;
      BlockPos target = plot.getCenterBlock().offset(localX, localY, localZ);
      // Earlier cells in the footprint may already have fractured this one.
      if (sl.isRemoved() || level.getBlockState(target) != state || state.getDestroySpeed(level, target) < 0) return 0.0;
      BlockState material = DisguisedMaterialResolver.resolve(level, target, state);
      String blockId = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
      MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(blockId);
      float hardness = material.getDestroySpeed(level, target);
      if (hardness < 0) return 0.0;
      float blastResist = material.getBlock().getExplosionResistance();
      double victimCrackJ = BlockHardnessProfile.crackThresholdJ(hardness, blastResist, blockId);
      double baseBreakJ = shear ? jointCapacity(level, target, state, material)
         : BlockHardnessProfile.breakThresholdJ(hardness, blastResist, blockId);
      String identity = state == material ? blockId : BuiltInRegistries.BLOCK.getKey(state.getBlock()) + "|" + blockId;
      if (state.hasBlockEntity()) {
         SublevelDamageAccumulator.resetChangedCover(event.levelKey(), sl.getRuntimeId(), localX, localY, localZ, identity,
            breaker -> level.destroyBlockProgress(breaker, target, -1));
      }
      if (!shear) recordStrikerFace(event.levelKey(), event.visX(), event.visY(), event.visZ(), baseBreakJ);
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
         double[] neighborCracks = sampleNeighborCrackThresholds(level, target, confinementRadius);
         double confinement = shear
            ? ConfinementFactor.compute(neighborCracks, victimCrackJ, shearNormal[0], shearNormal[1], shearNormal[2])
            : ConfinementFactor.compute(neighborCracks, victimCrackJ, event.gridDirX(), event.gridDirY(), event.gridDirZ());
         double adjustedBreakJ = baseBreakJ * (1.0 + confinement);
         SublevelDamageAccumulator.AccKey accKey = new SublevelDamageAccumulator.AccKey(event.levelKey(), sl.getRuntimeId(), localX, localY, localZ, mc);
         SublevelDamageAccumulator.Snapshot snap = SublevelDamageAccumulator.accumulate(
            event.levelKey(), sl.getRuntimeId(), localX, localY, localZ, mc, cellK, adjustedBreakJ, event.serverTick(), identity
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

         return finishCellDamage(level, sl, plot, accessor, state, cellK, snap, shear ? null : event) ? adjustedBreakJ : 0;
      }
   }

   /** Static loads and section shear may sever one joint, without a second impact wave. */
   public static boolean finishCellDamage(ServerLevel level, ServerSubLevel sl, ServerLevelPlot plot,
         EmbeddedPlotLevelAccessor accessor, BlockState state, double cellK, SublevelDamageAccumulator.Snapshot snap,
         DeferredSublevelDamageEvent event) {
      var accKey = snap.key();
      int localX = accKey.localX(), localY = accKey.localY(), localZ = accKey.localZ();
      BlockPos center = plot.getCenterBlock();
      BlockPos absPos = new BlockPos(center.getX() + localX, center.getY() + localY, center.getZ() + localZ);
      int fakeBreakerId = SublevelDamageAccumulator.fakeBreakerIdFor(accKey);
      if (snap.damageState() == DamageState.CRITICAL && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING) {
         BlockPos localBlockPos = new BlockPos(localX, localY, localZ);
         ItemStack dropTool = resolveDropTool(cellK);
         BlockEntity be = dropTool != null && state.hasBlockEntity() ? accessor.getBlockEntity(localBlockPos) : null;
         boolean broke = accessor.destroyBlock(localBlockPos, false, null, 512);
         if (broke && dropTool != null) Block.dropResources(state, level, absPos, be, null, dropTool);
         if (ImpactRuntimeConfig.LOG_PHASE3A) {
            LOGGER.info("[TI3A-D] destroyBlock local=({},{},{}) result={}", new Object[]{localX, localY, localZ, broke});
         }

         if (broke) {
            if (TRACK_TEST_BREAKS) PHASE3A_BROKEN_SUBLEVELS.add(sl);
            level.destroyBlockProgress(fakeBreakerId, absPos, -1);
            SublevelDamageAccumulator.removeEntry(accKey);
            if (event != null && ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE) {
               // Contact filtering uses voxel-centred indices. Stress propagation expects
               // block-space coordinates where the centre of cell 0 is at 0.5.
               double offset = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED ? 0.5 : 0;
               SubLevelFractureHelper.execute(sl, accessor, level, center, localX, localY, localZ, cellK,
                  event.cpX() + offset, event.cpY() + offset, event.cpZ() + offset);
            }

            return true;
         }
      } else if (ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION) {
         int progress = CrackOverlayTracker.ratioToProgress(snap.damageState(), snap.ratio());
         progress = SublevelDamageAccumulator.monotonicProgress(accKey, progress);
         if (progress >= 0) {
            level.destroyBlockProgress(fakeBreakerId, absPos, progress);
         }
      }

      return false;
   }

   private static double resolveOtherFaceBreakJ(ServerLevel level, DeferredSublevelDamageEvent event) {
      try {
         if (Double.isNaN(event.otherCpX())) {
            return Double.NaN;
         }

         ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
         if (container == null) {
            return Double.NaN;
         }

         for (ServerSubLevel osl : container.getAllSubLevels()) {
            if (osl.getRuntimeId() == event.otherRuntimeId()) {
               if (osl.isRemoved()) {
                  return Double.NaN;
               }

               EmbeddedPlotLevelAccessor oAcc = osl.getPlot().getEmbeddedLevelAccessor();
               int ox = Phase3ADamage.faceAwareRound(event.otherCpX());
               int oy = Phase3ADamage.faceAwareRound(event.otherCpY());
               int oz = Phase3ADamage.faceAwareRound(event.otherCpZ());
               BlockState os = oAcc.getBlockState(new BlockPos(ox, oy, oz));
               if (os != null && !os.isAir()) {
                  BlockPos otherPos = osl.getPlot().getCenterBlock().offset(ox, oy, oz);
                  os = DisguisedMaterialResolver.resolve(level, otherPos, os);
                  float oh = os.getDestroySpeed(level, otherPos);
                  float ob = os.getBlock().getExplosionResistance();
                  String oId = BuiltInRegistries.BLOCK.getKey(os.getBlock()).toString();
                  return BlockHardnessProfile.breakThresholdJ(oh, ob, oId);
               }

               return Double.NaN;
            }
         }
      } catch (Throwable var13) {
      }

      return Double.NaN;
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

   private static TerrainVictim findTerrainVictimAhead(ServerLevel level, DeferredSublevelDamageEvent event, int maxSteps) {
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

      for (int step = 0; step <= maxSteps; step++) {
         BlockPos wp = new BlockPos(
            (int)Math.floor(vx + (double)step * dx), (int)Math.floor(vy + (double)step * dy), (int)Math.floor(vz + (double)step * dz)
         );
         if (!level.hasChunkAt(wp)) {
            return null;
         }

         BlockState ws = level.getBlockState(wp);
         if (!ws.isAir()) {
            BlockState worldMaterial = DisguisedMaterialResolver.resolve(level, wp, ws);
            float wh = worldMaterial.getDestroySpeed(level, wp);
            float wb = worldMaterial.getBlock().getExplosionResistance();
            String wId = BuiltInRegistries.BLOCK.getKey(worldMaterial.getBlock()).toString();
            double victimBreakJ = BlockHardnessProfile.breakThresholdJ(wh, wb, wId);
            if (!Double.isFinite(victimBreakJ)) {
               return null;
            }

            double victimCrackJ = BlockHardnessProfile.crackThresholdJ(wh, wb, wId);
            return new TerrainVictim(wp, ws, wh, wb, victimBreakJ, victimCrackJ, MaterialThresholdProfile.classify(wId));
         }
      }

      return null;
   }

   private static boolean isTerrainYieldableInFront(ServerLevel level, DeferredSublevelDamageEvent event, double strikerBreakJ) {
      TerrainVictim victim = findTerrainVictimAhead(level, event, 4);
      if (victim == null) {
         return false;
      }

      double[] nCracks = sampleNeighborCrackThresholds(level, victim.pos(), 1);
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
         TrueImpactConfig.DropMode mode = (TrueImpactConfig.DropMode)TrueImpactConfig.DROP_MODE.get();

         ItemStack tool = switch (mode) {
            case DISABLED -> null;
            case ALL -> new ItemStack(Items.NETHERITE_PICKAXE);
            case BY_FORCE -> kImpact <= TrueImpactConfig.NETHERITE_PICKAXE_MAX_J.get()
            ? new ItemStack(Items.NETHERITE_PICKAXE)
            : (
               kImpact <= TrueImpactConfig.DIAMOND_PICKAXE_MAX_J.get()
                  ? new ItemStack(Items.DIAMOND_PICKAXE)
                  : (
                     kImpact <= TrueImpactConfig.IRON_PICKAXE_MAX_J.get()
                        ? new ItemStack(Items.IRON_PICKAXE)
                        : (
                           kImpact <= TrueImpactConfig.STONE_PICKAXE_MAX_J.get()
                              ? new ItemStack(Items.STONE_PICKAXE)
                              : (kImpact <= TrueImpactConfig.WOODEN_PICKAXE_MAX_J.get() ? new ItemStack(Items.WOODEN_PICKAXE) : null)
                        )
                  )
            );
         };
         if (tool == null) {
            return null;
         } else {
            double dropChance = (Double)TrueImpactConfig.DROP_CHANCE.get();
            return dropChance < 1.0 && ThreadLocalRandom.current().nextDouble() >= dropChance ? null : tool;
         }
      } catch (Throwable var6) {
         return new ItemStack(Items.NETHERITE_PICKAXE);
      }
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

   private static void applyCrackOverlay(ServerLevel level, BlockDamageAccumulator.AccKey key, int progress) {
      BlockPos pos = new BlockPos(key.posX(), key.posY(), key.posZ());
      if (level.hasChunkAt(pos)) {
         level.destroyBlockProgress(CrackOverlayTracker.fakeBreakerIdFor(key), pos, progress);
      }
   }

   private static void emitPracticeFeedback(ServerLevel level, ServerSubLevel sl, DeferredSublevelDamageEvent event) {
      if (!ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK || !Double.isFinite(event.visX())
         || !Double.isFinite(event.visY()) || !Double.isFinite(event.visZ())) return;
      // The block lives in plot space. Only the visible contact belongs in the particle packet.
      BlockPos local = new BlockPos(Phase3ADamage.faceAwareRound(event.cpX()),
         Phase3ADamage.faceAwareRound(event.cpY()), Phase3ADamage.faceAwareRound(event.cpZ()));
      BlockState state = sl.getPlot().getEmbeddedLevelAccessor().getBlockState(local);
      BlockPos visible = BlockPos.containing(event.visX(), event.visY(), event.visZ());
      if (!state.isAir() && DamageFeedbackTracker.shouldEmit(event.levelKey(), visible.getX(), visible.getY(), visible.getZ(),
         DamageState.CRITICAL, level.getServer().getTickCount())) {
         level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
            event.visX(), event.visY(), event.visZ(), 5, 0.2, 0.2, 0.2, 0.0);
      }
   }

   private static void emitDamageFeedback(ServerLevel level, int x, int y, int z, DamageState state) {
      BlockPos pos = new BlockPos(x, y, z);
      if (level.hasChunkAt(pos)) {
         BlockState blockState = level.getBlockState(pos);
         int count = state == DamageState.CRITICAL ? 5 : 2;
         level.sendParticles(
            new BlockParticleOption(ParticleTypes.BLOCK, blockState), (double)x + 0.5, (double)y + 0.5, (double)z + 0.5, count, 0.25, 0.25, 0.25, 0.0
         );
      }
   }

   private static double[] sampleNeighborCrackThresholds(ServerLevel level, BlockPos center, int radius) {
      int[][] dirs = new int[][]{{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {1, 0, 0}, {-1, 0, 0}};
      double[] cracks = new double[6];

      for (int i = 0; i < 6; i++) {
         double sum = 0.0;

         for (int d = 1; d <= radius; d++) {
            BlockPos n = center.offset(dirs[i][0] * d, dirs[i][1] * d, dirs[i][2] * d);
            if (!level.hasChunkAt(n)) {
               break;
            }

            BlockState state = level.getBlockState(n);
            if (state.isAir()) {
               break;
            }

            state = DisguisedMaterialResolver.resolve(level, n, state);
            float h = state.getDestroySpeed(level, n);
            float br = state.getBlock().getExplosionResistance();
            String nId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            sum += BlockHardnessProfile.crackThresholdJ(h, br, nId);
         }

         cracks[i] = sum;
      }

      return cracks;
   }

   private static double[] sampleNeighborCrackThresholds(ServerLevel level, BlockPos center) {
      return sampleNeighborCrackThresholds(level, center, 1);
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
