package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback.CollisionResult;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.diagnostic.ExperimentLog;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import java.lang.ref.WeakReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.apache.logging.log4j.LogManager;
import org.joml.Vector3d;

/** Observes a voxel contact while retaining Sable's own collision response. */
public final class VoxelContactCallback implements BlockSubLevelCollisionCallback {
   private static final byte FULL = 1, THIN = 2, OTHER = 3;
   private final BlockSubLevelCollisionCallback delegate;
   private final BlockState state;
   // Do not retain a level through a baked collider or reflect on it unless tracing.
   private final WeakReference<Object> bakery;
   private String levelClass;
   private final boolean cacheShape;
   private volatile byte shapeKind;
   private final String blockId;

   public VoxelContactCallback(BlockSubLevelCollisionCallback delegate, BlockState state, Object bakery) {
      this.delegate = delegate;
      this.state = state;
      this.bakery = new WeakReference<>(bakery);
      this.cacheShape = !state.getBlock().hasDynamicShape() && !state.hasOffsetFunction();
      ResourceLocation loc = BuiltInRegistries.BLOCK.getKey(state.getBlock());
      this.blockId = loc != null ? loc.toString() : "unknown";
   }

   // Rapier reads the four result components immediately. Our listener has no
   // surface motion and never removes a contact. Delegates own their responses.
   private final double[] passive = new double[4];

   @Override
   public double[] onCollision(int x, int y, int z, int px, int py, int pz,
         double wx, double wy, double wz, double speed, boolean hasOther) {
      if (delegate == null && !ImpactRuntimeConfig.LOG_BLOCK_CALLBACK && !DiagnosticConfig.ENABLED) {
         // Sable's default JNI adapter constructs two positions, a vector and a
         // result array for each vertex, even while an entire deck is at rest.
         boolean protect = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED;
         double minSpeed = ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS;
         byte kind = shapeKind;
         if ((protect && speed <= minSpeed) || kind != 0) {
            boolean world = !TrueImpactBlockCallbackRegistry.isPlotSide(x, z);
            SableVictimCapture.captureCallbackBlock(blockId, x, y, z, world);
            if (world && kind != THIN && (!protect || speed > minSpeed)) {
               boolean recover = protect && kind == FULL && hasOther;
               TrueImpactBlockCallbackRegistry.recordWorldContact(x, y, z, blockId, speed, recover,
                  px, py, pz, wx, wy, wz, minSpeed);
            }
            return passive;
         }
      }
      // This path also handles uncached and position-dependent collision shapes.
      return BlockSubLevelCollisionCallback.super.onCollision(x, y, z, px, py, pz, wx, wy, wz, speed, hasOther);
   }

   @Override
   public CollisionResult sable$onCollision(BlockPos pos, BlockPos otherPos, Vector3d point, double speed) {
      // Sable's own fragile callback mutates the voxel collider while Rapier is
      // still solving it. Never replace a third-party callback or a subclass.
      CollisionResult result = delegate == null ? CollisionResult.NONE
         : delegate == dev.ryanhcode.sable.physics.callback.FragileBlockCallback.INSTANCE
            ? FragileContacts.capture(pos, point, speed)
            : delegate.sable$onCollision(pos, otherPos, point, speed);
      if (result.removeCollision()) return result;
      boolean posLooksWorld = !TrueImpactBlockCallbackRegistry.isPlotSide(pos.getX(), pos.getZ());
      SableVictimCapture.captureCallbackBlock(blockId, pos.getX(), pos.getY(), pos.getZ(), posLooksWorld);
      double minSpeed = ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS;
      boolean protect = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED;
      boolean trace = ImpactRuntimeConfig.LOG_BLOCK_CALLBACK;

      // Most resting contacts only need the fallback identity. The plot-side call
      // never contributes a terrain sample, even on a fast impact.
      if (!trace && !DiagnosticConfig.ENABLED && (!posLooksWorld || (protect && speed <= minSpeed))) return result;
      if (posLooksWorld || trace) {
         byte kind = shapeKind;
         boolean empty = false;
         double maxY = Double.NaN;
         if (kind == 0 || trace) {
            try {
               VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, pos, CollisionContext.empty());
               empty = shape.isEmpty();
               maxY = empty ? Double.NaN : shape.max(Direction.Axis.Y);
               kind = maxY < .5 && !blockId.startsWith("create:track") ? THIN
                  : Block.isShapeFullBlock(shape) ? FULL : OTHER;
               if (cacheShape) shapeKind = kind;
            } catch (Throwable ignored) {
               // A modded block can require its owning world. Retain its identity,
               // but never infer a full-cube collision from an unavailable shape.
               kind = OTHER;
            }
         }
         if (posLooksWorld && kind != THIN) {
            boolean recover = protect && kind == FULL && otherPos != null && speed > minSpeed;
            TrueImpactBlockCallbackRegistry.recordWorldContact(pos.getX(), pos.getY(), pos.getZ(), blockId, speed,
               recover, recover ? otherPos.getX() : 0, recover ? otherPos.getY() : 0, recover ? otherPos.getZ() : 0,
               point.x, point.y, point.z, minSpeed);
         }
         if (trace) logContact(pos, otherPos, speed, posLooksWorld, kind, empty, maxY);
      }
      if (!DiagnosticConfig.ENABLED) return result;
      if (DiagnosticConfig.LOG_T1_CALLBACK_THREAD) {
         Thread cb = Thread.currentThread();
         Thread srv = SableEventBridge.capturedServerThread;
         boolean same = srv != null && cb == srv;
         ExperimentLog.info(
            "[T-1] callbackThread=\"{}\" id={} isDaemon={} serverThread=\"{}\" sameThread={} speed={}",
            cb.getName(),
            cb.threadId(),
            cb.isDaemon(),
            srv != null ? srv.getName() : "unknown(not_yet_captured)",
            same,
            String.format("%.4f", speed)
         );
      }

