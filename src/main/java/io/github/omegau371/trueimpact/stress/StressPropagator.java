package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class StressPropagator {
   public static final int DEFAULT_MAX_RADIUS = 5;
   public static final double STRESS_SEED_CAP_J = 120.0;
   public static final double CRASH_FRACTURE_TRIGGER_J = 800.0;
   public static final double CRASH_SEED_CAP_J = 480.0;
   static final double MIN_STRESS_J = 0.5;
   static final int[][] DIRS = new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

   private StressPropagator() {
   }

   private record Pending(int x, int y, int z, double stress) {}

   static double transmissionFactor(MaterialThresholdProfile.MaterialClass mc) {
      return switch (mc) {
         case SOFT_SOIL -> 0.1;
         case BRITTLE -> 0.8;
         case WOOD -> 0.5;
         case STONE -> 0.6;
         case METAL -> 0.75;
         case HIGH_STRENGTH -> 0.85;
         case GENERIC -> 0.55;
      };
   }

   static double stressLimitMultiplier(MaterialThresholdProfile.MaterialClass mc) {
      return switch (mc) {
         case SOFT_SOIL -> 3.0;
         case BRITTLE -> 0.5;
         case WOOD -> 1.5;
         case STONE -> 2.0;
         case METAL -> 3.0;
         case HIGH_STRENGTH -> 5.0;
         case GENERIC -> 1.8;
      };
   }

   static double vulnerabilityMultiplier(int solidNeighbors) {
      return switch (solidNeighbors) {
         case 1 -> 0.35;
         case 2 -> 0.8;
         case 3 -> 0.9;
         case 4 -> 1.0;
         case 5 -> 1.0;
         case 6 -> 1.0;
         default -> 1.0;
      };
   }

   static double directionWeight(int[] d, double impactDx, double impactDy, double impactDz) {
      double cos = (double)d[0] * impactDx + (double)d[1] * impactDy + (double)d[2] * impactDz;
      return cos > 0.0 ? 0.2 + 0.8 * cos : 0.2 * (1.0 + cos);
   }

   public static List<StressPropagator.FractureCandidate> propagate(
      int lx, int ly, int lz, double kImpactJ, StressPropagator.BlockSampler sampler, int maxRadius
   ) {
      return propagate(lx, ly, lz, kImpactJ, sampler, maxRadius, 0.0, 0.0, 0.0);
   }

   static double effectiveSeed(double kImpactJ) {
      return Math.min(kImpactJ, isCrashImpact(kImpactJ) ? 480.0 : 120.0);
   }

   static boolean isCrashImpact(double kImpactJ) {
      return kImpactJ >= 800.0;
   }

   public static List<StressPropagator.FractureCandidate> propagate(
      int lx, int ly, int lz, double kImpactJ, StressPropagator.BlockSampler sampler, int maxRadius, double impactDx, double impactDy, double impactDz
   ) {
      boolean crash = isCrashImpact(kImpactJ);
      kImpactJ = effectiveSeed(kImpactJ);
      if (!(kImpactJ <= 0.0) && maxRadius > 0) {
         boolean hasDir = impactDx * impactDx + impactDy * impactDy + impactDz * impactDz > 0.001;
         // The first admitted path owns the stress for each packed key. Keep that
         // value with the full coordinates so the queue never has to unpack them.
         var visited = new LongOpenHashSet();
         var queue = new ArrayDeque<Pending>();

         for (int[] d : DIRS) {
            int nx = lx + d[0];
            int ny = ly + d[1];
            int nz = lz + d[2];
            MaterialThresholdProfile.MaterialClass mc = sampler.classify(nx, ny, nz);
            if (mc != null) {
               double dirW = hasDir ? directionWeight(d, impactDx, impactDy, impactDz) : 1.0;
               double s = kImpactJ * transmissionFactor(mc) * dirW;
               if (!(s < MIN_STRESS_J) && visited.add(pack(nx, ny, nz))) {
                  queue.add(new Pending(nx, ny, nz, s));
               }
            }
         }

         List<StressPropagator.FractureCandidate> candidates = new ArrayList<>();

         while (!queue.isEmpty()) {
            Pending cur = queue.remove();
            int cx = cur.x;
            int cy = cur.y;
            int cz = cur.z;
            double stress = cur.stress;
            MaterialThresholdProfile.MaterialClass mc = sampler.classify(cx, cy, cz);
            if (mc != null) {
               int solidNeighbors = 0;

               for (int[] nd : DIRS) {
                  if (sampler.classify(cx + nd[0], cy + nd[1], cz + nd[2]) != null) {
                     solidNeighbors++;
                  }
               }

               double effectiveLimit = MaterialThresholdProfile.threshold(mc) * stressLimitMultiplier(mc) * vulnerabilityMultiplier(solidNeighbors);
               boolean fractureEligible = mc == MaterialThresholdProfile.MaterialClass.BRITTLE || solidNeighbors <= 1 || crash && solidNeighbors <= 4;
               if (fractureEligible && stress > effectiveLimit) {
                  candidates.add(new StressPropagator.FractureCandidate(cx, cy, cz));
               } else {
                  int dx = cx - lx;
                  int dy = cy - ly;
                  int dz = cz - lz;
                  if (dx * dx + dy * dy + dz * dz < maxRadius * maxRadius) {
                     for (int[] dxx : DIRS) {
                        int nx = cx + dxx[0];
                        int ny = cy + dxx[1];
                        int nz = cz + dxx[2];
                        long nKey = pack(nx, ny, nz);
                        if (!visited.contains(nKey)) {
                           MaterialThresholdProfile.MaterialClass nmc = sampler.classify(nx, ny, nz);
                           if (nmc != null) {
                              double dirW = hasDir ? directionWeight(dxx, impactDx, impactDy, impactDz) : 1.0;
                              double nStress = stress * transmissionFactor(nmc) * dirW;
                              if (!(nStress < MIN_STRESS_J)) {
                                 visited.add(nKey);
                                 queue.add(new Pending(nx, ny, nz, nStress));
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         return candidates;
      } else {
         return List.of();
      }
   }

   static long pack(int x, int y, int z) {
      return (long)(x & 1048575) | (long)(y & 1048575) << 20 | (long)(z & 1048575) << 40;
   }

   @FunctionalInterface
   public interface BlockSampler {
      MaterialThresholdProfile.MaterialClass classify(int var1, int var2, int var3);
   }

   public static record FractureCandidate(int lx, int ly, int lz) {
   }
}
