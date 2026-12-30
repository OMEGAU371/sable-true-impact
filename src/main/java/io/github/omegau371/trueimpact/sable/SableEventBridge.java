package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePostPhysicsTickEvent;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import io.github.omegau371.trueimpact.damage.DeferredDamageQueue;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.diagnostic.ExperimentLog;
import io.github.omegau371.trueimpact.diagnostic.T4ApplyForceExperiment;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import io.github.omegau371.trueimpact.observation.DiagnosticStateManager;
import io.github.omegau371.trueimpact.observation.SnapshotPhase;
import net.minecraft.core.BlockPos;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Vector3d;

public final class SableEventBridge {
   private static final Map<Integer, double[]> prevPrePos = new HashMap<>();
   private static final Map<Integer, BodySnapshot> lastPostSnaps = new HashMap<>();
   private static final Map<Integer, double[]> tickStartVelById = new HashMap<>();
   private static final Map<Integer, BodySnapshot> postView = Collections.unmodifiableMap(lastPostSnaps);
   private static final Map<Integer, double[]> velocityView = Collections.unmodifiableMap(tickStartVelById);
   public static volatile Thread capturedServerThread = null;
   private static volatile long lastT4DiagLogTick = -1L;

   public static Map<Integer, BodySnapshot> getLastPostSnapshots() {
      return postView;
   }

   public static Map<Integer, double[]> getTickStartVels() {
      return velocityView;
   }

   private SableEventBridge() {
   }

   public static void clearState() {
      prevPrePos.clear();
      lastPostSnaps.clear();
      tickStartVelById.clear();
      SableImpactCapture.setDragged(java.util.Set.of());
      TrueImpactBlockCallbackRegistry.clear();
      SableImpactCapture.resetCounters();
      capturedServerThread = null;
      lastT4DiagLogTick = -1L;
   }

   public static void onForgePrePhysics(ForgeSablePrePhysicsTickEvent event) {
      onPreStep(event.getPhysicsSystem());
   }

   public static void onForgePostPhysics(ForgeSablePostPhysicsTickEvent event) {
      onPostStep(event.getPhysicsSystem());
   }

   public static void captureServerThread() {
      if (capturedServerThread == null) {
         capturedServerThread = Thread.currentThread();
      }
   }

   private static final StaffLandingGuard<ServerSubLevel> landing = new StaffLandingGuard<>();

   static boolean staffProtected(ServerSubLevel sl) {
      // The global contact buffer is per physics step. Use the body's own dimension at Post.
      return landing.protects(sl, sl.getLevel().getGameTime(), false);
   }

   public static void onPreStep(SubLevelPhysicsSystem system) {
      int substep = SableBodyReader.substepIndex(system);
      if (substep == 0) {
         SableImpactCapture.setDragged(java.util.Set.of());
         SableVictimCapture.clearForTick();
         TrueImpactBlockCallbackRegistry.beginStep(system.getLevel().dimension().location().toString(), system.getLevel().getGameTime());
      }

      boolean needSnapshots = DiagnosticConfig.ENABLED && DiagnosticConfig.LOG_BODY_SNAPSHOTS;
      if (needSnapshots || substep == 0) {
         long tick = system.getLevel().getGameTime();
         ServerSubLevelContainer container = SubLevelContainer.getContainer(system.getLevel());
         if (container != null) {
            List<ServerSubLevel> subLevels = container.getAllSubLevels();
            if (substep == 0) {
               tickStartVelById.clear();
               // Plot centres must be known before any collision callback this tick: the callback wrapper uses
               // them to tell a sublevel block from a world block. TrueImpactBlockCallbackRegistry.clear(),
               // which runs earlier in this method, has already emptied the list.
               var held = PhysicsStaffCompat.dragged(system.getLevel());
               var protectedIds = new java.util.HashSet<Integer>();
               for (ServerSubLevel slc : subLevels) {
                  if (!slc.isRemoved() && landing.protects(slc, tick, held.contains(slc.getRuntimeId()))) {
                     protectedIds.add(slc.getRuntimeId());
                  }
                  if (!slc.isRemoved()) {
                     BlockPos center = slc.getPlot().getCenterBlock();
                     TrueImpactBlockCallbackRegistry.addPlotCenter(center.getX(), center.getZ(), slc.getRuntimeId());
                  }
               }

               SableImpactCapture.setDragged(java.util.Set.copyOf(protectedIds));
               for (ServerSubLevel sl : subLevels) {
                  if (!sl.isRemoved()) {
                     try {
                        RigidBodyHandle handle = system.getPhysicsHandle(sl);
                        if (handle != null && handle.isValid()) {
                           Vector3d lv = handle.getLinearVelocity(new Vector3d());
                           // Keep the first three entries compatible with the existing diagnostics.
                           double[] velocity = null;
                           if (ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED) {
                              try {
                                 Vector3d av = handle.getAngularVelocity(new Vector3d());
                                 var inverse = sl.getMassTracker().getInverseInertiaTensor();
                                 velocity = inverse == null ? new double[]{lv.x, lv.y, lv.z, av.x, av.y, av.z}
                                    : ContactMass.capture(lv.x, lv.y, lv.z, av.x, av.y, av.z,
                                       inverse.m00(), inverse.m11(), inverse.m22(), inverse.m01(), inverse.m02(), inverse.m12());
                              } catch (Exception ignored) {
                                 // A missing spin sample must not discard the linear measurement.
                              }
                           }
                           tickStartVelById.put(sl.getRuntimeId(), velocity != null ? velocity : new double[]{lv.x, lv.y, lv.z});
                        }
                     } catch (Exception var11) {
                     }
                  }
               }
            }

            if (needSnapshots) {
               for (ServerSubLevel slx : subLevels) {
                  if (!slx.isRemoved()) {
                     BodySnapshot snap = SableBodyReader.snapshot(slx, system, tick, substep, SnapshotPhase.PRE_STEP);
                     prevPrePos.put(slx.getRuntimeId(), new double[]{snap.posX(), snap.posY(), snap.posZ()});
                     logSnap(snap);
                  }
               }
            }
         }
      }
   }

