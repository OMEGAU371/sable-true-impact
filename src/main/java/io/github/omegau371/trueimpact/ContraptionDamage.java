package io.github.omegau371.trueimpact;

import io.github.omegau371.trueimpact.storage.GlueStore;
import io.github.omegau371.trueimpact.glue.GlueRule;

import dev.ryanhcode.sable.api.sublevel.KinematicContraption;
import io.github.omegau371.trueimpact.diagnostic.ImpactPerformance;
import io.github.omegau371.trueimpact.damage.BlockDamageAccumulator;
import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.ConfinementFactor;
import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.DamageState;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredDamageEvent;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.VictimInfo;
import io.github.omegau371.trueimpact.sable.ContraptionContact;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import static io.github.omegau371.trueimpact.TrueImpactMod.LOGGER;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The Create bridge is loaded only when Sable is present. Do not link against optional Create classes. */
final class ContraptionDamage {
   private static final Map<BlockDamageAccumulator.AccKey, Double> ANCHOR_DAMAGE = new HashMap<>();

   private ContraptionDamage() {}

   static void clear() {
      ANCHOR_DAMAGE.clear();
   }

   private record Strike(String level, int body) {}

   static void apply(MinecraftServer server) {
      var events = DeferredContraptionDamageQueue.drainAll();
      ImpactPerformance.contraption(events.size());
      var mode = ImpactRuntimeConfig.GAMEPLAY_MODE;
      if (events.isEmpty() || !mode.allowsWorldDamage() || !ImpactRuntimeConfig.ENABLE_CREATE_INTERACTION
            || !ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS || !ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING) return;

      var merged = new LinkedHashMap<Strike, DeferredContraptionDamageEvent>();
      for (var hit : events) {
         merged.merge(new Strike(hit.levelKey(), hit.sublevelRuntimeId()), hit, ContraptionDamage::merge);
      }
      if (ImpactRuntimeConfig.LOG_PHASE4A) {
         LOGGER.info("[TI4A] applyDeferred: {} raw → {} merged", events.size(), merged.size());
      }
      // Never keep an assembly across ticks. Blocks, strength settings and entity IDs can all change.
      var assemblies = new IdentityHashMap<Entity, Assembly>();
      for (ServerLevel level : server.getAllLevels()) {
         String dimension = level.dimension().location().toString();
         for (var hit : merged.values()) {
            if (dimension.equals(hit.levelKey())) {
               tryDamageContraption(level, hit.withEnergy(hit.kImpact() * mode.damageScale()), assemblies);
            }
         }
      }
   }

   private static DeferredContraptionDamageEvent merge(DeferredContraptionDamageEvent a, DeferredContraptionDamageEvent b) {
      // Native and callback records can describe the same strike. Only legacy samples add.
      if (a.requireContact() || b.requireContact()) return a.kImpact() >= b.kImpact() ? a : b;
      return a.withEnergy(a.kImpact() + b.kImpact());
   }