      if (DiagnosticConfig.LOG_T2_CALLBACK_COORD) {
         boolean mayBeEmbedded = !posLooksWorld;
         ExperimentLog.info(
            "[T-2] pos_raw=({},{},{}) velocity=({},{},{}) speed={} mayBeEmbedded={} blockState={}",
            pos.getX(),
            pos.getY(),
            pos.getZ(),
            String.format("%.3f", point.x),
            String.format("%.3f", point.y),
            String.format("%.3f", point.z),
            String.format("%.4f", speed),
            mayBeEmbedded,
            this.state
         );
      }

      return result;
   }

   private void logContact(BlockPos pos, BlockPos otherPos, double speed, boolean posLooksWorld,
         byte kind, boolean shapeEmpty, double shapeMaxY) {
      boolean posChunk = false;
      boolean otherChunk = false;

      try {
         net.minecraft.server.MinecraftServer srv = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
         if (srv != null && srv.isSameThread()) {
            net.minecraft.server.level.ServerLevel ow = srv.overworld();
            posChunk = ow.hasChunkAt(pos);
            if (otherPos != null) {
               otherChunk = ow.hasChunkAt(otherPos);
            }
         }
      } catch (Throwable t) {
      }

      LogManager.getLogger("true_impact")
         .info(
            "[TI-CB] block={} pos=({},{},{}) other=({},{},{}) speed={} posChunk={} otherChunk={} lvlCls={} shapeEmpty={} shapeMaxY={} isThin={} recorded={}",
            blockId,
            pos.getX(),
            pos.getY(),
            pos.getZ(),
            otherPos != null ? otherPos.getX() : Integer.MIN_VALUE,
            otherPos != null ? otherPos.getY() : Integer.MIN_VALUE,
            otherPos != null ? otherPos.getZ() : Integer.MIN_VALUE,
            String.format("%.4f", speed),
            posChunk,
            otherChunk,
            resolveBakeryLevelClass(),
            shapeEmpty,
            Double.isNaN(shapeMaxY) ? "N/A" : String.format("%.3f", shapeMaxY),
            kind == THIN,
            posLooksWorld && kind != THIN
         );
   }

   private String resolveBakeryLevelClass() {
      if (levelClass != null) return levelClass;
      Object self = bakery.get();
      if (self == null) return "unloaded";
      try {
         return levelClass = describeLevel(self.getClass().getMethod("getLevel").invoke(self));
      } catch (Throwable direct) {
         try {
            java.lang.reflect.Method m = self.getClass().getDeclaredMethod("getLevel");
            m.setAccessible(true);
            return levelClass = describeLevel(m.invoke(self));
         } catch (Throwable declared) {
            return levelClass = "ERR:" + direct.getClass().getSimpleName() + "/" + declared.getClass().getSimpleName();
         }
      }
   }

   private static String describeLevel(Object level) {
      if (level == null) {
         return "null";
      }

      StringBuilder chain = new StringBuilder();
      Object current = level;

      for (int depth = 0; depth < 5 && current != null; depth++) {
         if (depth > 0) {
            chain.append("->");
         }

         chain.append(current.getClass().getName());
         Object next = unwrapBlockGetterField(current);
         if (next == null) {
            break;
         }

         current = next;
      }

      return chain.toString();
   }

   private static Object unwrapBlockGetterField(Object holder) {
      Class<?> type = holder.getClass();

      for (Class<?> k = type; k != null && k != Object.class; k = k.getSuperclass()) {
         for (java.lang.reflect.Field f : k.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())
               || !net.minecraft.world.level.BlockGetter.class.isAssignableFrom(f.getType())) {
               continue;
            }

            try {
               f.setAccessible(true);
               Object v = f.get(holder);
               if (v != null && v != holder) {
                  return v;
               }
            } catch (Throwable var8) {
            }
         }
      }

      return null;
   }
}