   public static void onPostStep(SubLevelPhysicsSystem system) {
      boolean hasPending = !T4ApplyForceExperiment.pendingByKey.isEmpty();
      lastPostSnaps.clear();
      int substep = SableBodyReader.substepIndex(system);
      int substepCount = system.getConfig().substepsPerTick;
      // Sable drains contacts once, after the last substep. Only diagnostics
      // and force experiments consume intermediate post-step velocities.
      if (substep < substepCount - 1 && !hasPending && !DiagnosticConfig.ENABLED) return;
      long tick = system.getLevel().getGameTime();
      double dt = SableBodyReader.substepDt(system);
      String levelKey = system.getLevel().dimension().location().toString();
      ServerSubLevelContainer container = SubLevelContainer.getContainer(system.getLevel());
      if (container == null) {
         if (hasPending) {
            ExperimentLog.warn(
               "[T-4] DIAG tick={} levelKey='{}' container=null -- cannot iterate sublevels. pendingKeys={}",
               tick,
               levelKey,
               T4ApplyForceExperiment.pendingByKey.keySet()
            );
         }
      } else {
         List<ServerSubLevel> subLevels = container.getAllSubLevels();
         boolean t4MatchedThisPass = false;
         StringBuilder visitedIds = hasPending ? new StringBuilder() : null;

         for (ServerSubLevel sl : subLevels) {
            if (!sl.isRemoved()) {
               int rid = sl.getRuntimeId();
               if (visitedIds != null) {
                  visitedIds.append(rid).append(',');
                  String t4Key = T4ApplyForceExperiment.key(levelKey, rid);
                  T4ApplyForceExperiment.Pending t4 = T4ApplyForceExperiment.pendingByKey.get(t4Key);
                  if (t4 != null) {
                     t4MatchedThisPass = true;
                     handleT4PostStep(sl, system, t4, t4Key, dt, tick);
                  }
               }

               BodySnapshot snap = SableBodyReader.snapshot(sl, system, tick, substep, SnapshotPhase.POST_STEP);
               lastPostSnaps.put(rid, snap);
               if (DiagnosticConfig.ENABLED && DiagnosticConfig.LOG_BODY_SNAPSHOTS) {
                  logSnap(snap);
                  if (DiagnosticConfig.LOG_T7_VELOCITY_RATIO) {
                     logT7(rid, snap, dt, tick, substep, substepCount);
                  }
               }
            }
         }

         if (substepCount > 0 && substep == substepCount - 1) {
            for (ServerSubLevel slx : subLevels) {
               if (!slx.isRemoved()) {
                  int ridx = slx.getRuntimeId();
                  if (ridx >= 0) {
                     BodySnapshot snap = lastPostSnaps.get(ridx);
                     double[] vb = tickStartVelById.get(ridx);
                     if (snap != null && vb != null) {
                        if (ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED) {
                           verifySingleBlockStop(system, slx, snap, vb, levelKey);
                        } else {
                           SableImpactCapture.tryEnqueueVelocityDelta(ridx, snap, vb, tick, levelKey);
                        }
                     }
                  }
               }
            }
         }

         if (hasPending && !t4MatchedThisPass && tick != lastT4DiagLogTick) {
            lastT4DiagLogTick = tick;
            String ids = visitedIds != null && visitedIds.length() > 0 ? visitedIds.substring(0, visitedIds.length() - 1) : "none";
            ExperimentLog.warn(
               "[T-4] DIAG tick={} levelKey='{}' pending NOT consumed this pass. pendingKeys={} visibleRuntimeIds=[{}] (key mismatch? runtimeId changed after apply? body removed?)",
               tick,
               levelKey,
               T4ApplyForceExperiment.pendingByKey.keySet(),
               ids
            );
         }

         if (!T4ApplyForceExperiment.pendingByKey.isEmpty()) {
            T4ApplyForceExperiment.pendingByKey
               .entrySet()
               .removeIf(
                  entry -> {
                     long age = tick - entry.getValue().tickApplied();
                     if (age > 100L) {
                        ExperimentLog.warn(
                           "[T-4] TIMEOUT key={} applied=tick{} age={}ticks (>{}). Auto-cleared. Re-run after checking /trueimpact debug status.",
                           entry.getKey(),
                           entry.getValue().tickApplied(),
                           age,
                           100
                        );
                        return true;
                     } else {
                        return false;
                     }
                  }
               );
         }
      }
   }

