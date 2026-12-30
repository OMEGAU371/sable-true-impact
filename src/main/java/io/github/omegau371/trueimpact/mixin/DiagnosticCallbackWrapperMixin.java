package io.github.omegau371.trueimpact.mixin;

import dev.ryanhcode.sable.api.block.BlockWithSubLevelCollisionCallback;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback.CollisionResult;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.diagnostic.ExperimentLog;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import io.github.omegau371.trueimpact.sable.SableEventBridge;
import io.github.omegau371.trueimpact.sable.SableVictimCapture;
import io.github.omegau371.trueimpact.sable.TrueImpactBlockCallbackRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.apache.logging.log4j.LogManager;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(
   targets = {"dev.ryanhcode.sable.physics.impl.rapier.collider.RapierVoxelColliderBakery"},
   remap = false
)
public abstract class DiagnosticCallbackWrapperMixin {
   @Redirect(
      method = {"buildPhysicsDataForBlock"},
      at = @At(
         value = "INVOKE",
         target = "Ldev/ryanhcode/sable/api/block/BlockWithSubLevelCollisionCallback;sable$getCallback(Lnet/minecraft/world/level/block/state/BlockState;)Ldev/ryanhcode/sable/api/physics/callback/BlockSubLevelCollisionCallback;",
         remap = false
      ),
      require = 0,
      remap = false
   )
   private BlockSubLevelCollisionCallback wrapCallback(BlockState state) {
      BlockSubLevelCollisionCallback original = BlockWithSubLevelCollisionCallback.sable$getCallback(state);
      return new DiagnosticCallbackWrapperMixin.TrueImpactWrapper(original, state, resolveBakeryLevelClass());
   }

   /**
    * Diagnostic probe: the class name of the BlockGetter this bakery serves.
    *
    * <p>RapierVoxelColliderBakery takes a BlockGetter in its constructor and memoizes
    * buildPhysicsDataForBlock per instance, so the host world and every sublevel plot get their own
    * bakery — and therefore their own wrapped callback objects. That is why one collision produces two
    * mirrored calls carrying different block states. This class name is the candidate replacement for
    * the coordinate-range heuristic, which cannot work: plot coords (~2.048e7 here) and real world
    * coords (arena drifted to -2.49e6 / 8.24e6 this run) overlap numerically.
    *
    * <p>Reflection with a declared-method fallback, because getLevel()'s visibility is not guaranteed.
    * Runs once per (state, bakery) pair thanks to memoization, so the cost is irrelevant.
    */
   private String resolveBakeryLevelClass() {
      Object self = (Object)this;
      try {
         return describeLevel(self.getClass().getMethod("getLevel").invoke(self));
      } catch (Throwable direct) {
         try {
            java.lang.reflect.Method m = self.getClass().getDeclaredMethod("getLevel");
            m.setAccessible(true);
            return describeLevel(m.invoke(self));
         } catch (Throwable declared) {
            return "ERR:" + direct.getClass().getSimpleName() + "/" + declared.getClass().getSimpleName();
         }
      }
   }

   /**
    * Walks the whole wrapper chain and reports it as "A-&gt;B-&gt;C".
    *
    * <p>Sable nests these: getLevel() hands back its internal PhysicsColliderBlockGetter, whose 'level'
    * field is a LevelAccelerator, whose 'level' field is the actual Level. Every wrapper reports the same
    * class name for the overworld and for every plot, so only the innermost Level identifies the owner —
    * that is what should replace the coordinate-range heuristic.
    *
    * <p>Each step scans declared fields for a BlockGetter-typed one instead of hardcoding field names, so
    * it survives renames and extra layers. Bounded depth; stops when a layer adds nothing new.
    */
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

   private static final class TrueImpactWrapper implements BlockSubLevelCollisionCallback {
      private final BlockSubLevelCollisionCallback delegate;
      private final BlockState state;
      private final String levelClass;
      private final String blockId;

      TrueImpactWrapper(BlockSubLevelCollisionCallback delegate, BlockState state, String levelClass) {
         this.delegate = delegate;
         this.state = state;
         this.levelClass = levelClass;
         ResourceLocation loc = BuiltInRegistries.BLOCK.getKey(state.getBlock());
         this.blockId = loc != null ? loc.toString() : "unknown";
      }

