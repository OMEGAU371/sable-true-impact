package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.TrueImpactConfig;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig.StaticStress;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.glue.GlueContact;
import io.github.omegau371.trueimpact.stress.JointShape;
import io.github.omegau371.trueimpact.stress.SubLevelReinforcement;
import io.github.omegau371.trueimpact.stress.SupportStress;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Vector3d;

/** A consistent, server-thread snapshot. Never apply a result from a partial plot. */
final class StaticStressScan {
   private StaticStressScan() {}

   record Result(String status, int blocks, int supports, long geometry, SupportStress.Peak peak, double ratio,
                 SupportStress.Snapshot sample) {
      static Result skipped(String why) { return new Result(why, 0, 0, 0, null, 0, null); }
   }

   static int cost(ServerSubLevel body) {
      var box = body.getPlot().getBoundingBox();
      long dx = 1L + box.maxX() - box.minX(), dy = 1L + box.maxY() - box.minY(), dz = 1L + box.maxZ() - box.minZ();
      if (Math.min(dx, Math.min(dy, dz)) < 1 || Math.max(dx, Math.max(dy, dz)) > 256
            || dx * dy * dz > SupportStress.MAX_CELLS) return 0;
      return (int)(dx * dy * dz);
   }

   enum Purpose { DAMAGE, INSPECT, JOINTS }

   static Result read(ServerSubLevel body, StaticStress settings, int volume, Purpose purpose) {
      return read(body, settings, volume, purpose, null);
   }

   static Result read(ServerSubLevel body, StaticStress settings, int volume, Purpose purpose,
                      Map<SupportStress.Cell, Block> materials) {
      if (SableEventBridge.staffProtected(body)) return Result.skipped("held");
      var handle = RigidBodyHandle.of(body);
      if (handle == null || !handle.isValid()) return Result.skipped("inactive");
      var plot = body.getPlot();
      var box = plot.getBoundingBox();
      int dx = 1 + box.maxX() - box.minX(), dy = 1 + box.maxY() - box.minY(), dz = 1 + box.maxZ() - box.minZ();
      double radiusSq = 0.25 * (dx * dx + dy * dy + dz * dz);
      if (!(handle.getLinearVelocity(new Vector3d()).lengthSquared() <= 0.04)
            || !(handle.getAngularVelocity(new Vector3d()).lengthSquared() * radiusSq <= 0.04)) {
         return Result.skipped("moving");
      }
      var level = body.getLevel();
      var terrain = TerrainSupport.capture(level, body);
      if (terrain == null) return Result.skipped("tilted");
      var center = plot.getCenterBlock();
      var cells = new ArrayList<SupportStress.Cell>(Math.min(volume, 256));
      int supports = 0;
      long geometry = 1;
      var pos = new BlockPos.MutableBlockPos();
      // One plot chunk lookup per vertical column. Covered faces never need a terrain query.
      for (int x = box.minX(); x <= box.maxX(); x++) {
         for (int z = box.minZ(); z <= box.maxZ(); z++) {
            LevelChunk chunk = plot.getChunk(plot.toLocal(new ChunkPos(x >> 4, z >> 4)));
            if (chunk == null) return Result.skipped("incomplete");
            boolean solidBelow = false;
            for (int y = box.minY(); y <= box.maxY(); y++) {
               pos.set(x, y, z);
               var state = chunk.getBlockState(pos);
               if (state.isAir()) {
                  solidBelow = false;
                  continue;
               }
               var shape = state.getCollisionShape(level, pos);
               if (shape.isEmpty()) {
                  solidBelow = false;
                  continue;
               }
               int lx = x - center.getX(), ly = y - center.getY(), lz = z - center.getZ();
               double contact = solidBelow ? 0 : terrain.supportFraction(lx, ly, lz, shape);
               if (!terrain.complete()) return Result.skipped("incomplete");
               solidBelow = shape == Shapes.block();
               JointShape joint = GlueContact.shape(shape);
               var material = DisguisedMaterialResolver.resolve(level, pos, state);
               var mc = MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString());
               double capacity = TrueImpactMod.jointCapacity(level, pos, state, material);
               if (Double.isFinite(capacity)) {
                  double fraction = joint.occupiedFraction();
                  capacity *= fraction * TrueImpactConfig.materialBreakMultiplier(mc);
                  if (mc == MaterialClass.BRITTLE) capacity /= settings.brittleScale();
                  // Never allow a veneer multiplier to strengthen the underlying connection.
                  if (state != material) {
                     var host = MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                     capacity = Math.min(capacity, TrueImpactMod.jointCapacity(level, pos, state, state)
                        * fraction * TrueImpactConfig.materialBreakMultiplier(host));
                  }
               }
               double mass = PhysicsBlockPropertyHelper.getMass(level, pos, state);
               if (!Double.isFinite(mass) || mass < 0 || !(capacity > 0)) return Result.skipped("incomplete");
               boolean supported = contact > 1e-5;
               if (!supported) contact = 0;
               if (supported) supports++;
               var cell = new SupportStress.Cell(lx, ly, lz, mass, capacity, mc, supported, contact, joint);
               cells.add(cell);
               // The diagram needs the resolved cover, which can differ from the client-side host block.
               if (materials != null) materials.put(cell, material.getBlock());
               // Inspection aligns readings by structure, even after the load leaves its support.
               // Damage additionally resets on lost/gained supports, ignoring subpixel area changes.
               geometry = 31 * geometry + BlockPos.asLong(lx, ly, lz);
               geometry = 31 * geometry + Block.getId(state);
               geometry = 31 * geometry + Block.getId(material);
               if (joint != JointShape.FULL) geometry = 31 * geometry + joint.hashCode();
               if (purpose == Purpose.DAMAGE) geometry = 31 * geometry + (supported ? 1 : 0);
            }
         }
      }
      if (supports == 0) return new Result("unsupported", cells.size(), 0, geometry, null, 0, null);
      var gravity = body.logicalPose().transformNormalInverse(new Vector3d(0, -9.81, 0));
      // Sleeping Rapier bodies can drift by tiny angles. Do not alternate the
      // critical side of a symmetric span for sub-milliradian tilt.
      if (gravity.x * gravity.x + gravity.z * gravity.z < 9.81e-3 * 9.81e-3) gravity.set(0, -9.81, 0);
      double scale = TrueImpactConfig.effectivePhysicsStructureMultiplier();
      var glue = SubLevelReinforcement.of(body);
      // Always sample current seams. Editing an unrelated face must not restart the overload clock.
      var bonds = glue == null || purpose == Purpose.DAMAGE ? glue : glue.inspection();
      var sample = purpose == Purpose.JOINTS ? SupportStress.sample(cells, gravity.x, gravity.y, gravity.z, scale, bonds) : null;
      var peak = sample == null ? SupportStress.solve(cells, gravity.x, gravity.y, gravity.z, scale, bonds) : sample.peak();
      double ratio = peak == null ? 0 : peak.ratio() * scale;
      if (!Double.isFinite(ratio)) return Result.skipped("incomplete");
      String status = ratio > 1 ? "overload" : "stable";
      if (ratio <= 1 && sample != null && sample.unsupportedCells() > 0) status = "partial";
      return new Result(status, cells.size(), supports, geometry, peak, ratio, sample);
   }
}