   // Rapier can omit the first manifold when a fast single voxel stops inside a solid.
   // Never infer a contact from braking alone or from a multi-block body's centre of mass.
   private static void verifySingleBlockStop(SubLevelPhysicsSystem system, ServerSubLevel sl,
         BodySnapshot snap, double[] before, String levelKey) {
      if (SableImpactCapture.protectedByStaff(snap.runtimeId())) return;
      var hit = DrivingProtection.abruptStop(snap, before, ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS);
      if (hit == null) return;
      double energy = SableImpactCapture.capKImpact(0.5 * snap.massKpg() * hit.energySpeedSq(), snap);
      if (energy <= SableImpactCapture.GLOBAL_DETECTION_THRESHOLD_J) return;
      var bounds = sl.getPlot().getBoundingBox();
      if (bounds.minX() != bounds.maxX() || bounds.minY() != bounds.maxY() || bounds.minZ() != bounds.maxZ()) return;
      var level = system.getLevel();
      double x = snap.posX(), y = snap.posY(), z = snap.posZ();
      if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return;
      var rear = BlockPos.containing(x - 0.5 * hit.dx(), y - 0.5 * hit.dy(), z - 0.5 * hit.dz());
      // Include a face exactly on the negative edge of the voxel. overlap() enforces the
      // physical half-block limit, including for partial shapes such as slabs.
      var front = BlockPos.containing(x + 0.500001 * hit.dx(), y + 0.500001 * hit.dy(), z + 0.500001 * hit.dz());
      for (BlockPos pos : BlockPos.betweenClosed(rear, front)) {
         if (!level.hasChunkAt(pos)) return;
         var shape = level.getBlockState(pos).getCollisionShape(level, pos);
         for (var box : shape.toAabbs()) {
            double distance = DrivingProtection.overlap(hit,
               pos.getX() + box.minX - x, pos.getY() + box.minY - y, pos.getZ() + box.minZ - z,
               pos.getX() + box.maxX - x, pos.getY() + box.maxY - y, pos.getZ() + box.maxZ - z);
            if (Double.isFinite(distance)) {
               SableImpactCapture.enqueueSingleBlockImpact(snap, levelKey, hit, energy, distance, before);
               return;
            }
         }
      }
      ContraptionContact.probe(level, snap, hit.dx(), hit.dy(), hit.dz(), energy);
   }

