package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.sublevel.KinematicContraption;
import dev.ryanhcode.sable.companion.math.Pose3d;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageQueue;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;

/** Collect candidates during physics. Resolve moving block shapes on the server's Post tick. */
public final class ContraptionContact {
   private ContraptionContact() {}

   static void probe(ServerLevel level, BodySnapshot snap, double nx, double ny, double nz, double energy) {
      // Only a single block with a measured closing-speed loss can use this missing-callback path.
      enqueueContact(level.dimension().location().toString(), snap,
         snap.posX() + 0.5 * nx, snap.posY() + 0.5 * ny, snap.posZ() + 0.5 * nz, nx, ny, nz, energy);
   }

   static void enqueueContact(String level, BodySnapshot snap, double x, double y, double z,
         double nx, double ny, double nz, double energy) {
      if (!ImpactRuntimeConfig.ENABLE_CREATE_INTERACTION || !ImpactRuntimeConfig.GAMEPLAY_MODE.allowsWorldDamage()
            || !Double.isFinite(energy) || energy <= SableImpactCapture.GLOBAL_DETECTION_THRESHOLD_J) return;
      DeferredContraptionDamageQueue.enqueue(new DeferredContraptionDamageEvent(level,
         x + 0.07 * nx, y + 0.07 * ny, z + 0.07 * nz, energy, snap.runtimeId(), true));
   }

   public static boolean intersects(KinematicContraption target, DeferredContraptionDamageEvent event) {
      if (!target.sable$shouldCollide() || target.sable$getMassTracker() == null) return false;
      var pose = target.sable$getLocalPose(new Pose3d(), 1.0);
      var point = pose.transformPositionInverse(new Vector3d(event.worldX(), event.worldY(), event.worldZ()));
      if (!point.isFinite()) return false;
      BlockPos pos = BlockPos.containing(point.x, point.y, point.z);
      var blocks = target.sable$blockGetter();
      var state = blocks.getBlockState(pos);
      if (state.isAir()) return false;
      // Convert to block-local coordinates before testing slabs, stairs and other partial shapes.
      double x = point.x - pos.getX(), y = point.y - pos.getY(), z = point.z - pos.getZ();
      var sample = new AABB(x - 0.01, y - 0.01, z - 0.01, x + 0.01, y + 0.01, z + 0.01);
      var shape = state.getCollisionShape(blocks, pos);
      for (var box : shape.toAabbs()) {
         if (box.intersects(sample)) return true;
      }
      return false;
   }
}
