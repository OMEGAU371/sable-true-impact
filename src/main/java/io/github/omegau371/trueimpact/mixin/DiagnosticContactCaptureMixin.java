package io.github.omegau371.trueimpact.mixin;

import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.diagnostic.ContactLogger;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import io.github.omegau371.trueimpact.sable.FloorSupports;
import io.github.omegau371.trueimpact.sable.SableEventBridge;
import io.github.omegau371.trueimpact.sable.SableImpactCapture;
import io.github.omegau371.trueimpact.sable.SableVictimCapture;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;


@Mixin(
   targets = {"dev.ryanhcode.sable.physics.impl.rapier.RapierPhysicsPipeline"},
   remap = false
)
public abstract class DiagnosticContactCaptureMixin {
   @Shadow
   @Final
   private ServerLevel level;
   // Observe Rapier's return value once. Never replace the native call or consume its result.
   @ModifyExpressionValue(
      method = "processCollisionEffects",
      at = {
         @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/physics/impl/rapier/Rapier3D;clearCollisions(I)[D", remap = false),
         @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/physics/impl/rapier/Rapier3D;clearCollisions(J)[D", remap = false)
      },
      require = 1, remap = false
   )
   private double[] TI$observeCollisions(double[] data) {
      this.TI$doProcess(data);
      return data;
   }
   @Unique
   private void TI$doProcess(double[] data) {
      try {
         this.TI$doProcessUnsafe(data);
      } catch (Throwable var3) {
         TrueImpactMod.LOGGER
            .warn(
               "[TI] TI$doProcess failed (native callback context -- swallowed to avoid a JNI unwind abort): {} {}",
               var3.getClass().getSimpleName(),
               var3.getMessage()
            );
      }
   }

   @Unique
   private void TI$doProcessUnsafe(double[] data) {
      if (data != null && data.length != 0) {
         long tick = this.level.getGameTime();
         SubLevelPhysicsSystem system = SubLevelPhysicsSystem.get(this.level);
         int substepCount = system != null ? system.getConfig().substepsPerTick : -1;
         Map<Integer, BodySnapshot> snaps = SableEventBridge.getLastPostSnapshots();
         Map<Integer, double[]> tickStartVels = SableEventBridge.getTickStartVels();
         String levelKey = system != null ? system.getLevel().dimension().location().toString() : this.level.dimension().location().toString();
         if (!SableVictimCapture.hasCaptureThisTick()) {
            this.tryContactPointBlockDetection(data, snaps);
         }

         SableImpactCapture.process(data, tick, substepCount, snaps, tickStartVels, levelKey, new FloorSupports(this.level));
         if (DiagnosticConfig.is(DiagnosticConfig.LOG_RAW_CONTACTS)) {
            ContactLogger.onClearCollisions(data, tick, substepCount, snaps, tickStartVels);
         }
      }
   }

   private void tryContactPointBlockDetection(double[] data, Map<Integer, BodySnapshot> snaps) {
      if (data != null) {
         int count = data.length / 15;

         for (int i = 0; i < count; i++) {
            int base = i * 15;
            int idA = (int)data[base];
            int idB = (int)data[base + 1];
            BodySnapshot snapA = snaps.get(idA);
            BodySnapshot snapB = snaps.get(idB);
            if ((snapA != null || snapB != null) && (snapA == null || snapB == null)) {
               BodySnapshot activeSnap = snapA != null ? snapA : snapB;
               double lpX;
               double lpY;
               double lpZ;
               if (snapA != null) {
                  lpX = data[base + 9];
                  lpY = data[base + 10];
                  lpZ = data[base + 11];
               } else {
                  lpX = data[base + 12];
                  lpY = data[base + 13];
                  lpZ = data[base + 14];
               }

               double[] wcp = transformLocalToWorld(activeSnap, lpX, lpY, lpZ);
               BlockPos candidate = this.sampleNearestSolidBlock(wcp);
               if (candidate != null) {
                  ResourceLocation loc = BuiltInRegistries.BLOCK.getKey(this.level.getBlockState(candidate).getBlock());
                  if (loc != null) {
                     SableVictimCapture.captureContactPointBlock(loc.toString(), candidate.getX(), candidate.getY(), candidate.getZ());
                     return;
                  }
               }
            }
         }
      }
   }

   private static double[] transformLocalToWorld(BodySnapshot s, double lx, double ly, double lz) {
      double qx = s.oriX();
      double qy = s.oriY();
      double qz = s.oriZ();
      double qw = s.oriW();
      double tx = 2.0 * (qy * lz - qz * ly);
      double ty = 2.0 * (qz * lx - qx * lz);
      double tz = 2.0 * (qx * ly - qy * lx);
      return new double[]{
         lx + qw * tx + qy * tz - qz * ty + s.posX(), ly + qw * ty + qz * tx - qx * tz + s.posY(), lz + qw * tz + qx * ty - qy * tx + s.posZ()
      };
   }

   private BlockPos sampleNearestSolidBlock(double[] wcp) {
      BlockPos center = BlockPos.containing(wcp[0], wcp[1], wcp[2]);
      BlockPos[] candidates = new BlockPos[]{center, center.below(), center.north(), center.south(), center.west(), center.east(), center.above()};

      for (BlockPos pos : candidates) {
         if (this.level.hasChunkAt(pos) && !this.level.getBlockState(pos).isAir()) {
            return pos;
         }
      }

      return null;
   }
}
