package io.github.omegau371.trueimpact.diagnostic;

import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import java.util.Map;

public final class ContactLogger {
   private static final int T3_DETAIL_MAX = 5;
   private static final double T3_IMPACT_IMPULSE_PER_CONTACT = 5.0;
   private static final double T3_MISS_PROXIMITY = 4.0;
   private static final double T3_MISS_AXIS_DV_MIN = 0.05;
   private static final double T3_MISS_RESIDUAL_MAX = 0.5;

   private ContactLogger() {
   }

   public static void onClearCollisions(
      double[] data, long serverTick, int substepCount, Map<Integer, BodySnapshot> lastPostSnaps, Map<Integer, double[]> tickStartVels
   ) {
      if (DiagnosticConfig.is(DiagnosticConfig.LOG_RAW_CONTACTS)) {
         int count = data.length / 15;
         double substepDt = substepCount > 0 ? 0.05 / (double)substepCount : 0.05;
         int worldVsActiveCount = 0;
         int activeVsActiveCount = 0;
         int otherCount = 0;
         double sumForceAmountRaw = 0.0;
         double sumNormalMomChange = 0.0;
         double sumReconJ = 0.0;
         double maxClosingVel = 0.0;
         boolean nomMomAvailable = false;
         boolean reconJAvailable = false;

         for (int i = 0; i < count; i++) {
            int base = i * 15;
            int idA = (int)data[base];
            int idB = (int)data[base + 1];
            double forceRaw = data[base + 2];
            double nAx = data[base + 3];
            double nAy = data[base + 4];
            double nAz = data[base + 5];
            double pAx = data[base + 9];
            double pAy = data[base + 10];
            double pAz = data[base + 11];
            double pBx = data[base + 12];
            double pBy = data[base + 13];
            double pBz = data[base + 14];
            boolean aAct = lastPostSnaps.containsKey(idA);
            boolean bAct = lastPostSnaps.containsKey(idB);
            if (aAct && bAct) {
               activeVsActiveCount++;
            } else if (!aAct && !bAct) {
               otherCount++;
            } else {
               worldVsActiveCount++;
            }

            sumForceAmountRaw += forceRaw;
            if (aAct && bAct) {
               BodySnapshot sA = lastPostSnaps.get(idA);
               BodySnapshot sB = lastPostSnaps.get(idB);
               if (sA != null && sB != null && sA.velocityReadValid() && sB.velocityReadValid()) {
                  double[] wPA = rotateAndAdd(sA, pAx, pAy, pAz);
                  double[] wPB = rotateAndAdd(sB, pBx, pBy, pBz);
                  double[] vPA = contactPointVelocity(sA, wPA[0] - sA.posX(), wPA[1] - sA.posY(), wPA[2] - sA.posZ());
                  double[] vPB = contactPointVelocity(sB, wPB[0] - sB.posX(), wPB[1] - sB.posY(), wPB[2] - sB.posZ());
                  double[] nW = rotateVec(sA, nAx, nAy, nAz);
                  double nMag = Math.sqrt(nW[0] * nW[0] + nW[1] * nW[1] + nW[2] * nW[2]);
                  if (nMag > 1.0E-9) {
                     nW[0] /= nMag;
                     nW[1] /= nMag;
                     nW[2] /= nMag;
                  }

                  double relVx = vPA[0] - vPB[0];
                  double relVy = vPA[1] - vPB[1];
                  double relVz = vPA[2] - vPB[2];
                  double cv = relVx * nW[0] + relVy * nW[1] + relVz * nW[2];
                  double mA = sA.massKpg();
                  double mB = sB.massKpg();
                  double kA = mA > 0.0 ? 1.0 / mA : 0.0;
                  double kB = mB > 0.0 ? 1.0 / mB : 0.0;
                  double me = kA + kB > 0.0 ? 1.0 / (kA + kB) : Double.NaN;
                  double nmc = Double.isNaN(me) ? Double.NaN : me * Math.abs(cv);
                  if (!Double.isNaN(nmc)) {
                     sumNormalMomChange += nmc;
                     nomMomAvailable = true;
                  }

                  maxClosingVel = Math.max(maxClosingVel, Math.abs(cv));
                  double[] vbA = tickStartVels.get(idA);
                  double[] vbB = tickStartVels.get(idB);
                  if (vbA != null && vbB != null) {
                     double dvAn = Math.abs((sA.linVelX() - vbA[0]) * nW[0] + (sA.linVelY() - vbA[1]) * nW[1] + (sA.linVelZ() - vbA[2]) * nW[2]);
                     double dvBn = Math.abs((sB.linVelX() - vbB[0]) * nW[0] + (sB.linVelY() - vbB[1]) * nW[1] + (sB.linVelZ() - vbB[2]) * nW[2]);
                     sumReconJ += (mA * dvAn + mB * dvBn) / 2.0;
                     reconJAvailable = true;
                  }
               }
            }
         }

         double estimatedImpulseJ = sumForceAmountRaw * substepDt;
         String contactPhase;
         String phaseNote;
         if (activeVsActiveCount > 0) {
            double impulsePerContact = estimatedImpulseJ / (double)activeVsActiveCount;
            if (impulsePerContact > T3_IMPACT_IMPULSE_PER_CONTACT) {
               contactPhase = "IMPACT_CANDIDATE";
               phaseNote = String.format(" [impulse/contact=%.2f > threshold %.1f]", impulsePerContact, T3_IMPACT_IMPULSE_PER_CONTACT);
            } else {
               contactPhase = "SUSTAINED_CONTACT";
               phaseNote = String.format(" [impulse/contact=%.4f <= threshold %.1f; resting/sliding]", impulsePerContact, T3_IMPACT_IMPULSE_PER_CONTACT);
            }
         } else if (worldVsActiveCount > 0) {
            contactPhase = "WORLD_VS_ACTIVE";
            phaseNote = " [terrain vs sub-level; not used for structure-structure damage]";
         } else {
            contactPhase = "NO_ACTIVE_CONTACT";
            phaseNote = " [no active sub-level on either side]";
         }

         ExperimentLog.infoAlways(
            "[T-5] tick={} rawContactCount={} substepCount={} worldVsActive={} activeVsActive={} other={} [raw Rapier3D.clearCollisions; no TI filter]",
            serverTick,
            count,
            substepCount,
            worldVsActiveCount,
            activeVsActiveCount,
            otherCount
         );
         if (count > 0) {
            double ratioRawOverNomMom = nomMomAvailable && sumNormalMomChange > 1.0E-9 ? sumForceAmountRaw / sumNormalMomChange : Double.NaN;
            double ratioRawOverReconJ = reconJAvailable && sumReconJ > 1.0E-9 ? sumForceAmountRaw / sumReconJ : Double.NaN;
            ExperimentLog.infoAlways(
               "[T-3-SUMMARY] tick={} substepCount={} substepDt={} contactCount={} worldVsActive={} activeVsActive={} contactPhase={}{} estimatedImpulseJ={} [=sumForce*substepDt; canonical for damage formula] sumForceAmountRaw={} sumReconJ={} maxClosingVel={} ratioRawOverReconJ={} [~1/substepDt=force/substep confirmed; ~1=impulse; ~1/0.05=force/tick] ratioRawOverNomMom={} [diagnostic-only: post-step residual vel basis]",
               serverTick,
               substepCount,
               fmt(substepDt),
               count,
               worldVsActiveCount,
               activeVsActiveCount,
               contactPhase,
               phaseNote,
               fmt(estimatedImpulseJ),
               fmt(sumForceAmountRaw),
               reconJAvailable ? fmt(sumReconJ) : "NaN",
               fmt(maxClosingVel),
               fmtOrNaN(ratioRawOverReconJ),
               fmtOrNaN(ratioRawOverNomMom)
            );
         }

         int detailEmitted = 0;

         for (int i = 0; i < count; i++) {
            if (detailEmitted >= T3_DETAIL_MAX) {
               ExperimentLog.info("[T-3] tick={} {} more entries omitted (cap={})", serverTick, count - T3_DETAIL_MAX, T3_DETAIL_MAX);
               break;
            }

            int basex = i * 15;
            int idAx = (int)data[basex];
            int idBx = (int)data[basex + 1];
            double forceAmountRaw = data[basex + 2];
            double nAxx = data[basex + 3];
            double nAyx = data[basex + 4];
            double nAzx = data[basex + 5];
            double nBx = data[basex + 6];
            double nBy = data[basex + 7];
            double nBz = data[basex + 8];
            double pAxx = data[basex + 9];
            double pAyx = data[basex + 10];
            double pAzx = data[basex + 11];
            double pBxx = data[basex + 12];
            double pByx = data[basex + 13];
            double pBzx = data[basex + 14];
            BodySnapshot snapA = lastPostSnaps.get(idAx);
            BodySnapshot snapB = lastPostSnaps.get(idBx);
            String bodyTypeA = snapA != null ? "ACTIVE_SUBLEVEL" : "NON_ACTIVE_SUBLEVEL_BODY";
            String bodyTypeB = snapB != null ? "ACTIVE_SUBLEVEL" : "NON_ACTIVE_SUBLEVEL_BODY";
            double closingVel = Double.NaN;
            double normalMomChange = Double.NaN;
            double mEff = Double.NaN;
            double dotSep = Double.NaN;
            double dotRelVel = Double.NaN;
            double J_avg = Double.NaN;
            String t3Data;
            if (snapA != null && snapB != null && snapA.velocityReadValid() && snapB.velocityReadValid()) {
               double[] wPAx = rotateAndAdd(snapA, pAxx, pAyx, pAzx);
               double[] wPBx = rotateAndAdd(snapB, pBxx, pByx, pBzx);
               double[] vPAx = contactPointVelocity(snapA, wPAx[0] - snapA.posX(), wPAx[1] - snapA.posY(), wPAx[2] - snapA.posZ());
               double[] vPBx = contactPointVelocity(snapB, wPBx[0] - snapB.posX(), wPBx[1] - snapB.posY(), wPBx[2] - snapB.posZ());
               double[] nWorld = rotateVec(snapA, nAxx, nAyx, nAzx);
               double nMagx = Math.sqrt(nWorld[0] * nWorld[0] + nWorld[1] * nWorld[1] + nWorld[2] * nWorld[2]);
               if (nMagx > 1.0E-9) {
                  nWorld[0] /= nMagx;
                  nWorld[1] /= nMagx;
                  nWorld[2] /= nMagx;
               }

               double relVxx = vPAx[0] - vPBx[0];
               double relVyx = vPAx[1] - vPBx[1];
               double relVzx = vPAx[2] - vPBx[2];
               closingVel = relVxx * nWorld[0] + relVyx * nWorld[1] + relVzx * nWorld[2];
               double massA = snapA.massKpg();
               double massB = snapB.massKpg();
               double kAx = massA > 0.0 ? 1.0 / massA : 0.0;
               double kBx = massB > 0.0 ? 1.0 / massB : 0.0;
               mEff = kAx + kBx > 0.0 ? 1.0 / (kAx + kBx) : Double.NaN;
               normalMomChange = Double.isNaN(mEff) ? Double.NaN : mEff * Math.abs(closingVel);
               double bAx = wPBx[0] - wPAx[0];
               double bAy = wPBx[1] - wPAx[1];
               double bAz = wPBx[2] - wPAx[2];
               dotSep = nWorld[0] * bAx + nWorld[1] * bAy + nWorld[2] * bAz;
               dotRelVel = nWorld[0] * relVxx + nWorld[1] * relVyx + nWorld[2] * relVzx;
               double[] vbA = tickStartVels.get(idAx);
               double[] vbB = tickStartVels.get(idBx);
               if (vbA != null && vbB != null) {
                  double dvAn = Math.abs(
                     (snapA.linVelX() - vbA[0]) * nWorld[0] + (snapA.linVelY() - vbA[1]) * nWorld[1] + (snapA.linVelZ() - vbA[2]) * nWorld[2]
                  );
                  double dvBn = Math.abs(
                     (snapB.linVelX() - vbB[0]) * nWorld[0] + (snapB.linVelY() - vbB[1]) * nWorld[1] + (snapB.linVelZ() - vbB[2]) * nWorld[2]
                  );
                  J_avg = (massA * dvAn + massB * dvBn) / 2.0;
               }

               double estJ_single = forceAmountRaw * substepDt;
               double rawOverNomMom = !Double.isNaN(normalMomChange) && normalMomChange > 1.0E-9 ? forceAmountRaw / normalMomChange : Double.NaN;
               double rawOverReconJ = !Double.isNaN(J_avg) && J_avg > 1.0E-9 ? forceAmountRaw / J_avg : Double.NaN;
               t3Data = String.format(
                  "closingVel=%s normalMomChange=%s mEff=%s estJ_single=%s rawOverReconJ=%s rawOverNomMom=%s(diag-only) [T-6] dotSep=%s dotRelVel=%s [snap=LAST_SUBSTEP_POST; T-6 dir UC]",
                  fmtOrNaN(closingVel),
                  fmtOrNaN(normalMomChange),
                  fmtOrNaN(mEff),
                  fmt(estJ_single),
                  fmtOrNaN(rawOverReconJ),
                  fmtOrNaN(rawOverNomMom),
                  fmt(dotSep),
                  fmt(dotRelVel)
               );
            } else {
               String reason = "";
               if (snapA == null) {
                  reason = reason + " snapA=unavailable";
               }

               if (snapB == null) {
                  reason = reason + " snapB=unavailable";
               }

               if (snapA != null && !snapA.velocityReadValid()) {
                  reason = reason + " snapA.velValid=false";
               }

               if (snapB != null && !snapB.velocityReadValid()) {
                  reason = reason + " snapB.velValid=false";
               }

               t3Data = "T3_T6=unavailable" + reason;
            }

            if (!ExperimentLog.info(
               "[T-3] tick={} idx={} idA={}({}) idB={}({}) forceAmountRaw={} nA=({},{},{}) nB=({},{},{}) pA=({},{},{}) pB=({},{},{}) {}",
               serverTick,
               i,
               idAx,
               bodyTypeA,
               idBx,
               bodyTypeB,
               String.format("%.6f", forceAmountRaw),
               String.format("%.4f", nAxx),
               String.format("%.4f", nAyx),
               String.format("%.4f", nAzx),
               String.format("%.4f", nBx),
               String.format("%.4f", nBy),
               String.format("%.4f", nBz),
               String.format("%.4f", pAxx),
               String.format("%.4f", pAyx),
               String.format("%.4f", pAzx),
               String.format("%.4f", pBxx),
               String.format("%.4f", pByx),
               String.format("%.4f", pBzx),
               t3Data
            )) {
               ExperimentLog.info("[T-3] tick={} rate limit hit (detail cap={} not fully reached)", serverTick, T3_DETAIL_MAX);
               break;
            }

            detailEmitted++;
         }

         if (count == 0) {
            logT3Miss(serverTick, substepCount, lastPostSnaps, tickStartVels);
         }
      }
   }