   private static void tryDamageContraption(ServerLevel level, DeferredContraptionDamageEvent event,
                                             Map<Entity, Assembly> assemblies) {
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
         List<Entity> nearby = level.getEntities((Entity)null, searchBox,
            e -> e instanceof KinematicContraption moving && moving.sable$isValid());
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
            if (anchor == null || !level.hasChunkAt(anchor) || GlueStore.protectedAt(level, anchor, GlueRule.DIRECT, event.kImpact())) continue;
            BlockState state = level.getBlockState(anchor);
            if (state.isAir()) continue;
            var assembly = assemblies.computeIfAbsent(entity, e -> readAssembly(level, e));
            if (event.requireContact() || assembly.near(wx - entity.getX(), wy - entity.getY(), wz - entity.getZ())) {
               damageAnchor(level, anchor, state, event, assembly.strength());
            } else if (ImpactRuntimeConfig.LOG_PHASE4A) {
               LOGGER.info("[TI4A] no contraption block within three blocks of contact, skipping");
            }
            break;
         }
      } catch (Exception | LinkageError var40) {
         LOGGER.warn("[TI4A] tryDamageContraption failed: {} {}", var40.getClass().getSimpleName(), var40.getMessage());
      }
   }

   private static void damageAnchor(ServerLevel level, BlockPos anchor, BlockState anchorState,
                                    DeferredContraptionDamageEvent event, double strength) {
      double threshold = ImpactMaterials.breakEnergy(level, anchor, anchorState);
      double anchorThreshold = (strength + threshold) * ImpactRuntimeConfig.CONTRAPTION_ANCHOR_STRENGTH_MULTIPLIER;
      if (!Double.isFinite(anchorThreshold)) return;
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

   private static void tryDerailTrain(ServerLevel level, Entity entity, double kImpact, double threshold) {
      try {
         if (ImpactRuntimeConfig.LOG_PHASE4A) {
            LOGGER.info("[TI4A-TRAIN] CarriageContraptionEntity hit kImpact={} threshold={}", String.format("%.1f", kImpact), threshold);
         }

         BlockPos foot = entity.blockPosition();

         for (int dy = 0; dy >= -2; dy--) {
            BlockPos candidate = foot.offset(0, dy, 0);
            if (GlueStore.protectedAt(level, candidate, GlueRule.DIRECT, kImpact)) break;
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

                  double[] neighborCracks = ImpactMaterials.neighborCracks(level, candidate, 1);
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
                  CrackOverlayTracker.tryUpdate(trackKey, trackSnap.damageState(), trackSnap.ratio(), level.getGameTime());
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

                  Block.dropResources(trackState, level, candidate, null, null, ItemStack.EMPTY);
                  level.destroyBlock(candidate, false);
                  BlockDamageAccumulator.removeEntry(trackKey);
                  if (ImpactRuntimeConfig.LOG_PHASE4A) {
                     LOGGER.info("[TI4A-TRAIN] track DESTROYED at {}", candidate);
                  }
                  break;
               } catch (RuntimeException | LinkageError unavailable) {
                  LOGGER.debug("[TI4A-TRAIN] Cannot resolve track at {}", candidate, unavailable);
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
      } catch (Exception | LinkageError var32) {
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
      } catch (Exception | LinkageError var7) {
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
      } catch (Exception | LinkageError var8) {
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

   // Cache immutable access metadata by class, not block instances or arbitrary entity IDs.
   private static final ClassValue<Optional<Field>> STATE_FIELD = new ClassValue<>() {
      @Override protected Optional<Field> computeValue(Class<?> type) {
         Field field = findField(type, "state");
         return field != null && field.trySetAccessible() ? Optional.of(field) : Optional.empty();
      }
   };

   private record Assembly(List<BlockPos> positions, double strength) {
      static final Assembly EMPTY = new Assembly(List.of(), 0);

      boolean near(double x, double y, double z) {
         // Legacy detection tests local block origins, not centres. Preserve its three-block reach.
         for (BlockPos pos : positions) {
            double dx = pos.getX() - x, dy = pos.getY() - y, dz = pos.getZ() - z;
            if (dx * dx + dy * dy + dz * dz <= 9) return true;
         }
         return positions.isEmpty();
      }
   }

   private static Assembly readAssembly(ServerLevel level, Entity entity) {
      try {
         Field field = findField(entity.getClass(), "contraption");
         if (field == null || !field.trySetAccessible()) return Assembly.EMPTY;
         Object contraption = field.get(entity);
         if (contraption == null) return Assembly.EMPTY;
         Map<?, ?> blocks = blocksOf(contraption);
         if (blocks.isEmpty()) return Assembly.EMPTY;

         var positions = new ArrayList<BlockPos>(blocks.size());
         double strength = 0;
         for (var entry : blocks.entrySet()) {
            if (!(entry.getKey() instanceof BlockPos pos) || entry.getValue() == null) continue;
            var info = entry.getValue();
            var stateField = STATE_FIELD.get(info.getClass());
            if (stateField.isEmpty() || !(stateField.get().get(info) instanceof BlockState state)) continue;
            double value = ImpactMaterials.breakEnergy(level, BlockPos.ZERO, state);
            if (Double.isFinite(value)) strength += value;
            positions.add(pos.immutable());
         }
         return new Assembly(positions, strength);
      } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
         LOGGER.debug("[TI4A] Cannot inspect contraption {}", entity.getId(), unavailable);
         return Assembly.EMPTY;
      }
   }

   private static Map<?, ?> blocksOf(Object contraption) throws ReflectiveOperationException {
      for (Class<?> type = contraption.getClass(); type != null; type = type.getSuperclass()) {
         try {
            Method method = type.getDeclaredMethod("getBlocks");
            if (method.trySetAccessible() && method.invoke(contraption) instanceof Map<?, ?> map) return map;
            break;
         } catch (NoSuchMethodException inherited) {
            // Older implementations may expose just the backing field.
         }
      }
      Field field = findField(contraption.getClass(), "blocks");
      return field != null && field.trySetAccessible() && field.get(contraption) instanceof Map<?, ?> map
         ? map : Map.of();
   }
}
