package io.github.omegau371.trueimpact.sable;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import io.github.omegau371.trueimpact.diagnostic.ExperimentLog;
import io.github.omegau371.trueimpact.diagnostic.T4ApplyForceExperiment;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class SableT4Command {
   private SableT4Command() {
   }

   public static int listBodies(CommandSourceStack src) {
      ServerLevel level = src.getLevel();
      ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
      if (container == null) {
         src.sendFailure(Component.literal("[T-4] No Sable container on this level."));
         return 0;
      } else {
         SubLevelPhysicsSystem system = SubLevelPhysicsSystem.get(level);
         List<ServerSubLevel> subLevels = container.getAllSubLevels();
         int active = 0;

         for (ServerSubLevel sl : subLevels) {
            if (!sl.isRemoved()) {
               active++;
            }
         }

         int activeCount = active;
         src.sendSuccess(
            () -> Component.literal("[T-4] Active sub-levels (" + activeCount + ") — handleSpeed is the authoritative velocity used by t4 apply:"), false
         );

         for (ServerSubLevel slx : subLevels) {
            if (!slx.isRemoved()) {
               int id = slx.getRuntimeId();
               double mass = slx.getMassTracker().getMass();
               double lvx = slx.latestLinearVelocity.x;
               double lvy = slx.latestLinearVelocity.y;
               double lvz = slx.latestLinearVelocity.z;
               double latestSpeed = Math.sqrt(lvx * lvx + lvy * lvy + lvz * lvz);
               double _hx = 0.0;
               double _hy = 0.0;
               double _hz = 0.0;
               boolean _handleValid = false;
               if (system != null) {
                  try {
                     RigidBodyHandle handle = system.getPhysicsHandle(slx);
                     if (handle != null && handle.isValid()) {
                        Vector3d hv = handle.getLinearVelocity(new Vector3d());
                        _hx = hv.x;
                        _hy = hv.y;
                        _hz = hv.z;
                        _handleValid = true;
                     }
                  } catch (Exception var37) {
                  }
               }

               double hx = _hx;
               double hy = _hy;
               double hz = _hz;
               boolean handleValid = _handleValid;
               double handleSpeed = handleValid ? Math.sqrt(hx * hx + hy * hy + hz * hz) : Double.NaN;
               boolean t4Ready = handleValid && handleSpeed <= 2.0;
               src.sendSuccess(
                  () -> {
                     String hStr = handleValid ? String.format("handleSpeed=%.3f handleVel=(%.3f,%.3f,%.3f)", handleSpeed, hx, hy, hz) : "handleSpeed=invalid";
                     return Component.literal(
                        String.format(
                           "  id=%d  mass=%.3f kpg  latestSpeed=%.3f  %s  handleValid=%b  t4Ready=%b", id, mass, latestSpeed, hStr, handleValid, t4Ready
                        )
                     );
                  },
                  false
               );
            }
         }

         return activeCount;
      }
   }

   public static int inspectBody(CommandSourceStack src, int runtimeId) {
      ServerLevel level = src.getLevel();
      ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
      if (container == null) {
         src.sendFailure(Component.literal("[T-4] No Sable container on this level."));
         return 0;
      } else {
         ServerSubLevel target = null;

         for (ServerSubLevel sl : container.getAllSubLevels()) {
            if (!sl.isRemoved() && sl.getRuntimeId() == runtimeId) {
               target = sl;
               break;
            }
         }

         if (target == null) {
            src.sendFailure(Component.literal("[T-4] No active sub-level with runtimeId=" + runtimeId));
            return 0;
         } else {
            SubLevelPhysicsSystem system = SubLevelPhysicsSystem.get(level);
            if (system == null) {
               src.sendFailure(Component.literal("[T-4] PhysicsSystem not available."));
               return 0;
            } else {
               double mass = target.getMassTracker().getMass();
               double lvx = target.latestLinearVelocity.x;
               double lvy = target.latestLinearVelocity.y;
               double lvz = target.latestLinearVelocity.z;
               double latestSpeed = Math.sqrt(lvx * lvx + lvy * lvy + lvz * lvz);
               double _hx = 0.0;
               double _hy = 0.0;
               double _hz = 0.0;
               boolean _handleValid = false;

               try {
                  RigidBodyHandle handle = system.getPhysicsHandle(target);
                  if (handle != null && handle.isValid()) {
                     Vector3d hv = handle.getLinearVelocity(new Vector3d());
                     _hx = hv.x;
                     _hy = hv.y;
                     _hz = hv.z;
                     _handleValid = true;
                  }
               } catch (Exception var57) {
               }

               double hx = _hx;
               double hy = _hy;
               double hz = _hz;
               boolean handleValid = _handleValid;
               double handleSpeed = handleValid ? Math.sqrt(hx * hx + hy * hy + hz * hz) : Double.NaN;
               boolean t4Ready = handleValid && handleSpeed <= 2.0;
               Pose3d pose = target.logicalPose();
               double px = pose.position().x();
               double py = pose.position().y();
               double pz = pose.position().z();
               double ox = pose.orientation().x();
               double oy = pose.orientation().y();
               double oz = pose.orientation().z();
               double ow = pose.orientation().w();
               Vector3dc comData = target.getMassTracker().getCenterOfMass();
               boolean comValid = comData != null;
               double cx = comValid ? comData.x() : 0.0;
               double cy = comValid ? comData.y() : 0.0;
               double cz = comValid ? comData.z() : 0.0;
               src.sendSuccess(() -> Component.literal(String.format("[T-4 inspect] id=%d  mass=%.4f kpg", runtimeId, mass)), false);
               src.sendSuccess(() -> Component.literal(String.format("  latestVel=(%.4f,%.4f,%.4f)  |latest|=%.4f", lvx, lvy, lvz, latestSpeed)), false);
               src.sendSuccess(() -> {
                  String hStr = handleValid ? String.format("(%.4f,%.4f,%.4f)  |handle|=%.4f", hx, hy, hz, handleSpeed) : "invalid";
                  return Component.literal(String.format("  handleVel=%s  handleValid=%b", hStr, handleValid));
               }, false);
               src.sendSuccess(() -> Component.literal(String.format("  pos=(%.4f,%.4f,%.4f)", px, py, pz)), false);
               src.sendSuccess(() -> Component.literal(String.format("  ori=(%.4f,%.4f,%.4f,%.4f) [xyzw]", ox, oy, oz, ow)), false);
               src.sendSuccess(() -> {
                  String cStr = comValid ? String.format("(%.4f,%.4f,%.4f)", cx, cy, cz) : "invalid";
                  return Component.literal("  com=" + cStr + "  comValid=" + comValid);
               }, false);
               src.sendSuccess(
                  () -> Component.literal(String.format("  t4Ready=%b  [threshold=%.1f — handleSpeed is what t4 apply checks]", t4Ready, 2.0)), false
               );
               return 1;
            }
         }
      }
   }

   private static SableT4Command.ValidatedT4 validate(CommandSourceStack src, int runtimeId, double fx, double fy, double fz) {
      if (!InputVectorGuard.isFiniteInput(fx, fy, fz)) {
         src.sendFailure(Component.literal("[T-4] Input contains NaN or Infinity — rejected."));
         return null;
      } else {
         double inputMag = Math.sqrt(fx * fx + fy * fy + fz * fz);
         if (inputMag > 200.0) {
            src.sendFailure(Component.literal(String.format("[T-4] Input magnitude %.2f exceeds hard limit %.1f. Reduce input.", inputMag, 200.0)));
            return null;
         } else if (inputMag < 1.0E-9) {
            src.sendFailure(Component.literal("[T-4] Input is zero vector — nothing to measure."));
            return null;
         } else {
            ServerLevel level = src.getLevel();
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container == null) {
               src.sendFailure(Component.literal("[T-4] No Sable container on this level."));
               return null;
            } else {
               ServerSubLevel target = null;

               for (ServerSubLevel sl : container.getAllSubLevels()) {
                  if (!sl.isRemoved() && sl.getRuntimeId() == runtimeId) {
                     target = sl;
                     break;
                  }
               }

               if (target == null) {
                  src.sendFailure(Component.literal("[T-4] No active sub-level with runtimeId=" + runtimeId));
                  return null;
               } else {
                  SubLevelPhysicsSystem system = SubLevelPhysicsSystem.get(level);
                  if (system == null) {
                     src.sendFailure(Component.literal("[T-4] PhysicsSystem not available."));
                     return null;
                  } else {
                     RigidBodyHandle handle = system.getPhysicsHandle(target);
                     Vector3d vBefore = new Vector3d();
                     boolean velValid = false;

                     try {
                        if (handle != null && handle.isValid()) {
                           handle.getLinearVelocity(vBefore);
                           velValid = true;
                        }
                     } catch (Exception var26) {
                     }

                     double preSpeed = vBefore.length();
                     if (preSpeed > 2.0) {
                        src.sendFailure(
                           Component.literal(
                              String.format(
                                 "[T-4] REJECTED: structure is not at rest (|v|=%.3f > threshold %.1f). Wait for it to stop before running experiment.",
                                 preSpeed,
                                 2.0
                              )
                           )
                        );
                        return null;
                     } else {
                        if (!velValid) {
                           src.sendSuccess(
                              () -> Component.literal("[T-4] WARNING: pre-velocity read failed. vBefore will be recorded as (0,0,0) — result may be invalid."),
                              true
                           );
                        }

                        Vector3dc com = target.getMassTracker().getCenterOfMass();
                        if (com == null) {
                           src.sendFailure(Component.literal("[T-4] Sub-level COM is null."));
                           return null;
                        } else {
                           String levelKey = level.dimension().location().toString();
                           String key = T4ApplyForceExperiment.key(levelKey, runtimeId);
                           if (T4ApplyForceExperiment.pendingByKey.containsKey(key)) {
                              src.sendFailure(
                                 Component.literal(
                                    "[T-4] Experiment for id="
                                       + runtimeId
                                       + " in "
                                       + levelKey
                                       + " already pending. Wait for result or run /trueimpact debug all off to clear."
                                 )
                              );
                              return null;
                           } else {
                              double mass = target.getMassTracker().getMass();
                              double dt = 0.05 / (double)system.getConfig().substepsPerTick;
                              return new SableT4Command.ValidatedT4(level, target, system, vBefore, velValid, com, mass, dt, levelKey, key, inputMag);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void sendIsolationWarning(CommandSourceStack src, int runtimeId, SubLevelPhysicsSystem system, ServerSubLevel target) {
      double gravEst = target.getMassTracker().getMass() * 0.08 * (0.05 / (double)system.getConfig().substepsPerTick);
      src.sendSuccess(
         () -> Component.literal(
               String.format(
                  "[T-4] ISOLATION WARNING: Cannot confirm structure id=%d has no contacts. Contact forces and gravity (≈%.4f kpg·block/s per substep) are error sources.",
                  runtimeId,
                  gravEst
               )
            ),
         true
      );
   }

   private static void storePendingAndConfirm(
      CommandSourceStack src, SableT4Command.ValidatedT4 v, int runtimeId, double fx, double fy, double fz, String variant, String pointLabel
   ) {
      T4ApplyForceExperiment.pendingByKey
         .put(
            v.key(),
            new T4ApplyForceExperiment.Pending(
               v.levelKey(), runtimeId, fx, fy, fz, v.vBefore().x, v.vBefore().y, v.vBefore().z, v.mass(), v.dt(), v.level().getGameTime(), variant
            )
         );
      ExperimentLog.info(
         "[T-4] PENDING stored: key='{}' variant={} point={} levelKey='{}' runtimeId={} mapSize={}",
         v.key(),
         variant,
         pointLabel,
         v.levelKey(),
         runtimeId,
         T4ApplyForceExperiment.pendingByKey.size()
      );
      double vbx = v.vBefore().x;
      double vby = v.vBefore().y;
      double vbz = v.vBefore().z;
      double magF = v.inputMag();
      double mF = v.mass();
      boolean velValidF = v.velValid();
      src.sendSuccess(
         () -> Component.literal(
               String.format(
                  "[T-4] variant=%s point=%s  input=(%.3f,%.3f,%.3f) |input|=%.3f to id=%d (M=%.3f kpg). vBefore=(%.4f,%.4f,%.4f) velValid=%b. Results on next POST_STEP. DO NOT move structure before POST_STEP fires.",
                  variant,
                  pointLabel,
                  fx,
                  fy,
                  fz,
                  magF,
                  runtimeId,
                  mF,
                  vbx,
                  vby,
                  vbz,
                  velValidF
               )
            ),
         false
      );
   }

   public static int applyForExperiment(CommandSourceStack src, int runtimeId, double fx, double fy, double fz) {
      SableT4Command.ValidatedT4 v = validate(src, runtimeId, fx, fy, fz);
      if (v == null) {
         return 0;
      } else {
         sendIsolationWarning(src, runtimeId, v.system(), v.target());
         v.system().getPipeline().applyImpulse(v.target(), v.com(), new Vector3d(fx, fy, fz));
         storePendingAndConfirm(src, v, runtimeId, fx, fy, fz, "com-current", "PLOT_COM");
         return 1;
      }
   }

   public static int applyLinearExperiment(CommandSourceStack src, int runtimeId, double fx, double fy, double fz) {
      SableT4Command.ValidatedT4 v = validate(src, runtimeId, fx, fy, fz);
      if (v == null) {
         return 0;
      } else {
         sendIsolationWarning(src, runtimeId, v.system(), v.target());
         v.system().getPipeline().applyLinearAndAngularImpulse(v.target(), new Vector3d(fx, fy, fz), new Vector3d(), true);
         storePendingAndConfirm(src, v, runtimeId, fx, fy, fz, "linear-only", "N/A(no-point)");
         return 1;
      }
   }

   private static record ValidatedT4(
      ServerLevel level,
      ServerSubLevel target,
      SubLevelPhysicsSystem system,
      Vector3d vBefore,
      boolean velValid,
      Vector3dc com,
      double mass,
      double dt,
      String levelKey,
      String key,
      double inputMag
   ) {
   }
}