   private static void logT3Miss(long serverTick, int substepCount, Map<Integer, BodySnapshot> lastPostSnaps, Map<Integer, double[]> tickStartVels) {
      if (lastPostSnaps.size() < 2) {
         if (lastPostSnaps.isEmpty()) {
            ExperimentLog.info("[T-3-MISS] tick={} skipped: no POST_STEP snapshots -- enable 'debug bodies on' alongside 'debug contacts on'", serverTick);
         }
      } else {
         Integer[] ids = lastPostSnaps.keySet().toArray(new Integer[0]);

         for (int i = 0; i < ids.length; i++) {
            for (int j = i + 1; j < ids.length; j++) {
               int idA = ids[i];
               int idB = ids[j];
               BodySnapshot sA = lastPostSnaps.get(idA);
               BodySnapshot sB = lastPostSnaps.get(idB);
               if (sA != null && sB != null && sA.velocityReadValid() && sB.velocityReadValid()) {
                  double[] vbA = tickStartVels.get(idA);
                  double[] vbB = tickStartVels.get(idB);
                  if (vbA != null && vbB != null) {
                     double sepX = sB.posX() - sA.posX();
                     double sepY = sB.posY() - sA.posY();
                     double sepZ = sB.posZ() - sA.posZ();
                     double dist = Math.sqrt(sepX * sepX + sepY * sepY + sepZ * sepZ);
                     if (!(dist > T3_MISS_PROXIMITY) && !(dist < 1.0E-6)) {
                        double nx = sepX / dist;
                        double ny = sepY / dist;
                        double nz = sepZ / dist;
                        double dvAx = sA.linVelX() - vbA[0];
                        double dvAy = sA.linVelY() - vbA[1];
                        double dvAz = sA.linVelZ() - vbA[2];
                        double dvBx = sB.linVelX() - vbB[0];
                        double dvBy = sB.linVelY() - vbB[1];
                        double dvBz = sB.linVelZ() - vbB[2];
                        double dvA_n = dvAx * nx + dvAy * ny + dvAz * nz;
                        double dvB_n = dvBx * nx + dvBy * ny + dvBz * nz;
                        if (!(Math.abs(dvA_n) < T3_MISS_AXIS_DV_MIN) || !(Math.abs(dvB_n) < T3_MISS_AXIS_DV_MIN)) {
                           double mA = sA.massKpg();
                           double mB = sB.massKpg();
                           double momA_n = mA * dvA_n;
                           double momB_n = mB * dvB_n;
                           double maxMom = Math.max(Math.abs(momA_n), Math.abs(momB_n));
                           double residual = maxMom > 1.0E-9 ? Math.abs(momA_n + momB_n) / maxMom : Double.NaN;
                           boolean oppositeSigns = dvA_n * dvB_n < 0.0;
                           boolean residualLow = !Double.isNaN(residual) && residual < T3_MISS_RESIDUAL_MAX;
                           if (oppositeSigns
                              && residualLow
                              && !ExperimentLog.info(
                                 "[T-3-MISS-STRONG] tick={} substepCount={} rawContactCount=0 idA={} idB={} dist={} mA={}kpg dvA_n={} dvA=({},{},{}) mB={}kpg dvB_n={} dvB=({},{},{}) momA_n={} momB_n={} residual={} [opp-sign dv along pair axis; residual<{}; clearCollisions empty; Sable-level transfer suspected]",
                                 serverTick,
                                 substepCount,
                                 idA,
                                 idB,
                                 fmt(dist),
                                 fmt(mA),
                                 fmt(dvA_n),
                                 fmt(dvAx),
                                 fmt(dvAy),
                                 fmt(dvAz),
                                 fmt(mB),
                                 fmt(dvB_n),
                                 fmt(dvBx),
                                 fmt(dvBy),
                                 fmt(dvBz),
                                 fmt(momA_n),
                                 fmt(momB_n),
                                 Double.isNaN(residual) ? "NaN" : fmt(residual),
                                 T3_MISS_RESIDUAL_MAX
                              )) {
                              break;
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static String fmt(double v) {
      return String.format("%.4f", v);
   }

   private static String fmtOrNaN(double v) {
      return Double.isNaN(v) ? "NaN" : String.format("%.4f", v);
   }

   private static double[] rotateAndAdd(BodySnapshot s, double lx, double ly, double lz) {
      double[] r = rotateVec(s, lx, ly, lz);
      return new double[]{r[0] + s.posX(), r[1] + s.posY(), r[2] + s.posZ()};
   }

   private static double[] rotateVec(BodySnapshot s, double lx, double ly, double lz) {
      double qx = s.oriX();
      double qy = s.oriY();
      double qz = s.oriZ();
      double qw = s.oriW();
      double tx = 2.0 * (qy * lz - qz * ly);
      double ty = 2.0 * (qz * lx - qx * lz);
      double tz = 2.0 * (qx * ly - qy * lx);
      return new double[]{lx + qw * tx + qy * tz - qz * ty, ly + qw * ty + qz * tx - qx * tz, lz + qw * tz + qx * ty - qy * tx};
   }

   private static double[] contactPointVelocity(BodySnapshot s, double rx, double ry, double rz) {
      double wx = s.angVelX();
      double wy = s.angVelY();
      double wz = s.angVelZ();
      return new double[]{s.linVelX() + wy * rz - wz * ry, s.linVelY() + wz * rx - wx * rz, s.linVelZ() + wx * ry - wy * rx};
   }
}