   private static void handleT4PostStep(ServerSubLevel sl, SubLevelPhysicsSystem system, T4ApplyForceExperiment.Pending p, String t4Key, double dt, long tick) {
      double vax = 0.0;
      double vay = 0.0;
      double vaz = 0.0;
      double avx = 0.0;
      double avy = 0.0;
      double avz = 0.0;
      boolean velValid = false;

      try {
         RigidBodyHandle handle = system.getPhysicsHandle(sl);
         if (handle != null && handle.isValid()) {
            Vector3d lv = handle.getLinearVelocity(new Vector3d());
            vax = lv.x;
            vay = lv.y;
            vaz = lv.z;
            velValid = true;

            try {
               Vector3d av = handle.getAngularVelocity(new Vector3d());
               avx = av.x;
               avy = av.y;
               avz = av.z;
            } catch (Exception var47) {
            }
         }
      } catch (Exception var48) {
      }

      T4ApplyForceExperiment.pendingByKey.remove(t4Key);
      if (!velValid) {
         ExperimentLog.warn("[T-4] id={} variant={} tick={} ABORTED: vAfter read failed (velocityReadValid=false)", p.runtimeId(), p.variant(), tick);
      } else {
         double dvx = vax - p.vbx();
         double dvy = vay - p.vby();
         double dvz = vaz - p.vbz();
         double dvMag = Math.sqrt(dvx * dvx + dvy * dvy + dvz * dvz);
         double inMag = Math.sqrt(p.fx() * p.fx() + p.fy() * p.fy() + p.fz() * p.fz());
         double nx = p.fx() / inMag;
         double ny = p.fy() / inMag;
         double nz = p.fz() / inMag;
         double deltaVAlongInput = dvx * nx + dvy * ny + dvz * nz;
         double measuredMomentumAlongInput = p.massKpg() * deltaVAlongInput;
         double ratio = Math.abs(measuredMomentumAlongInput) > 1.0E-12 ? inMag / measuredMomentumAlongInput : Double.NaN;
         double gravityErrorEst = p.massKpg() * 0.08 * dt;
         double avMag = Math.sqrt(avx * avx + avy * avy + avz * avz);
         ExperimentLog.info(
            "[T-4] RESULT id={} variant={} M={}kpg input=({},{},{}) |input|={} dt={}s vBefore=({},{},{}) vAfter=({},{},{}) dv=({},{},{}) |dv|={} deltaVAlongInput={} measuredMomentumAlongInput={} input/(M*deltaVAlongInput)={} [~1=impulse, ~1/dt=force -- NOT AUTO-CONCLUDED] angVelAfter=({},{},{}) |omega|={} gravityErrorEst={}kpg*block/s [contact/isolation NOT confirmed]",
            p.runtimeId(),
            p.variant(),
            fmt(p.massKpg()),
            fmt(p.fx()),
            fmt(p.fy()),
            fmt(p.fz()),
            fmt(inMag),
            fmt5(dt),
            fmt(p.vbx()),
            fmt(p.vby()),
            fmt(p.vbz()),
            fmt(vax),
            fmt(vay),
            fmt(vaz),
            fmt(dvx),
            fmt(dvy),
            fmt(dvz),
            fmt(dvMag),
            fmt(deltaVAlongInput),
            fmt(measuredMomentumAlongInput),
            Double.isNaN(ratio) ? "NaN(~0)" : fmt(ratio),
            fmt(avx),
            fmt(avy),
            fmt(avz),
            fmt(avMag),
            fmt(gravityErrorEst)
         );
      }
   }

   private static void logT7(int id, BodySnapshot post, double dt, long tick, int substep, int substepCount) {
      double[] prev = prevPrePos.get(id);
      if (prev != null) {
         if (!post.velocityReadValid()) {
            ExperimentLog.info("[T-7] tick={} sub={} id={} SKIPPED: velocityReadValid=false", tick, substep, id);
         } else {
            double dx = post.posX() - prev[0];
            double dy = post.posY() - prev[1];
            double dz = post.posZ() - prev[2];
            double posDelta = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double linMag = Math.sqrt(post.linVelX() * post.linVelX() + post.linVelY() * post.linVelY() + post.linVelZ() * post.linVelZ());
            double ratio = linMag > 1.0E-9 ? posDelta / (linMag * dt) : Double.NaN;
            ExperimentLog.info(
               "[T-7] tick={} sub={} id={} substeps={} dt={} posDelta={} linVelMag={} ratio=posDelta/(linVelMag*dt)={} [unit UNCONFIRMED]",
               tick,
               substep,
               id,
               substepCount,
               fmt5(dt),
               fmt6(posDelta),
               fmt6(linMag),
               Double.isNaN(ratio) ? "NaN(vel~0)" : fmt4(ratio)
            );
         }
      }
   }

   private static void logSnap(BodySnapshot s) {
      String comStr = s.comValid() ? fmt(s.comX()) + "," + fmt(s.comY()) + "," + fmt(s.comZ()) : "invalid";
      String velStr = s.velocityReadValid() ? fmt(s.linVelX()) + "," + fmt(s.linVelY()) + "," + fmt(s.linVelZ()) : "invalid";
      ExperimentLog.info(
         "[SNAP] tick={} sub={} phase={} id={} mass={}kpg pos=({},{},{}) com=({}) linVel=({}) ori=({},{},{},{})",
         s.serverTick(),
         s.substepIndex(),
         s.phase(),
         s.runtimeId(),
         fmt(s.massKpg()),
         fmt(s.posX()),
         fmt(s.posY()),
         fmt(s.posZ()),
         comStr,
         velStr,
         fmt(s.oriX()),
         fmt(s.oriY()),
         fmt(s.oriZ()),
         fmt(s.oriW())
      );
   }

   private static String fmt(double v) {
      return String.format("%.4f", v);
   }

   private static String fmt4(double v) {
      return String.format("%.4f", v);
   }

   private static String fmt5(double v) {
      return String.format("%.5f", v);
   }

   private static String fmt6(double v) {
      return String.format("%.6f", v);
   }

   static {
      DiagnosticStateManager.registerFlushHook(SableEventBridge::clearState);
      DiagnosticStateManager.registerFlushHook(T4ApplyForceExperiment::clearAll);
      DiagnosticStateManager.registerFlushHook(DeferredDamageQueue::clear);
   }
}