      public CollisionResult sable$onCollision(BlockPos pos, BlockPos otherPos, Vector3d velocity, double speed) {
         CollisionResult result = this.delegate != null ? this.delegate.sable$onCollision(pos, otherPos, velocity, speed) : CollisionResult.NONE;
         if (result.removeCollision()) return result;
         boolean posLooksWorld = !TrueImpactBlockCallbackRegistry.isPlotSide(pos.getX(), pos.getZ());
         double minSpeed = ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS;
         // A resting manifold can invoke this hook thousands of times. Keep the victim
         // identity for native contacts, but skip shape queries and map entries when
         // this callback cannot provide evidence of a damaging approach.
         if (ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED && speed <= minSpeed
               && !ImpactRuntimeConfig.LOG_BLOCK_CALLBACK && !DiagnosticConfig.ENABLED) {
            SableVictimCapture.captureCallbackBlock(blockId, pos.getX(), pos.getY(), pos.getZ(), posLooksWorld);
            return result;
         }
         boolean recover = false;
         boolean isThinBlock = false;
         double shapeMaxY = Double.NaN;
         boolean shapeEmpty = false;

         if (posLooksWorld || ImpactRuntimeConfig.LOG_BLOCK_CALLBACK) try {
            VoxelShape shape = this.state.getCollisionShape(EmptyBlockGetter.INSTANCE, pos, CollisionContext.empty());
            shapeEmpty = shape.isEmpty();
            shapeMaxY = shapeEmpty ? Double.NaN : shape.bounds().maxY;
            boolean isTrackBlock = blockId.startsWith("create:track");
            isThinBlock = !shapeEmpty && shapeMaxY < 0.5 && !isTrackBlock;
            recover = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED && otherPos != null
               && speed > minSpeed && Block.isShapeFullBlock(shape);
         } catch (Throwable var16) {
         }

         if (posLooksWorld && !isThinBlock) {
            // Sable passes the impact position in this block's coordinate system. On the
            // terrain side it is a world point, despite the old parameter name.
            TrueImpactBlockCallbackRegistry.recordWorldContact(pos.getX(), pos.getY(), pos.getZ(), blockId, speed,
               recover, recover ? otherPos.getX() : 0, recover ? otherPos.getY() : 0, recover ? otherPos.getZ() : 0,
               velocity.x, velocity.y, velocity.z, minSpeed);
         }

         if (ImpactRuntimeConfig.LOG_BLOCK_CALLBACK) {
            boolean posChunk = false;
            boolean otherChunk = false;

            try {
               net.minecraft.server.MinecraftServer srv = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
               if (srv != null) {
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
                  this.levelClass,
                  shapeEmpty,
                  Double.isNaN(shapeMaxY) ? "N/A" : String.format("%.3f", shapeMaxY),
                  isThinBlock,
                  !isThinBlock
               );
         }

         SableVictimCapture.captureCallbackBlock(blockId, pos.getX(), pos.getY(), pos.getZ(), posLooksWorld);
         if (DiagnosticConfig.is(DiagnosticConfig.LOG_T1_CALLBACK_THREAD)) {
            Thread cb = Thread.currentThread();
            Thread srv = SableEventBridge.capturedServerThread;
            boolean same = srv != null && cb == srv;
            ExperimentLog.info(
               "[T-1] callbackThread=\"{}\" id={} isDaemon={} serverThread=\"{}\" sameThread={} speed={}",
               cb.getName(),
               cb.getId(),
               cb.isDaemon(),
               srv != null ? srv.getName() : "unknown(not_yet_captured)",
               same,
               String.format("%.4f", speed)
            );
         }

         if (DiagnosticConfig.is(DiagnosticConfig.LOG_T2_CALLBACK_COORD)) {
            boolean mayBeEmbedded = !posLooksWorld;
            ExperimentLog.info(
               "[T-2] pos_raw=({},{},{}) velocity=({},{},{}) speed={} mayBeEmbedded={} blockState={}",
               pos.getX(),
               pos.getY(),
               pos.getZ(),
               String.format("%.3f", velocity.x),
               String.format("%.3f", velocity.y),
               String.format("%.3f", velocity.z),
               String.format("%.4f", speed),
               mayBeEmbedded,
               this.state
            );
         }

         return result;
      }
   }
}
