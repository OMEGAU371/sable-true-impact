package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.TrueImpactConfig;
import io.github.omegau371.trueimpact.damage.DamageResolver;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredWorldContactEvent;
import io.github.omegau371.trueimpact.damage.DeferredWorldContactQueue;
import io.github.omegau371.trueimpact.damage.GameplayMode;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.VictimInfo;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.physics.ContactType;
import io.github.omegau371.trueimpact.physics.ImpactMetrics;
import io.github.omegau371.trueimpact.physics.ImpactRecord;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SableImpactCapture {
   private static Set<Integer> dragged = Set.of();

   static void setDragged(Set<Integer> ids) {
      dragged = ids;
   }

   private static final Logger LOGGER = LoggerFactory.getLogger(SableImpactCapture.class);
   static final double IMPACT_IMPULSE_PER_CONTACT_THRESHOLD = 5.0;
   static final double PHASE_1C_PLACEHOLDER_MATERIAL_THRESHOLD_J = 50.0;
   public static double GLOBAL_DETECTION_THRESHOLD_J = 40.0;
   static final double BREAK_THRESHOLD_MULTIPLIER = 10.0;
   private static long totalProcessCalls;
   private static long totalRawContactsSeen;
   private static long totalImpactRecordsCreated;
   private static long lastTick = -1L;
   private static int lastRecordCount;
   private static int lastActiveImpactCount;
   private static int lastSustainedCount;
   private static long lastNonZeroRecordTick = -1L;
   private static int lastNonZeroRecordCount;
   private static int lastNonZeroActiveImpactCount;
   private static int lastNonZeroSustainedCount;
   private static ImpactMetrics lastRecordMetrics;
   private static ImpactMetrics lastActiveImpactMetrics;
   private static VictimInfo lastVictimInfo;
   private static boolean lastWorldContactSeen;
   private static double lastWorldKImpact = Double.NaN;
   private static int lastWorldActiveId = -1;
   private static boolean lastWorldHasPostVel;
   private static boolean lastWorldHasStartVel;
   private static SableImpactCapture.WorldKImpactStatus lastWorldKImpactStatus = SableImpactCapture.WorldKImpactStatus.NOT_SEEN;
   private static final int T8_WINDOW = 32;
   private static int t8SampleCount;
   private static double t8LastRatio = Double.NaN;
   private static double t8MinRatio = Double.NaN;
   private static double t8MaxRatio = Double.NaN;
   private static double t8SumRatio;
   private static final double[] t8RatioWindow = new double[32];
   private static int t8WindowHead;
   private static int t8WindowSize;
   private static final Set<Integer> EMBEDDED_ENQUEUED_THIS_TICK = new HashSet<>();
   private static long embeddedEnqueueTick = Long.MIN_VALUE;

   private SableImpactCapture() {
   }

   public static synchronized SableImpactCapture.RuntimeStats stats() {
      return new SableImpactCapture.RuntimeStats(
         totalProcessCalls,
         totalRawContactsSeen,
         totalImpactRecordsCreated,
         lastTick,
         lastRecordCount,
         lastActiveImpactCount,
         lastSustainedCount,
         lastNonZeroRecordTick,
         lastNonZeroRecordCount,
         lastNonZeroActiveImpactCount,
         lastNonZeroSustainedCount,
         lastRecordMetrics,
         lastActiveImpactMetrics,
         snapshotT8Stats(),
         lastVictimInfo,
         lastWorldContactSeen,
         lastWorldKImpact,
         lastWorldActiveId,
         lastWorldHasPostVel,
         lastWorldHasStartVel,
         lastWorldKImpactStatus
      );
   }

   public static synchronized void resetCounters() {
      totalProcessCalls = 0L;
      totalRawContactsSeen = 0L;
      totalImpactRecordsCreated = 0L;
      lastTick = -1L;
      lastRecordCount = 0;
      lastActiveImpactCount = 0;
      lastSustainedCount = 0;
      lastNonZeroRecordTick = -1L;
      lastNonZeroRecordCount = 0;
      lastNonZeroActiveImpactCount = 0;
      lastNonZeroSustainedCount = 0;
      lastRecordMetrics = null;
      lastActiveImpactMetrics = null;
      lastVictimInfo = null;
      lastWorldContactSeen = false;
      lastWorldKImpact = Double.NaN;
      lastWorldActiveId = -1;
      lastWorldHasPostVel = false;
      lastWorldHasStartVel = false;
      lastWorldKImpactStatus = SableImpactCapture.WorldKImpactStatus.NOT_SEEN;
      t8SampleCount = 0;
      t8LastRatio = Double.NaN;
      t8MinRatio = Double.NaN;
      t8MaxRatio = Double.NaN;
      t8SumRatio = 0.0;
      t8WindowHead = 0;
      t8WindowSize = 0;
      Arrays.fill(t8RatioWindow, 0.0);
   }

   public static List<ImpactRecord> process(
      double[] data, long serverTick, int substepCount, Map<Integer, BodySnapshot> lastPostSnaps, Map<Integer, double[]> tickStartVels
   ) {
      return process(data, serverTick, substepCount, lastPostSnaps, tickStartVels, "minecraft:overworld");
   }

   public static List<ImpactRecord> process(
      double[] data, long serverTick, int substepCount, Map<Integer, BodySnapshot> lastPostSnaps, Map<Integer, double[]> tickStartVels, String levelKey
   ) {
      return process(data, serverTick, substepCount, lastPostSnaps, tickStartVels, levelKey, null);
   }

   @FunctionalInterface
   public interface FloorLookup {
      FlatPatch sample(BodySnapshot body, int floorY);
   }

   public static List<ImpactRecord> process(
      double[] data, long serverTick, int substepCount, Map<Integer, BodySnapshot> lastPostSnaps,
      Map<Integer, double[]> tickStartVels, String levelKey, FloorLookup floors
   ) {
      int count = data != null ? data.length / 15 : 0;
      if (count <= 0) {
         recordStats(serverTick, count, 0, 0, 0);
         return List.of();
      } else {
         double substepDt = substepCount > 0 ? 0.05 / (double)substepCount : 0.05;
         Map<Long, SableImpactCapture.PairAccum> pairMap = new LinkedHashMap<>();
         boolean protect = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED;
         double minSpeed = ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS;
         Map<Integer, TerrainHits> hits = protect ? new LinkedHashMap<>() : Map.of();
         boolean sawWorldContact = false;
         double worldKImpact = Double.NaN;
         int worldDiagActiveId = -1;
         boolean worldDiagHasPostVel = false;
         boolean worldDiagHasStartVel = false;
         SableImpactCapture.WorldKImpactStatus worldDiagStatus = SableImpactCapture.WorldKImpactStatus.NOT_SEEN;
         double worldImpactDirX = Double.NaN;
         double worldImpactDirY = Double.NaN;
         double worldImpactDirZ = Double.NaN;
         double worldContactNormalX = Double.NaN;
         double worldContactNormalY = Double.NaN;
         double worldContactNormalZ = Double.NaN;
         double worldTangentialSpeedMs = Double.NaN;
         Map<Integer, double[]> phase3aCpMap = new LinkedHashMap<>();
         Map<Integer, BodySnapshot> phase3aSnapMap = new LinkedHashMap<>();
         Map<Integer, Double> phase3aKMap = new LinkedHashMap<>();
         Map<Integer, double[]> phase3aDirMap = new LinkedHashMap<>();
         Map<Integer, Map<Long, double[]>> phase1WorldCpMap = new LinkedHashMap<>();

         for (int i = 0; i < count; i++) {
            int base = i * 15;
            int idA = (int)data[base];
            int idB = (int)data[base + 1];
            if (!dragged.isEmpty() && (dragged.contains(idA) || dragged.contains(idB))) continue;
            double forceRaw = data[base + 2];
            double nAx = data[base + 3];
            double nAy = data[base + 4];
            double nAz = data[base + 5];
            double nBx = data[base + 6];
            double nBy = data[base + 7];
            double nBz = data[base + 8];
            BodySnapshot snapA = lastPostSnaps.get(idA);
            BodySnapshot snapB = lastPostSnaps.get(idB);
            if (snapA != null || snapB != null) {
               if (snapA != null && snapB != null) {
                  long key = pairKey(idA, idB);
                  SableImpactCapture.PairAccum acc = pairMap.computeIfAbsent(key, k -> new SableImpactCapture.PairAccum(idA, idB));
                  acc.sumForce += forceRaw;
                  acc.contactCount++;
                  DrivingProtection.Hit hit = protect
                     ? DrivingProtection.evaluate(data, base, snapA, snapB, tickStartVels, minSpeed) : null;
                  if (protect ? hit != null && hit.energySpeedSq() > acc.vRelSq : !acc.contactGeomValid) {
                     boolean sameOrder = idA == acc.idA;
                     BodySnapshot snpA = sameOrder ? snapA : snapB;
                     BodySnapshot snpB = sameOrder ? snapB : snapA;
                     int cpBaseA = sameOrder ? 9 : 12;
                     int cpBaseB = sameOrder ? 12 : 9;
                     acc.cpAx = data[base + cpBaseA];
                     acc.cpAy = data[base + cpBaseA + 1];
                     acc.cpAz = data[base + cpBaseA + 2];
                     acc.cpBx = data[base + cpBaseB];
                     acc.cpBy = data[base + cpBaseB + 1];
                     acc.cpBz = data[base + cpBaseB + 2];
                     acc.snapARef = snpA;
                     acc.snapBRef = snpB;
                     if (hit != null) {
                        if (!sameOrder) hit = hit.reversed();
                        acc.vRelSq = hit.energySpeedSq();
                        acc.impDirAx = hit.dx();
                        acc.impDirAy = hit.dy();
                        acc.impDirAz = hit.dz();
                        acc.impDirBx = -hit.dx();
                        acc.impDirBy = -hit.dy();
                        acc.impDirBz = -hit.dz();
                     } else {
                        double[] vbA = tickStartVels.get(acc.idA);
                        double[] vbB = tickStartVels.get(acc.idB);
                        double vAx = vbA != null ? vbA[0] : snpA.linVelX();
                        double vAy = vbA != null ? vbA[1] : snpA.linVelY();
                        double vAz = vbA != null ? vbA[2] : snpA.linVelZ();
                        double vBx = vbB != null ? vbB[0] : snpB.linVelX();
                        double vBy = vbB != null ? vbB[1] : snpB.linVelY();
                        double vBz = vbB != null ? vbB[2] : snpB.linVelZ();
                        double relX = vAx - vBx;
                        double relY = vAy - vBy;
                        double relZ = vAz - vBz;
                        acc.vRelSq = relX * relX + relY * relY + relZ * relZ;
                        double relSpd = Math.sqrt(acc.vRelSq);
                        if (relSpd > 1.0E-9) {
                           acc.impDirAx = relX / relSpd;
                           acc.impDirAy = relY / relSpd;
                           acc.impDirAz = relZ / relSpd;
                           acc.impDirBx = -relX / relSpd;
                           acc.impDirBy = -relY / relSpd;
                           acc.impDirBz = -relZ / relSpd;
                        }
                     }

                     acc.contactGeomValid = true;
                  }

                  if (!acc.massValid) {
                     acc.massA = snapA.massKpg();
                     acc.massB = snapB.massKpg();
                     acc.massValid = true;
                  }

                  if (snapA.velocityReadValid() && snapB.velocityReadValid()) {
                     double[] vbA = tickStartVels.get(idA);
                     double[] vbB = tickStartVels.get(idB);
                     if (vbA != null && vbB != null) {
                        double[] nW = rotateVec(snapA, nAx, nAy, nAz);
                        double nMg = Math.sqrt(nW[0] * nW[0] + nW[1] * nW[1] + nW[2] * nW[2]);
                        if (nMg > 1.0E-9) {
                           nW[0] /= nMg;
                           nW[1] /= nMg;
                           nW[2] /= nMg;
                        }

                        double dvAn = Math.abs((snapA.linVelX() - vbA[0]) * nW[0] + (snapA.linVelY() - vbA[1]) * nW[1] + (snapA.linVelZ() - vbA[2]) * nW[2]);
                        double dvBn = Math.abs((snapB.linVelX() - vbB[0]) * nW[0] + (snapB.linVelY() - vbB[1]) * nW[1] + (snapB.linVelZ() - vbB[2]) * nW[2]);
                        acc.sumImpulseNorm = acc.sumImpulseNorm + (snapA.massKpg() * dvAn + snapB.massKpg() * dvBn) / 2.0;
                     }
                  }
               } else {
                  sawWorldContact = true;
                  BodySnapshot aSnap = snapA != null ? snapA : snapB;
                  int aId = snapA != null ? idA : idB;
                  worldDiagActiveId = aId;
                  if (protect) {
                     double[] start = tickStartVels.get(aId);
                     worldDiagHasPostVel |= aSnap.velocityReadValid();
                     worldDiagHasStartVel |= start != null;
                     if (!aSnap.velocityReadValid() || start == null) {
                        if (worldDiagStatus == WorldKImpactStatus.NOT_SEEN) {
                           worldDiagStatus = !aSnap.velocityReadValid() ? WorldKImpactStatus.NO_POST_VEL : WorldKImpactStatus.NO_START_VEL;
                        }
                        continue;
                     }

                     DrivingProtection.Hit hit = DrivingProtection.evaluate(data, base, snapA, snapB, tickStartVels, minSpeed);
                     if (hit != null && snapA == null) hit = hit.reversed();
                     if (hit == null && (snapA != null ? idB : idA) == -1) {
                        ContactMotion.slide(levelKey, aSnap, start, data, base, snapA != null);
                     }
                     double energy = hit == null ? 0 : 0.5 * aSnap.massKpg() * hit.energySpeedSq();
                     if (!Double.isFinite(energy)) {
                        if (worldDiagStatus != WorldKImpactStatus.OK) worldDiagStatus = WorldKImpactStatus.NON_FINITE;
                        continue;
                     }
                     worldDiagStatus = WorldKImpactStatus.OK;
                     if (Double.isNaN(worldKImpact) || energy > worldKImpact) worldKImpact = energy;
                     if (hit == null || energy <= GLOBAL_DETECTION_THRESHOLD_J) continue;

                     int cp = base + (snapA != null ? 9 : 12);
                     int wp = base + (snapA != null ? 12 : 9);
                     if (!Double.isFinite(data[wp]) || !Double.isFinite(data[wp+1]) || !Double.isFinite(data[wp+2])) continue;
                     if (ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR && (snapA != null ? idB : idA) == -1) {
                        ShearContacts.record(levelKey, serverTick, aSnap, data, base, snapA != null, hit.deltaSpeed());
                     }
                     hits.computeIfAbsent(aId, key -> new TerrainHits(aSnap))
                        .add(data, cp, wp, hit, capKImpact(energy, aSnap));
                     continue;
                  }
                  if (ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR && (snapA != null ? idB : idA) == -1) {
                     ShearContacts.record(levelKey, serverTick, aSnap, tickStartVels.get(aId), data, base, snapA != null);
                  }
                  if (Double.isNaN(worldContactNormalX)) {
                     double nx;
                     double ny;
                     double nz;
                     if (snapA != null) {
                        nx = nBx;
                        ny = nBy;
                        nz = nBz;
                     } else {
                        nx = nAx;
                        ny = nAy;
                        nz = nAz;
                     }

                     double nMag = Math.sqrt(nx * nx + ny * ny + nz * nz);
                     if (nMag > 1.0E-9) {
                        worldContactNormalX = nx / nMag;
                        worldContactNormalY = ny / nMag;
                        worldContactNormalZ = nz / nMag;
                     }
                  }

                  if (!phase3aCpMap.containsKey(aId)) {
                     double cpX;
                     double cpY;
                     double cpZ;
                     if (snapA != null) {
                        cpX = data[base + 9];
                        cpY = data[base + 10];
                        cpZ = data[base + 11];
                     } else {
                        cpX = data[base + 12];
                        cpY = data[base + 13];
                        cpZ = data[base + 14];
                     }

                     phase3aCpMap.put(aId, new double[]{cpX, cpY, cpZ});
                     phase3aSnapMap.put(aId, aSnap);
                     double[] vb = tickStartVels.get(aId);
                     if (vb != null) {
                        double mag = Math.sqrt(vb[0] * vb[0] + vb[1] * vb[1] + vb[2] * vb[2]);
                        if (mag > 1.0E-9) {
                           phase3aDirMap.put(aId, new double[]{vb[0] / mag, vb[1] / mag, vb[2] / mag});
                        }
                     }
                  }

                  double wcpX;
                  double wcpY;
                  double wcpZ;
                  if (snapA != null) {
                     wcpX = data[base + 12];
                     wcpY = data[base + 13];
                     wcpZ = data[base + 14];
                  } else {
                     wcpX = data[base + 9];
                     wcpY = data[base + 10];
                     wcpZ = data[base + 11];
                  }

                  long bkey = worldBlockKey((int)Math.floor(wcpX), (int)Math.floor(wcpY - 0.1), (int)Math.floor(wcpZ));
                  phase1WorldCpMap.computeIfAbsent(aId, k -> new LinkedHashMap<>()).putIfAbsent(bkey, new double[]{wcpX, wcpY, wcpZ});
                  if (!aSnap.velocityReadValid()) {
                     if (worldDiagStatus != SableImpactCapture.WorldKImpactStatus.OK
                        && worldDiagStatus != SableImpactCapture.WorldKImpactStatus.NON_FINITE
                        && worldDiagStatus != SableImpactCapture.WorldKImpactStatus.NO_START_VEL) {
                        worldDiagStatus = SableImpactCapture.WorldKImpactStatus.NO_POST_VEL;
                     }
                  } else {
                     worldDiagHasPostVel = true;
                     double[] vb = tickStartVels.get(aId);
                     if (vb != null) {
                        worldDiagHasStartVel = true;
                     }

                     if (vb == null) {
                        if (worldDiagStatus != SableImpactCapture.WorldKImpactStatus.OK && worldDiagStatus != SableImpactCapture.WorldKImpactStatus.NON_FINITE) {
                           worldDiagStatus = SableImpactCapture.WorldKImpactStatus.NO_START_VEL;
                        }
                     } else {
                        double vbSq = vb[0] * vb[0] + vb[1] * vb[1] + vb[2] * vb[2];
                        double vaSq = aSnap.linVelX() * aSnap.linVelX() + aSnap.linVelY() * aSnap.linVelY() + aSnap.linVelZ() * aSnap.linVelZ();
                        if (Double.isNaN(worldImpactDirX) && vbSq > 1.0E-18) {
                           double mag = Math.sqrt(vbSq);
                           worldImpactDirX = vb[0] / mag;
                           worldImpactDirY = vb[1] / mag;
                           worldImpactDirZ = vb[2] / mag;
                        }

                        double k;
                        if (!Double.isNaN(worldContactNormalX)) {
                           double vbDotNormal = vb[0] * worldContactNormalX + vb[1] * worldContactNormalY + vb[2] * worldContactNormalZ;
                           if (Double.isNaN(worldTangentialSpeedMs)) {
                              worldTangentialSpeedMs = Math.sqrt(Math.max(0.0, vbSq - vbDotNormal * vbDotNormal));
                           }

                           double vaDotNormal = aSnap.linVelX() * worldContactNormalX
                              + aSnap.linVelY() * worldContactNormalY
                              + aSnap.linVelZ() * worldContactNormalZ;
                           k = 0.5 * aSnap.massKpg() * Math.abs(vbDotNormal * vbDotNormal - vaDotNormal * vaDotNormal);
                        } else {
                           k = 0.5 * aSnap.massKpg() * Math.abs(vbSq - vaSq);
                        }

                        if (Double.isNaN(worldKImpact) || k > worldKImpact) {
                           worldKImpact = k;
                        }

                        if (Double.isFinite(k)) {
                           phase3aKMap.merge(aId, k, Math::max);
                        }

                        if (Double.isFinite(k)) {
                           worldDiagStatus = SableImpactCapture.WorldKImpactStatus.OK;
                        } else if (worldDiagStatus != SableImpactCapture.WorldKImpactStatus.OK) {
                           worldDiagStatus = SableImpactCapture.WorldKImpactStatus.NON_FINITE;
                        }
                     }
                  }
               }
            }
         }

         if (protect && count == TerrainRecovery.NATIVE_LIMIT && data.length == 15 * count
               && TrueImpactBlockCallbackRegistry.hasCandidates(levelKey, serverTick)) {
            // Rapier truncates one list shared by all bodies. A callback can only fill an
            // entirely missing body. A reported, but rejected, contact stays rejected.
            Set<Integer> present = new HashSet<>();
            for (int base = 0; base < data.length; base += 15) {
               present.add((int)data[base]);
               present.add((int)data[base + 1]);
            }
            for (var evidence : TrueImpactBlockCallbackRegistry.candidates(levelKey, serverTick)) {
               int id = evidence.id;
               if (present.contains(id)) {
                  // The first body may fill all 100 slots. Even its *own* native sample can
                  // undercount the footprint. Do not concentrate broad-face work in those slots.
                  TerrainHits nativeHits = hits.get(id);
                  if (nativeHits != null) nativeHits.footprint = evidence.footprint();
                  continue;
               }
               if (dragged.contains(id)) continue;
               BodySnapshot body = lastPostSnaps.get(id);
               if (body == null || body.serverTick() != serverTick || body.runtimeId() != id) continue;
               TerrainHits recovered = new TerrainHits(body);
               for (int i = 0; i < evidence.size(); i++) {
                  var sample = evidence.sample(i);
                  var contact = sample.confirm(body, tickStartVels.get(id), minSpeed);
                  if (contact == null || !(contact.energy() > GLOBAL_DETECTION_THRESHOLD_J)) continue;
                  recovered.add(new WorldBlock(sample.x(), sample.y(), sample.z()), new TerrainPoint(
                     contact.cx(), contact.cy(), contact.cz(), sample.wx(), sample.wy(), sample.wz(), contact.hit(), contact.energy()));
               }
               if (recovered.strongest == null) continue;
               recovered.footprint = evidence.footprint();
               hits.put(id, recovered);
               sawWorldContact = worldDiagHasPostVel = worldDiagHasStartVel = true;
               worldDiagStatus = WorldKImpactStatus.OK;
               worldDiagActiveId = id;
               if (Double.isNaN(worldKImpact) || worldKImpact < recovered.strongest.energy) worldKImpact = recovered.strongest.energy;
            }
         }

         if (protect && sawWorldContact) {
            for (TerrainHits terrain : hits.values()) terrain.dispatch(serverTick, levelKey, count,
               tickStartVels.get(terrain.body.runtimeId()), Math.clamp(256 / hits.size(), 4, 64), floors);
            TrueImpactBlockCallbackRegistry.clearContacts();
         }

         if (pairMap.isEmpty()) {
            VictimInfo noActiveVictim = null;
            if (sawWorldContact) {
               noActiveVictim = SableVictimCapture.hasCaptureThisTick() ? SableVictimCapture.buildWorldVictimInfo() : VictimInfo.worldContactNoCallback();
            }
            if (sawWorldContact && !protect) {
               double strikerMassKpg = maxSnapshotMass(phase3aSnapMap);
               double effectiveKImpact = Math.max(
                  Double.isFinite(worldKImpact) ? worldKImpact : 0.0, maxSnapshotSpeedEnergyJ(phase3aSnapMap)
               );
               if (Double.isFinite(effectiveKImpact) && effectiveKImpact > GLOBAL_DETECTION_THRESHOLD_J) {
                  enqueueFromRegistry(
                     effectiveKImpact,
                     strikerMassKpg,
                     serverTick,
                     levelKey,
                     worldImpactDirX,
                     worldImpactDirY,
                     worldImpactDirZ,
                     worldContactNormalX,
                     worldContactNormalY,
                     worldContactNormalZ,
                     worldTangentialSpeedMs
                  );

                  for (Entry<Integer, BodySnapshot> ws : phase3aSnapMap.entrySet()) {
                     int wsId = ws.getKey();
                     double[] wsCp = phase3aCpMap.get(wsId);
                     Double wsK = phase3aKMap.get(wsId);
                     if (wsK != null && wsCp != null) {
                        double[] wsDir = phase3aDirMap.get(wsId);
                        Map<Long, double[]> wsWcpMap = phase1WorldCpMap.get(wsId);
                        double wsKCapped = capKImpact(Math.max(wsK, snapshotSpeedEnergyJ(ws.getValue())), ws.getValue());
                        if (isTerrainContact(wsWcpMap, ws.getValue())) {
                           double[] twcp = wsWcpMap.values().iterator().next();
                           enqueueEmbeddedContact(
                              wsKCapped,
                              serverTick,
                              levelKey,
                              wsCp[0],
                              wsCp[1],
                              wsCp[2],
                              wsId,
                              ws.getValue(),
                              wsDir != null ? wsDir[0] : Double.NaN,
                              wsDir != null ? wsDir[1] : Double.NaN,
                              wsDir != null ? wsDir[2] : Double.NaN,
                              twcp[0],
                              twcp[1],
                              twcp[2], tickStartVels.get(wsId), List.of()
                           );
                        }

                        enqueueContraptionContact(wsKCapped, levelKey, wsCp[0], wsCp[1], wsCp[2], wsId, ws.getValue());
                        enqueueWorldBlockContact(wsKCapped, levelKey, wsWcpMap);
                     }
                  }
               }
            }

            recordStats(
               serverTick,
               count,
               0,
               0,
               0,
               null,
               null,
               noActiveVictim,
               sawWorldContact,
               worldKImpact,
               worldDiagActiveId,
               worldDiagHasPostVel,
               worldDiagHasStartVel,
               worldDiagStatus
            );
            return List.of();
         } else {
            List<ImpactRecord> result = new ArrayList<>(pairMap.size());
            int activeImpactCount = 0;
            int sustainedCount = 0;
            ImpactMetrics latestRecordMetrics = null;
            ImpactMetrics latestActiveImpactMetrics = null;

            for (SableImpactCapture.PairAccum accx : pairMap.values()) {
               double totalImpulseJ = accx.sumForce * substepDt;
               double impulsePerPair = accx.contactCount > 0 ? totalImpulseJ / (double)accx.contactCount : 0.0;
               ContactType type = impulsePerPair > 5.0 ? ContactType.ACTIVE_IMPACT : ContactType.ACTIVE_SUSTAINED;
               if (type == ContactType.ACTIVE_IMPACT) {
                  activeImpactCount++;
               } else {
                  sustainedCount++;
               }

               double kA = accx.massA > 0.0 ? 1.0 / accx.massA : 0.0;
               double kB = accx.massB > 0.0 ? 1.0 / accx.massB : 0.0;
               double effMass = accx.massValid && kA + kB > 0.0 ? 1.0 / (kA + kB) : Double.NaN;
               ImpactRecord record = new ImpactRecord(
                  serverTick,
                  pairKey(accx.idA, accx.idB),
                  accx.idA,
                  accx.idB,
                  accx.massA,
                  accx.massB,
                  effMass,
                  accx.contactCount,
                  totalImpulseJ,
                  accx.sumImpulseNorm,
                  substepDt,
                  type
               );
               result.add(record);
               ImpactMetrics metrics = computeMetrics(record, lastPostSnaps, tickStartVels);
               latestRecordMetrics = metrics;
               if (type == ContactType.ACTIVE_IMPACT) {
                  latestActiveImpactMetrics = metrics;
                  double impulseE = metrics.impactEnergyJ();
                  double kDelta = metrics.kineticDeltaMagnitudeJ();
                  if (Double.isFinite(impulseE) && impulseE > 0.0 && Double.isFinite(kDelta)) {
                     updateT8Stats(kDelta / impulseE);
                  }
               }

               DamageResolver.resolve(record);
               if ((ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE || ImpactRuntimeConfig.GAMEPLAY_MODE == GameplayMode.PRACTICE)
                  && ImpactRuntimeConfig.ENABLE_STRUCTURE_VS_STRUCTURE
                  && accx.contactGeomValid
                  && type == ContactType.ACTIVE_IMPACT) {
                  double eDiss = Double.isFinite(effMass) ? 0.5 * effMass * accx.vRelSq : 0.0;
                  enqueueActiveVsActiveContact(
                     eDiss,
                     serverTick,
                     levelKey,
                     accx.idA,
                     accx.snapARef,
                     accx.cpAx,
                     accx.cpAy,
                     accx.cpAz,
                     accx.impDirAx,
                     accx.impDirAy,
                     accx.impDirAz,
                     accx.idB,
                     accx.snapBRef,
                     accx.cpBx,
                     accx.cpBy,
                     accx.cpBz, tickStartVels.get(accx.idA)
                  );
                  enqueueActiveVsActiveContact(
                     eDiss,
                     serverTick,
                     levelKey,
                     accx.idB,
                     accx.snapBRef,
                     accx.cpBx,
                     accx.cpBy,
                     accx.cpBz,
                     accx.impDirBx,
                     accx.impDirBy,
                     accx.impDirBz,
                     accx.idA,
                     accx.snapARef,
                     accx.cpAx,
                     accx.cpAy,
                     accx.cpAz, tickStartVels.get(accx.idB)
                  );
               }
            }

            VictimInfo tickVictim;
            if (sawWorldContact) {
               tickVictim = SableVictimCapture.hasCaptureThisTick() ? SableVictimCapture.buildWorldVictimInfo() : VictimInfo.worldContactNoCallback();
            } else {
               tickVictim = VictimInfo.activeSublevel();
            }

            if (sawWorldContact && !protect) {
               double narrowPhaseK = latestRecordMetrics != null && Double.isFinite(latestRecordMetrics.kineticImpactEnergyJ())
                  ? latestRecordMetrics.kineticImpactEnergyJ()
                  : worldKImpact;
               double strikerMassKpg = latestRecordMetrics != null
                  ? Math.max(latestRecordMetrics.massAKpg(), latestRecordMetrics.massBKpg())
                  : 0.0;
               double kImpact = Math.max(
                  Double.isFinite(narrowPhaseK) ? narrowPhaseK : 0.0, maxSnapshotSpeedEnergyJ(phase3aSnapMap)
               );
               if (Double.isFinite(kImpact) && kImpact > GLOBAL_DETECTION_THRESHOLD_J) {
                  enqueueFromRegistry(
                     kImpact,
                     strikerMassKpg,
                     serverTick,
                     levelKey,
                     worldImpactDirX,
                     worldImpactDirY,
                     worldImpactDirZ,
                     worldContactNormalX,
                     worldContactNormalY,
                     worldContactNormalZ,
                     worldTangentialSpeedMs
                  );
               }

               for (Entry<Integer, BodySnapshot> wsx : phase3aSnapMap.entrySet()) {
                  int wsId = wsx.getKey();
                  double[] wsCp = phase3aCpMap.get(wsId);
                  Double wsK = phase3aKMap.get(wsId);
                  if (wsK != null && wsCp != null) {
                     double[] wsDir = phase3aDirMap.get(wsId);
                     Map<Long, double[]> wsWcpMap = phase1WorldCpMap.get(wsId);
                     double wsKCapped = capKImpact(
                        Math.max(wsK, snapshotSpeedEnergyJ(wsx.getValue())), wsx.getValue()
                     );
                     if (isTerrainContact(wsWcpMap, wsx.getValue())) {
                        double[] twcp = wsWcpMap.values().iterator().next();
                        enqueueEmbeddedContact(
                           wsKCapped,
                           serverTick,
                           levelKey,
                           wsCp[0],
                           wsCp[1],
                           wsCp[2],
                           wsId,
                           wsx.getValue(),
                           wsDir != null ? wsDir[0] : Double.NaN,
                           wsDir != null ? wsDir[1] : Double.NaN,
                           wsDir != null ? wsDir[2] : Double.NaN,
                           twcp[0],
                           twcp[1],
                           twcp[2], tickStartVels.get(wsId), List.of()
                        );
                     }

                     enqueueContraptionContact(wsKCapped, levelKey, wsCp[0], wsCp[1], wsCp[2], wsId, wsx.getValue());
                     enqueueWorldBlockContact(wsKCapped, levelKey, wsWcpMap);
                  }
               }
            }

            recordStats(
               serverTick,
               count,
               result.size(),
               activeImpactCount,
               sustainedCount,
               latestRecordMetrics,
               latestActiveImpactMetrics,
               tickVictim,
               sawWorldContact,
               worldKImpact,
               worldDiagActiveId,
               worldDiagHasPostVel,
               worldDiagHasStartVel,
               worldDiagStatus
            );
            return result;
         }
      }
   }

   private static synchronized void recordStats(long tick, int rawContacts, int records, int activeImpacts, int sustained) {
      recordStats(
         tick,
         rawContacts,
         records,
         activeImpacts,
         sustained,
         null,
         null,
         null,
         false,
         Double.NaN,
         -1,
         false,
         false,
         SableImpactCapture.WorldKImpactStatus.NOT_SEEN
      );
   }

   private static synchronized void recordStats(
      long tick,
      int rawContacts,
      int records,
      int activeImpacts,
      int sustained,
      ImpactMetrics latestRecordMetrics,
      ImpactMetrics latestActiveImpactMetrics,
      VictimInfo tickVictimInfo,
      boolean worldContactSeen,
      double worldKImpact,
      int worldActiveId,
      boolean worldHasPostVel,
      boolean worldHasStartVel,
      SableImpactCapture.WorldKImpactStatus worldStatus
   ) {
      totalProcessCalls++;
      totalRawContactsSeen += (long)rawContacts;
      totalImpactRecordsCreated += (long)records;
      lastTick = tick;
      lastRecordCount = records;
      lastActiveImpactCount = activeImpacts;
      lastSustainedCount = sustained;
      if (records > 0) {
         lastNonZeroRecordTick = tick;
         lastNonZeroRecordCount = records;
         lastNonZeroActiveImpactCount = activeImpacts;
         lastNonZeroSustainedCount = sustained;
      }

      if (latestRecordMetrics != null) {
         lastRecordMetrics = latestRecordMetrics;
      }

      if (latestActiveImpactMetrics != null) {
         lastActiveImpactMetrics = latestActiveImpactMetrics;
      }

      if (tickVictimInfo != null) {
         lastVictimInfo = tickVictimInfo;
      }

      lastWorldContactSeen = worldContactSeen;
      lastWorldKImpact = worldKImpact;
      lastWorldActiveId = worldActiveId;
      lastWorldHasPostVel = worldHasPostVel;
      lastWorldHasStartVel = worldHasStartVel;
      lastWorldKImpactStatus = worldStatus;
   }

   private static synchronized void updateT8Stats(double ratio) {
      t8SampleCount++;
      t8LastRatio = ratio;
      t8SumRatio += ratio;
      if (Double.isNaN(t8MinRatio) || ratio < t8MinRatio) {
         t8MinRatio = ratio;
      }

      if (Double.isNaN(t8MaxRatio) || ratio > t8MaxRatio) {
         t8MaxRatio = ratio;
      }

      t8RatioWindow[t8WindowHead % 32] = ratio;
      t8WindowHead++;
      t8WindowSize = Math.min(t8WindowSize + 1, 32);
   }

   private static synchronized SableImpactCapture.T8Stats snapshotT8Stats() {
      if (t8SampleCount == 0) {
         return new SableImpactCapture.T8Stats(0, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
      } else {
         double avg = t8SumRatio / (double)t8SampleCount;
         double[] copy = new double[t8WindowSize];

         for (int i = 0; i < t8WindowSize; i++) {
            int idx = (t8WindowHead - t8WindowSize + i + 32) % 32;
            copy[i] = t8RatioWindow[idx];
         }

         Arrays.sort(copy);
         int mid = t8WindowSize / 2;
         double p50 = t8WindowSize % 2 == 0 ? (copy[mid - 1] + copy[mid]) / 2.0 : copy[mid];
         return new SableImpactCapture.T8Stats(t8SampleCount, t8LastRatio, t8MinRatio, t8MaxRatio, avg, p50);
      }
   }

   static ImpactMetrics computeMetrics(ImpactRecord record, Map<Integer, BodySnapshot> lastPostSnaps, Map<Integer, double[]> tickStartVels) {
      double mEff = record.effectiveMassKpg();
      boolean mEffValid = Double.isFinite(mEff) && mEff > 0.0;
      double impactEnergyJ = mEffValid ? record.totalImpulseJ() * record.totalImpulseJ() / (2.0 * mEff) : Double.NaN;
      double contactPressureProxy = record.contactCount() > 0 ? record.totalImpulseJ() / (double)record.contactCount() : Double.NaN;
      double threshold = 50.0;
      int idA = record.idA();
      int idB = record.idB();
      double[] startVelA = tickStartVels.get(idA);
      double[] startVelB = tickStartVels.get(idB);
      boolean hasStartVelA = startVelA != null;
      boolean hasStartVelB = startVelB != null;
      BodySnapshot snapA = lastPostSnaps.get(idA);
      BodySnapshot snapB = lastPostSnaps.get(idB);
      boolean hasPostVelA = snapA != null && snapA.velocityReadValid();
      boolean hasPostVelB = snapB != null && snapB.velocityReadValid();
      double relSpeedBefore = Double.NaN;
      double kineticBefore = Double.NaN;
      if (hasStartVelA && hasStartVelB) {
         double rvx = startVelA[0] - startVelB[0];
         double rvy = startVelA[1] - startVelB[1];
         double rvz = startVelA[2] - startVelB[2];
         relSpeedBefore = Math.sqrt(rvx * rvx + rvy * rvy + rvz * rvz);
         if (mEffValid) {
            kineticBefore = 0.5 * mEff * relSpeedBefore * relSpeedBefore;
         }
      }

      double relSpeedAfter = Double.NaN;
      double kineticAfter = Double.NaN;
      if (hasPostVelA && hasPostVelB) {
         double rvx = snapA.linVelX() - snapB.linVelX();
         double rvy = snapA.linVelY() - snapB.linVelY();
         double rvz = snapA.linVelZ() - snapB.linVelZ();
         relSpeedAfter = Math.sqrt(rvx * rvx + rvy * rvy + rvz * rvz);
         if (mEffValid) {
            kineticAfter = 0.5 * mEff * relSpeedAfter * relSpeedAfter;
         }
      }

      double deltaRelSpeed = !Double.isNaN(relSpeedBefore) && !Double.isNaN(relSpeedAfter) ? Math.abs(relSpeedBefore - relSpeedAfter) : Double.NaN;
      double kineticDelta = !Double.isNaN(kineticBefore) && !Double.isNaN(kineticAfter) ? Math.abs(kineticBefore - kineticAfter) : Double.NaN;
      double velocityDerivedImpulseJ = Double.NaN;
      if (hasStartVelA && hasStartVelB && hasPostVelA && hasPostVelB && mEffValid) {
         double dvRelX = snapA.linVelX() - startVelA[0] - (snapB.linVelX() - startVelB[0]);
         double dvRelY = snapA.linVelY() - startVelA[1] - (snapB.linVelY() - startVelB[1]);
         double dvRelZ = snapA.linVelZ() - startVelA[2] - (snapB.linVelZ() - startVelB[2]);
         double dvRelMag = Math.sqrt(dvRelX * dvRelX + dvRelY * dvRelY + dvRelZ * dvRelZ);
         velocityDerivedImpulseJ = mEff * dvRelMag;
      }

      boolean exceeds = Double.isFinite(kineticDelta) && kineticDelta > threshold;
      double substepDt = record.substepDt();
      double rawSumForce = substepDt > 0.0 ? record.totalImpulseJ() / substepDt : Double.NaN;
      return new ImpactMetrics(
         record.serverTick(),
         record.bodyPairKey(),
         record.contactType(),
         record.totalImpulseJ(),
         mEff,
         record.massAKpg(),
         record.massBKpg(),
         impactEnergyJ,
         kineticDelta,
         threshold,
         exceeds,
         record.impulseAlongNormalJ(),
         contactPressureProxy,
         hasStartVelA,
         hasStartVelB,
         hasPostVelA,
         hasPostVelB,
         relSpeedBefore,
         relSpeedAfter,
         deltaRelSpeed,
         kineticBefore,
         kineticAfter,
         kineticDelta,
         record.contactCount(),
         rawSumForce,
         substepDt,
         kineticDelta,
         velocityDerivedImpulseJ
      );
   }

   private static long worldBlockKey(int x, int y, int z) {
      return (long)(y & 1048575) << 44 | (long)(x & 67108863) << 18 | (long)(z & 67108863);
   }

   static long pairKey(int idA, int idB) {
      int minId = Math.min(idA, idB);
      int maxId = Math.max(idA, idB);
      return (long)minId << 32 | (long)maxId & 4294967295L;
   }

   static double[] rotateVec(BodySnapshot s, double lx, double ly, double lz) {
      double qx = s.oriX();
      double qy = s.oriY();
      double qz = s.oriZ();
      double qw = s.oriW();
      double tx = 2.0 * (qy * lz - qz * ly);
      double ty = 2.0 * (qz * lx - qx * lz);
      double tz = 2.0 * (qx * ly - qy * lx);
      return new double[]{lx + qw * tx + qy * tz - qz * ty, ly + qw * ty + qz * tx - qx * tz, lz + qw * tz + qx * ty - qy * tx};
   }

   static double[] rotateVecInverse(BodySnapshot s, double wx, double wy, double wz) {
      double qx = -s.oriX();
      double qy = -s.oriY();
      double qz = -s.oriZ();
      double qw = s.oriW();
      if (Double.isFinite(qw) && (qx != 0.0 || qy != 0.0 || qz != 0.0 || qw != 0.0)) {
         double tx = 2.0 * (qy * wz - qz * wy);
         double ty = 2.0 * (qz * wx - qx * wz);
         double tz = 2.0 * (qx * wy - qy * wx);
         return new double[]{wx + qw * tx + qy * tz - qz * ty, wy + qw * ty + qz * tx - qx * tz, wz + qw * tz + qx * ty - qy * tx};
      } else {
         return new double[]{wx, wy, wz};
      }
   }

   public static void tryEnqueueVelocityDelta(int runtimeId, BodySnapshot snap, double[] vBefore, long serverTick, String levelKey) {
      // A loss of centre-of-mass speed alone also occurs during ordinary braking.
      if (ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED || dragged.contains(runtimeId)) return;
      if (snap.velocityReadValid() && !(snap.massKpg() <= 0.0)) {
         if (runtimeId >= 0) {
            double vbx = vBefore[0];
            double vby = vBefore[1];
            double vbz = vBefore[2];
            double vax = snap.linVelX();
            double vay = snap.linVelY();
            double vaz = snap.linVelZ();
            double GRAVITY_DV_PER_TICK = 0.49050000000000005;
            double vaExpY = vby - 0.49050000000000005;
            double vaExpSq = vbx * vbx + vaExpY * vaExpY + vbz * vbz;
            double vaSq = vax * vax + vay * vay + vaz * vaz;
            if (!(vaSq >= vaExpSq)) {
               double MIN_CONTACT_DV_SQ = 1.0;
               if (!(vaExpSq - vaSq < 1.0)) {
                  double k = capKImpact(0.5 * snap.massKpg() * (vaExpSq - vaSq), snap);
                  double absX = Math.abs(vbx);
                  double absY = Math.abs(vby);
                  double absZ = Math.abs(vbz);
                  double cpX = 0.0;
                  double cpY = 0.0;
                  double cpZ = 0.0;
                  if (absY >= absX && absY >= absZ) {
                     cpY = vby < 0.0 ? -0.5 : 0.5;
                  } else if (absX >= absZ) {
                     cpX = vbx < 0.0 ? -0.5 : 0.5;
                  } else {
                     cpZ = vbz < 0.0 ? -0.5 : 0.5;
                  }

                  double mag = Math.sqrt(vbx * vbx + vby * vby + vbz * vbz);
                  double dX = mag > 1.0E-9 ? vbx / mag : Double.NaN;
                  double dY = mag > 1.0E-9 ? vby / mag : Double.NaN;
                  double dZ = mag > 1.0E-9 ? vbz / mag : Double.NaN;
                  double tWcpX = snap.posX() + cpX;
                  double tWcpY = snap.posY() + cpY;
                  double tWcpZ = snap.posZ() + cpZ;
                  if (!wasEmbeddedEnqueuedThisTick(serverTick, runtimeId)) {
                     enqueueEmbeddedContact(k, serverTick, levelKey, cpX, cpY, cpZ, runtimeId, snap, dX, dY, dZ, tWcpX, tWcpY, tWcpZ, vBefore, List.of());
                  }

                  enqueueContraptionContact(k, levelKey, cpX, cpY, cpZ, runtimeId, snap);
                  if (snap.posX() != 0.0 || snap.posY() != 0.0) {
                     long bkey = worldBlockKey((int)Math.floor(tWcpX), (int)Math.floor(tWcpY - 0.1), (int)Math.floor(tWcpZ));
                     Map<Long, double[]> wcpMap = new LinkedHashMap<>();
                     wcpMap.put(bkey, new double[]{tWcpX, tWcpY, tWcpZ});
                     enqueueWorldBlockContact(k, levelKey, wcpMap);
                  }
               }
            }
         }
      }
   }

   private static boolean isTerrainContact(Map<Long, double[]> wcpMap, BodySnapshot snap) {
      if (wcpMap != null && !wcpMap.isEmpty() && snap != null) {
         double pvX = snap.posX();
         double pvZ = snap.posZ();

         for (double[] wcp : wcpMap.values()) {
            if (Math.abs(wcp[0] - pvX) < 50.0 && Math.abs(wcp[2] - pvZ) < 50.0) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static void markEmbeddedEnqueued(long serverTick, int runtimeId) {
      if (serverTick != embeddedEnqueueTick) {
         EMBEDDED_ENQUEUED_THIS_TICK.clear();
         embeddedEnqueueTick = serverTick;
      }

      EMBEDDED_ENQUEUED_THIS_TICK.add(runtimeId);
   }

   private static boolean wasEmbeddedEnqueuedThisTick(long serverTick, int runtimeId) {
      // DeferredSublevelDamageQueue keeps the strongest hit per level and body. In protected
      // mode let that queue arbitrate terrain vs. body impacts instead of keeping the first.
      return !ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED && serverTick == embeddedEnqueueTick
         && EMBEDDED_ENQUEUED_THIS_TICK.contains(runtimeId);
   }

   static boolean protectedByStaff(int runtimeId) {
      return dragged.contains(runtimeId);
   }

   static void enqueueSingleBlockImpact(BodySnapshot body, String levelKey, DrivingProtection.Hit hit, double energy, double distance) {
      enqueueSingleBlockImpact(body, levelKey, hit, energy, distance, null);
   }

   static void enqueueSingleBlockImpact(BodySnapshot body, String levelKey, DrivingProtection.Hit hit, double energy,
         double distance, double[] before) {
      // The body consists of one occupied cell. Use the verified terrain overlap point.
      // The sublevel queue arbitrates with any concurrent native contact, never duplicating it.
      enqueueEmbeddedContact(energy, body.serverTick(), levelKey, 0, 0, 0, body.runtimeId(), body,
         hit.dx(), hit.dy(), hit.dz(), body.posX() + distance * hit.dx(), body.posY() + distance * hit.dy(), body.posZ() + distance * hit.dz(), before, List.of());
   }

   static double capKImpact(double kImpact, BodySnapshot snap) {
      if (snap == null) {
         return kImpact;
      } else {
         double bodyMass = snap.massKpg() > 0.0 && Double.isFinite(snap.massKpg()) ? snap.massKpg() : 0.0;
         double maxDv = ImpactRuntimeConfig.SUBLEVEL_MAX_DELTA_V_MS;
         return bodyMass > 0.0 && maxDv > 0.0 ? Math.min(kImpact, 0.5 * bodyMass * maxDv * maxDv) : kImpact;
      }
   }

   private static void enqueueEmbeddedContact(
      double kImpact,
      long serverTick,
      String levelKey,
      double cpX,
      double cpY,
      double cpZ,
      int runtimeId,
      BodySnapshot snap,
      double impactDirX,
      double impactDirY,
      double impactDirZ,
      double terrainWcpX,
      double terrainWcpY,
      double terrainWcpZ,
      double[] before,
      List<io.github.omegau371.trueimpact.physics.LoadCell> surface
   ) {
      if (Double.isFinite(kImpact) && !(kImpact <= GLOBAL_DETECTION_THRESHOLD_J)) {
         if (!Double.isNaN(cpX) && snap != null && runtimeId >= 0) {
            if (!wasEmbeddedEnqueuedThisTick(serverTick, runtimeId)) {
               if (!ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED) markEmbeddedEnqueued(serverTick, runtimeId);
               kImpact = capKImpact(kImpact, snap);

               try {
                  kImpact *= TrueImpactConfig.effectivePhysicsStructureMultiplier();
               } catch (Throwable var50) {
               }

               double comOffX = snap.comValid() ? snap.comX() - (double)snap.plotCenterX() : 0.0;
               double comOffY = snap.comValid() ? snap.comY() - (double)snap.plotCenterY() : 0.0;
               double comOffZ = snap.comValid() ? snap.comZ() - (double)snap.plotCenterZ() : 0.0;
               // Rapier points refer to voxel boundaries. Phase 3A rounds around voxel centres.
               double[] gridOff = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED
                  ? new double[]{cpX - 0.5, cpY - 0.5, cpZ - 0.5}
                  : rotateVecInverse(snap, terrainWcpX - snap.posX(), terrainWcpY - snap.posY(), terrainWcpZ - snap.posZ());
               double plotCpX = comOffX + gridOff[0];
               double plotCpY = comOffY + gridOff[1];
               double plotCpZ = comOffZ + gridOff[2];
               double gridDirX = Double.NaN;
               double gridDirY = Double.NaN;
               double gridDirZ = Double.NaN;
               if (Double.isFinite(impactDirX) && Double.isFinite(impactDirY) && Double.isFinite(impactDirZ)) {
                  double[] gd = rotateVecInverse(snap, impactDirX, impactDirY, impactDirZ);
                  gridDirX = gd[0];
                  gridDirY = gd[1];
                  gridDirZ = gd[2];
               }

               if (ImpactRuntimeConfig.LOG_PHASE3A) {
                  LOGGER.info(
                     "[TI3A-D] enqueue: kImpact={} massKpg={} plotCp=({},{},{}) bodyLocalCp=({},{},{}) comOff=({},{},{}) runtimeId={} plotCenter=({},{},{}) dir=({},{},{}) vis=({},{},{})",
                     new Object[]{
                        String.format("%.2f", kImpact),
                        String.format("%.3f", snap.massKpg()),
                        String.format("%.3f", plotCpX),
                        String.format("%.3f", plotCpY),
                        String.format("%.3f", plotCpZ),
                        String.format("%.3f", cpX),
                        String.format("%.3f", cpY),
                        String.format("%.3f", cpZ),
                        String.format("%.3f", comOffX),
                        String.format("%.3f", comOffY),
                        String.format("%.3f", comOffZ),
                        runtimeId,
                        snap.plotCenterX(),
                        snap.plotCenterY(),
                        snap.plotCenterZ(),
                        String.format("%.3f", impactDirX),
                        String.format("%.3f", impactDirY),
                        String.format("%.3f", impactDirZ),
                        String.format("%.2f", terrainWcpX),
                        String.format("%.2f", terrainWcpY),
                        String.format("%.2f", terrainWcpZ)
                     }
                  );
               }

               DeferredSublevelDamageQueue.enqueue(
                  new DeferredSublevelDamageEvent(
                     serverTick,
                     levelKey,
                     runtimeId,
                     plotCpX,
                     plotCpY,
                     plotCpZ,
                     kImpact,
                     impactDirX,
                     impactDirY,
                     impactDirZ,
                     terrainWcpX,
                     terrainWcpY,
                     terrainWcpZ,
                     gridDirX,
                     gridDirY,
                     gridDirZ,
                     snap.massKpg() > 0.0 && Double.isFinite(snap.massKpg()) ? snap.massKpg() : 0.0,
                     -1,
                     Double.NaN,
                     Double.NaN,
                     Double.NaN,
                     ContactMotion.capture(snap, before), surface
                  )
               );
            }
         }
      }
   }

   private static void enqueueActiveVsActiveContact(
      double kImpact,
      long serverTick,
      String levelKey,
      int runtimeId,
      BodySnapshot snap,
      double cpX,
      double cpY,
      double cpZ,
      double impactDirX,
      double impactDirY,
      double impactDirZ,
      int otherRuntimeId,
      BodySnapshot otherSnap,
      double otherCpX,
      double otherCpY,
      double otherCpZ,
      double[] before
   ) {
      if (Double.isFinite(kImpact) && !(kImpact <= GLOBAL_DETECTION_THRESHOLD_J)) {
         if (!Double.isNaN(cpX) && snap != null && runtimeId >= 0) {
            if (!wasEmbeddedEnqueuedThisTick(serverTick, runtimeId)) {
               if (!ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED) markEmbeddedEnqueued(serverTick, runtimeId);
               kImpact = capKImpact(kImpact, snap);

               try {
                  kImpact *= TrueImpactConfig.effectivePhysicsStructureMultiplier();
               } catch (Throwable var52) {
               }

               double comOffX = snap.comValid() ? snap.comX() - (double)snap.plotCenterX() : 0.0;
               double comOffY = snap.comValid() ? snap.comY() - (double)snap.plotCenterY() : 0.0;
               double comOffZ = snap.comValid() ? snap.comZ() - (double)snap.plotCenterZ() : 0.0;
               double shift = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED ? 0.5 : 0;
               double plotCpX = comOffX + cpX - shift;
               double plotCpY = comOffY + cpY - shift;
               double plotCpZ = comOffZ + cpZ - shift;
               double otherPlotCpX = Double.NaN;
               double otherPlotCpY = Double.NaN;
               double otherPlotCpZ = Double.NaN;
               if (otherSnap != null && !Double.isNaN(otherCpX)) {
                  double oComX = otherSnap.comValid() ? otherSnap.comX() - (double)otherSnap.plotCenterX() : 0.0;
                  double oComY = otherSnap.comValid() ? otherSnap.comY() - (double)otherSnap.plotCenterY() : 0.0;
                  double oComZ = otherSnap.comValid() ? otherSnap.comZ() - (double)otherSnap.plotCenterZ() : 0.0;
                  otherPlotCpX = oComX + otherCpX - shift;
                  otherPlotCpY = oComY + otherCpY - shift;
                  otherPlotCpZ = oComZ + otherCpZ - shift;
               }

               double gridDirX = Double.NaN;
               double gridDirY = Double.NaN;
               double gridDirZ = Double.NaN;
               if (Double.isFinite(impactDirX) && Double.isFinite(impactDirY) && Double.isFinite(impactDirZ)) {
                  double[] gd = rotateVecInverse(snap, impactDirX, impactDirY, impactDirZ);
                  gridDirX = gd[0];
                  gridDirY = gd[1];
                  gridDirZ = gd[2];
               }

               if (ImpactRuntimeConfig.LOG_PHASE3A) {
                  LOGGER.info(
                     "[TI3A-AA] enqueue: kImpact={} runtimeId={} plotCp=({},{},{}) dir=({},{},{})",
                     new Object[]{
                        String.format("%.2f", kImpact),
                        runtimeId,
                        String.format("%.3f", plotCpX),
                        String.format("%.3f", plotCpY),
                        String.format("%.3f", plotCpZ),
                        String.format("%.3f", impactDirX),
                        String.format("%.3f", impactDirY),
                        String.format("%.3f", impactDirZ)
                     }
                  );
               }

               DeferredSublevelDamageQueue.enqueue(
                  new DeferredSublevelDamageEvent(
                     serverTick,
                     levelKey,
                     runtimeId,
                     plotCpX,
                     plotCpY,
                     plotCpZ,
                     kImpact,
                     impactDirX,
                     impactDirY,
                     impactDirZ,
                     Double.NaN,
                     Double.NaN,
                     Double.NaN,
                     gridDirX,
                     gridDirY,
                     gridDirZ,
                     snap.massKpg() > 0.0 && Double.isFinite(snap.massKpg()) ? snap.massKpg() : 0.0,
                     otherRuntimeId,
                     otherPlotCpX,
                     otherPlotCpY,
                     otherPlotCpZ,
                     ContactMotion.capture(snap, before), List.of()
                  )
               );
            }
         }
      }
   }

   private static void enqueueContraptionContact(double kImpact, String levelKey, double cpX, double cpY, double cpZ, int sublevelRuntimeId, BodySnapshot snap) {
      if (Double.isFinite(kImpact) && !(kImpact <= GLOBAL_DETECTION_THRESHOLD_J)) {
         if (ImpactRuntimeConfig.ENABLE_CREATE_INTERACTION) {
            if (ImpactRuntimeConfig.LOG_PHASE4A) {
               LOGGER.info("[TI4A-ENQ] kImpact={} runtimeId={}", String.format("%.2f", kImpact), sublevelRuntimeId);
            }

            double wx = snap != null ? snap.posX() : Double.NaN;
            double wy = snap != null ? snap.posY() : Double.NaN;
            double wz = snap != null ? snap.posZ() : Double.NaN;
            DeferredContraptionDamageQueue.enqueue(new DeferredContraptionDamageEvent(levelKey, wx, wy, wz, kImpact, sublevelRuntimeId, false));
         }
      }
   }

   private static void enqueueWorldBlockContact(double kImpact, String levelKey, Map<Long, double[]> wcpMap) {
      if (Double.isFinite(kImpact) && !(kImpact <= GLOBAL_DETECTION_THRESHOLD_J)) {
         if (wcpMap != null && !wcpMap.isEmpty()) {
            if (ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING) {
               double kPerBlock = kImpact / (double)wcpMap.size();

               for (double[] wcp : wcpMap.values()) {
                  if (ImpactRuntimeConfig.LOG_PATH1) {
                     LOGGER.info(
                        "[TI-P1-ENQ] kPerBlock={} worldCp=({},{},{})",
                        new Object[]{
                           String.format("%.2f", kPerBlock), String.format("%.3f", wcp[0]), String.format("%.3f", wcp[1]), String.format("%.3f", wcp[2])
                        }
                     );
                  }

                  DeferredWorldContactQueue.enqueue(new DeferredWorldContactEvent(levelKey, wcp[0], wcp[1], wcp[2], kPerBlock));
               }
            }
         }
      }
   }

   /** Heaviest body in the tick's snapshot map, or 0 when none is usable. */
   private static double maxSnapshotMass(Map<Integer, BodySnapshot> snaps) {
      double max = 0.0;

      for (BodySnapshot s : snaps.values()) {
         double m = s.massKpg();
         if (Double.isFinite(m) && m > max) {
            max = m;
         }
      }

      return max;
   }

   /**
    * 0.5 * m * |v|^2 for one body, taken straight off its own snapshot; 0.0 when the body's mass or
    * velocity is unusable.
    *
    * <p>This is the gate-opening quantity, and it has to be a body's own speed rather than the narrow-phase
    * kImpact. That value is the difference between pre- and post-collision kinetic energy, and Sable's
    * terrain contacts are near-elastic: speed barely changes, so the delta collapses to ~0 (measured
    * 1.2e-11 ... 1.04e-3 against a 40 J gate) and every real impact died there. A body's speed is
    * restitution-independent, which is the quantity alpha used.
    */
   private static double snapshotSpeedEnergyJ(BodySnapshot snap) {
      if (snap == null || !snap.velocityReadValid()) {
         return 0.0;
      }

      double m = snap.massKpg();
      double vx = snap.linVelX();
      double vy = snap.linVelY();
      double vz = snap.linVelZ();
      double vSq = vx * vx + vy * vy + vz * vz;
      return Double.isFinite(m) && m > 0.0 && Double.isFinite(vSq) ? 0.5 * m * vSq : 0.0;
   }

   /** Fastest body in the tick's snapshot map by 0.5*m*v^2, or 0.0 when none is usable. */
   private static double maxSnapshotSpeedEnergyJ(Map<Integer, BodySnapshot> snaps) {
      double max = 0.0;

      for (BodySnapshot s : snaps.values()) {
         double e = snapshotSpeedEnergyJ(s);
         if (e > max) {
            max = e;
         }
      }

      return max;
   }

   /**
    * Dispatches one damage event per contact block.
    *
    * <p>Energy comes from the contact speed (0.5 * m * v^2) whenever a striker mass is available, NOT from
    * totalEnergyJ. The narrow-phase value that feeds totalEnergyJ is a pre/post kinetic-energy delta, and
    * Sable's terrain contacts are near-elastic — speed barely changes, so the delta collapses to ~0 and
    * every impact died at the 40 J gate. Contact speed is independent of restitution, which is what alpha
    * used. totalEnergyJ stays as the fallback for callers with no mass.
    */
   private static void enqueueFromRegistry(
      double totalEnergyJ,
      double strikerMassKpg,
      long serverTick,
      String levelKey,
      double dirX,
      double dirY,
      double dirZ,
      double normalX,
      double normalY,
      double normalZ,
      double tangentialSpeedMs
   ) {
      List<TrueImpactBlockCallbackRegistry.BlockContact> contacts = TrueImpactBlockCallbackRegistry.snapshotAndClear();
      double worldMult = 1.0;

      try {
         worldMult = TrueImpactConfig.effectiveWorldBlockMultiplier();
      } catch (Throwable var33) {
      }

      if (!contacts.isEmpty()) {
         double MIN_CONTACT_SPEED_MS = 1.0;
         double sumSpeedSq = 0.0;

         for (TrueImpactBlockCallbackRegistry.BlockContact c : contacts) {
            double s = c.speed();
            if (Double.isFinite(s) && s >= 1.0) {
               sumSpeedSq += s * s;
            }
         }

         boolean energyFromSpeed = Double.isFinite(strikerMassKpg) && strikerMassKpg > 0.0;
         if (!(sumSpeedSq <= 0.0) || energyFromSpeed) {
            for (TrueImpactBlockCallbackRegistry.BlockContact cx : contacts) {
               double s = cx.speed();
               if (Double.isFinite(s) && !(s < 1.0)) {
                  double energyPerBlock = energyFromSpeed
                     ? 0.5 * strikerMassKpg * s * s * worldMult
                     : totalEnergyJ * worldMult * (s * s / sumSpeedSq);
                  MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(cx.blockId());
                  DeferredDamageQueue.enqueue(
                     new DeferredDamageEvent(
                        serverTick,
                        levelKey,
                        cx.blockId(),
                        cx.posX(),
                        cx.posY(),
                        cx.posZ(),
                        mc,
                        energyPerBlock,
                        MaterialThresholdProfile.threshold(mc) * MaterialThresholdProfile.breakMultiplier(mc),
                        VictimInfo.Source.CALLBACK_BLOCK_POS,
                        VictimInfo.Confidence.APPROX,
                        dirX,
                        dirY,
                        dirZ,
                        normalX,
                        normalY,
                        normalZ,
                        tangentialSpeedMs
                     )
                  );
               }
            }
         }
      } else {
         VictimInfo fallback = SableVictimCapture.hasCaptureThisTick() ? SableVictimCapture.buildWorldVictimInfo() : VictimInfo.worldContactNoCallback();
         if (fallback.kind() == VictimInfo.Kind.WORLD_BLOCK) {
            DeferredDamageQueue.enqueue(
               new DeferredDamageEvent(
                  serverTick,
                  levelKey,
                  fallback.blockId(),
                  fallback.posX(),
                  fallback.posY(),
                  fallback.posZ(),
                  fallback.materialClass(),
                  totalEnergyJ * worldMult,
                  MaterialThresholdProfile.threshold(fallback.materialClass()) * MaterialThresholdProfile.breakMultiplier(fallback.materialClass()),
                  fallback.source(),
                  fallback.confidence(),
                  dirX,
                  dirY,
                  dirZ,
                  normalX,
                  normalY,
                  normalZ,
                  tangentialSpeedMs
               )
            );
         }
      }
   }

   private record WorldBlock(int x, int y, int z) {}
   private record TerrainPoint(double cx, double cy, double cz, double wx, double wy, double wz,
         DrivingProtection.Hit hit, double energy) {}

   /** A manifold repeats points and forces. Budget the strongest impact once per body and tick. */
   private static final class TerrainHits {
      final BodySnapshot body;
      final Map<WorldBlock, TerrainPoint> blocks = new LinkedHashMap<>();
      TerrainPoint strongest;
      int footprint;

      TerrainHits(BodySnapshot body) {
         this.body = body;
      }

      void add(double[] data, int cp, int wp, DrivingProtection.Hit hit, double energy) {
         double x = data[wp], y = data[wp + 1], z = data[wp + 2];
         // Sample just inside the struck face. A fixed downward offset misses walls and ceilings.
         WorldBlock block = new WorldBlock((int)Math.floor(x + 0.1 * hit.dx()),
            (int)Math.floor(y + 0.1 * hit.dy()), (int)Math.floor(z + 0.1 * hit.dz()));
         add(block, new TerrainPoint(data[cp], data[cp + 1], data[cp + 2], x, y, z, hit, energy));
      }

      void add(WorldBlock block, TerrainPoint point) {
         TerrainPoint old = blocks.get(block);
         if (old != null && old.energy >= point.energy) return;
         blocks.put(block, point);
         if (strongest == null || strongest.energy < point.energy) strongest = point;
      }

      void dispatch(long tick, String level, int rawCount, double[] before, int limit, FloorLookup floors) {
         TerrainPoint p = strongest;
         if (p.energy <= GLOBAL_DETECTION_THRESHOLD_J) return;
         FlatPatch.Loads loads = null;
         if (floors != null && p.hit.dy() < -.9999 && FlatPatch.eligible(body, before)) {
            var patch = floors.sample(body, (int)Math.floor(p.wy - .1));
            if (patch != null) loads = patch.resolve(body, before, limit);
         }
         if (loads != null) {
            // Pick a measured cell for feedback and material queries. The whole patch shares
            // one impact, including for disconnected supports with no contact under the COM.
            var floor = loads.ground().getFirst();
            double cx = floor.otherX() + .5 - body.comX();
            double cy = floor.otherY() + .001 - body.comY();
            double cz = floor.otherZ() + .5 - body.comZ();
            p = new TerrainPoint(cx, cy, cz, floor.x()+.5, floor.y()+1, floor.z()+.5, p.hit, p.energy);
         }
         enqueueEmbeddedContact(p.energy, tick, level, p.cx, p.cy, p.cz, body.runtimeId(), body,
            p.hit.dx(), p.hit.dy(), p.hit.dz(), p.wx, p.wy, p.wz, before, loads == null ? List.of() : loads.plate());
         ContraptionContact.enqueueContact(level, body, p.wx, p.wy, p.wz, p.hit.dx(), p.hit.dy(), p.hit.dz(), p.energy);

         VictimInfo sample = SableVictimCapture.buildWorldVictimInfo();
         double worldMult = 1;
         try {
            worldMult = TrueImpactConfig.effectiveWorldBlockMultiplier();
         } catch (IllegalStateException | LinkageError ignored) {
            // Config unavailable during early startup.
         }
         if (loads != null) {
            for (var cell : loads.ground()) {
               applyTerrain(tick, level, rawCount, sample, worldMult, new WorldBlock(cell.x(), cell.y(), cell.z()),
                  p, p.energy * cell.fraction(), new DeferredDamageEvent.PlotFace(cell.otherX(), cell.otherY(), cell.otherZ()));
            }
         } else {
            for (var entry : blocks.entrySet()) {
               var point = entry.getValue();
               applyTerrain(tick, level, rawCount, sample, worldMult, entry.getKey(), point,
                  point.energy / Math.max(blocks.size(), footprint), null);
            }
         }
      }

      private void applyTerrain(long tick, String level, int rawCount, VictimInfo sample,
                                double worldMult, WorldBlock b, TerrainPoint point, double energy,
                                DeferredDamageEvent.PlotFace face) {
         // Registry speeds include tangential movement and have no body ID. Only use the
         // callback for block identity, and never apply another body's energy at that position.
         var callback = TrueImpactBlockCallbackRegistry.at(b.x, b.y, b.z);
         VictimInfo victim;
         if (callback != null) {
            victim = VictimInfo.worldBlock(callback.blockId(), b.x, b.y, b.z,
               VictimInfo.Confidence.APPROX, VictimInfo.Source.CALLBACK_BLOCK_POS);
         } else if (sample.kind() == VictimInfo.Kind.WORLD_BLOCK
               && ((sample.posX() == b.x && sample.posY() == b.y && sample.posZ() == b.z)
                  || (rawCount == 1 && sample.source() == VictimInfo.Source.CONTACT_POINT_SAMPLE))) {
            victim = sample;
         } else {
            // Server-side lookup uses floor(y - 0.1). A block centre preserves this face's
            // selection without carrying a global callback or reading world state here.
            DeferredWorldContactQueue.enqueue(new DeferredWorldContactEvent(level,
               b.x + 0.5, b.y + 0.5, b.z + 0.5, energy, body.runtimeId()));
            return;
         }

         var h = point.hit;
         var mc = victim.materialClass();
         DeferredDamageQueue.enqueue(new DeferredDamageEvent(tick, level, victim.blockId(),
            victim.posX(), victim.posY(), victim.posZ(), mc, energy * worldMult,
            MaterialThresholdProfile.threshold(mc) * MaterialThresholdProfile.breakMultiplier(mc),
            victim.source(), victim.confidence(), h.dx(), h.dy(), h.dz(), -h.dx(), -h.dy(), -h.dz(), h.tangentialSpeed(), face), body.runtimeId());
      }
   }

   private static final class PairAccum {
      final int idA;
      final int idB;
      double sumForce;
      int contactCount;
      double sumImpulseNorm;
      double massA;
      double massB;
      boolean massValid;
      boolean contactGeomValid = false;
      double cpAx = Double.NaN;
      double cpAy = Double.NaN;
      double cpAz = Double.NaN;
      double cpBx = Double.NaN;
      double cpBy = Double.NaN;
      double cpBz = Double.NaN;
      double impDirAx = Double.NaN;
      double impDirAy = Double.NaN;
      double impDirAz = Double.NaN;
      double impDirBx = Double.NaN;
      double impDirBy = Double.NaN;
      double impDirBz = Double.NaN;
      double vRelSq = 0.0;
      BodySnapshot snapARef = null;
      BodySnapshot snapBRef = null;

      PairAccum(int idA, int idB) {
         this.idA = idA;
         this.idB = idB;
      }
   }

   public static record RuntimeStats(
      long totalProcessCalls,
      long totalRawContactsSeen,
      long totalImpactRecordsCreated,
      long lastTick,
      int lastRecordCount,
      int lastActiveImpactCount,
      int lastSustainedCount,
      long lastNonZeroRecordTick,
      int lastNonZeroRecordCount,
      int lastNonZeroActiveImpactCount,
      int lastNonZeroSustainedCount,
      ImpactMetrics lastRecordMetrics,
      ImpactMetrics lastActiveImpactMetrics,
      SableImpactCapture.T8Stats t8Stats,
      VictimInfo lastVictimInfo,
      boolean worldContactSeenLastTick,
      double worldKImpactLastTick,
      int worldActiveIdLastTick,
      boolean worldHasPostVelLastTick,
      boolean worldHasStartVelLastTick,
      SableImpactCapture.WorldKImpactStatus worldKImpactStatusLastTick
   ) {
   }

   public static record T8Stats(int sampleCount, double lastRatio, double minRatio, double maxRatio, double averageRatio, double p50Ratio) {
      public boolean hasSamples() {
         return this.sampleCount > 0;
      }
   }

   public static enum WorldKImpactStatus {
      OK,
      NO_ACTIVE_SNAPSHOT,
      NO_POST_VEL,
      NO_START_VEL,
      NON_FINITE,
      NOT_SEEN;
   }
}
