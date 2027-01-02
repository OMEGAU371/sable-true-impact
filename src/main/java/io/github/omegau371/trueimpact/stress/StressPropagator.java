package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.glue.GlueRule;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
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

   private static final class Pending {
      final int x, y, z;
      double stress, relief;
      Pending(int x, int y, int z, double stress) {
         this.x=x; this.y=y; this.z=z; this.stress=stress;
      }
   }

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
      return propagateWithWork(lx, ly, lz, kImpactJ, sampler, maxRadius, impactDx, impactDy, impactDz).stream()
         .map(c -> new FractureCandidate(c.lx(), c.ly(), c.lz())).toList();
   }

   // The visual energy of a secondary fracture is the local work deducted before propagation.
   record FractureWork(int lx, int ly, int lz, double joules, double incidentJ) {}

   static List<FractureWork> propagateWithWork(int lx, int ly, int lz, double kImpactJ, BlockSampler sampler,
                                               int maxRadius, double impactDx, double impactDy, double impactDz) {
      return propagateWithWork(lx,ly,lz,kImpactJ,sampler,maxRadius,impactDx,impactDy,impactDz,null);
   }

   static List<FractureWork> propagateWithWork(int lx, int ly, int lz, double kImpactJ, BlockSampler sampler,
                                               int maxRadius, double impactDx, double impactDy, double impactDz,
                                               JointReinforcement glue) {
      if (!(kImpactJ > 0) || !Double.isFinite(kImpactJ) || maxRadius <= 0) return List.of();
      boolean crash = isCrashImpact(kImpactJ);
      double length = Math.hypot(Math.hypot(impactDx,impactDy),impactDz);
      double[] direction = new double[6], weights = new double[6];
      var materials = glue == null ? null : new MaterialThresholdProfile.MaterialClass[6];
      for (int i=0;i<6;i++) {
         direction[i] = length > 0.001 && Double.isFinite(length)
            ? directionWeight(DIRS[i],impactDx/length,impactDy/length,impactDz/length) : 1;
      }
      var visited = new LongOpenHashSet();
      var front = new Long2ObjectLinkedOpenHashMap<Pending>();
      var next = new Long2ObjectLinkedOpenHashMap<Pending>();
      List<FractureWork> candidates = new ArrayList<>();
      long seed = pack(lx,ly,lz);
      front.put(seed,new Pending(lx,ly,lz,effectiveSeed(kImpactJ)));
      // Each frontier receives a complete round before testing thresholds. A cell can
      // receive work from two parents but never send the same work down two branches.
      for (int depth=0; !front.isEmpty() && depth<=maxRadius; depth++) {
         visited.addAll(front.keySet());
         for (Pending cur : front.values()) {
            double work = cur.stress;
            if (work < MIN_STRESS_J) continue;
            int faces = 0;
            double sum = 0;
            for (int i=0;i<6;i++) {
               int[] d = DIRS[i];
               int x = cur.x+d[0], y = cur.y+d[1], z = cur.z+d[2];
               var material = sampler.classify(x,y,z);
               weights[i] = 0;
               if (material == null) continue;
               faces++;
               if (visited.contains(pack(x,y,z))) continue;
               weights[i] = direction[i] * transmissionFactor(material);
               if (materials != null) materials[i] = material;
               sum += direction[i];
            }
            var source = depth > 0 || glue != null ? sampler.classify(cur.x,cur.y,cur.z) : null;
            if (depth > 0) {
               if (source == null) continue;
               double bare = MaterialThresholdProfile.threshold(source) * stressLimitMultiplier(source)
                  * vulnerabilityMultiplier(faces);
               double cost = JointReinforcement.fractureCost(bare, work, cur.relief);
               if (cost > 0 && work > cost && (source == MaterialThresholdProfile.MaterialClass.BRITTLE
                     || faces <= 1 || crash && faces <= 4)
                     && (glue == null || !glue.protectedAt(cur.x,cur.y,cur.z,GlueRule.SHOCK,work))) {
                  candidates.add(new FractureWork(cur.x,cur.y,cur.z,cost,work));
                  work -= cost;
               }
            }
            if (depth == maxRadius || sum <= 0) continue;
            for (int i=0;i<6;i++) {
               double transmitted = work * weights[i] / Math.max(1,sum);
               if (!(transmitted > 0)) continue;
               int[] d = DIRS[i];
               int x = cur.x+d[0], y = cur.y+d[1], z = cur.z+d[2];
               long key = pack(x,y,z);
               Pending target = next.get(key);
               if (target == null) {
                  target = new Pending(x,y,z,0);
                  next.put(key,target);
               }
               target.stress += transmitted;
               // The seed may already have been removed. Never resurrect its vanished seams.
               if (glue != null && source != null) {
                  double gain = glue.impact(cur.x,cur.y,cur.z,i,source,materials[i]);
                  target.relief += JointReinforcement.relief(transmitted,gain);
               }
            }
         }
         front.clear();
         var swap = front; front = next; next = swap;
      }
      return candidates;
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
