package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import io.github.omegau371.trueimpact.physics.LoadCell;

/** Bounded approximation of load paths in a face-connected voxel frame. */
public final class StructuralShock {
   public static final double MIN_CRASH_SPEED_MS = 9.0;
   public static final double MIN_CRASH_ENERGY_J = 1200.0;
   public static final int MIN_STRUCTURE_BLOCKS = 12;
   public static final int MAX_SCAN_CELLS = 8192;
   public static final int MAX_BREAKS_PER_SHOCK = 420;
   private static final int[][] DIRS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

   private StructuralShock() {}

   /** Pure-data voxel descriptor used by both live server execution and headless unit tests. */
   public record Cell(int lx, int ly, int lz, MaterialClass material, boolean fullCube, double breakThresholdJ, int axisMask, Object kind) {
      public Cell(int x, int y, int z, MaterialClass material, boolean full, double threshold, int axis) {
         this(x,y,z,material,full,threshold,axis,material);
      }
      public Cell(int x, int y, int z, MaterialClass material, boolean full, double threshold) {
         this(x,y,z,material,full,threshold,0);
      }
   }

   /** Project the pre-solver velocity at contact onto the world-space impact normal. */
   public static double effectiveCrashSpeed(DeferredSublevelDamageEvent event) {
      var m = event.motion();
      double x = event.impactDirX(), y = event.impactDirY(), z = event.impactDirZ();
      double length = Math.sqrt(x*x + y*y + z*z);
      if (m == null || !(length > 1e-8)) return 0;
      var v = m.at(event.visX(), event.visY(), event.visZ());
      return Math.abs(v.x()*x + v.y()*y + v.z()*z) / length;
   }

   public static boolean qualifies(double speed, double work) {
      return Double.isFinite(speed) && Double.isFinite(work)
         && speed >= MIN_CRASH_SPEED_MS && work >= MIN_CRASH_ENERGY_J;
   }

   public static double soilReaction(double work, double confinement) {
      // Allow loose soil to yield. More surrounding material limits how far it can move.
      return work * (0.12 + 0.88 * Math.clamp(confinement, 0.0, 1.0));
   }

   private static final class Node {
      final Cell cell;
      int depth = -1;
      double load = 1;
      Node(Cell cell) { this.cell = cell; }
   }

   private static long key(Cell c) {
      return StressPropagator.pack(c.lx(), c.ly(), c.lz());
   }

   private static Node adjacent(Long2ObjectOpenHashMap<Node> map, Cell c, int[] d) {
      return map.get(StressPropagator.pack(c.lx()+d[0], c.ly()+d[1], c.lz()+d[2]));
   }

   static List<Cell> selectFailures(List<Cell> cells, int x, int y, int z,
                                    double speed, double work, double scale) {
      return selectFailures(cells, x, y, z, speed, work, scale, List.of());
   }

   static List<Cell> selectFailures(List<Cell> cells, int x, int y, int z,
                                    double speed, double work, double scale, List<LoadCell> contacts) {
      if (!qualifies(speed, work) || !(scale > 0) || !Double.isFinite(scale)
            || cells.size() < MIN_STRUCTURE_BLOCKS || cells.size() > MAX_SCAN_CELLS) return List.of();
      var map = new Long2ObjectOpenHashMap<Node>(cells.size());
      for (Cell c : cells) map.put(key(c), new Node(c));
      var queue = new ArrayList<Node>();
      if (contacts.isEmpty()) {
         Node hit = map.get(StressPropagator.pack(x,y,z));
         if (hit != null) { hit.depth = 0; queue.add(hit); }
      }
      for (var hit : contacts) {
         Node n = map.get(StressPropagator.pack(hit.x(),hit.y(),hit.z()));
         if (n != null && n.depth < 0 && hit.fraction() > 0) { n.depth = 0; queue.add(n); }
      }
      for (int i = 0; i < queue.size(); i++) {
         Node n = queue.get(i);
         for (int[] d : DIRS) {
            Node next = adjacent(map,n.cell,d);
            if (next != null && next.depth < 0) {
               next.depth = n.depth + 1;
               queue.add(next);
            }
         }
      }
      if (queue.size() < MIN_STRUCTURE_BLOCKS) return List.of();

      // Return each voxel's inertial load through all equally short support paths.
      // Splitting paths unloads parallel supports. A single joint carries its entire branch.
      record Candidate(Cell cell, double stress, double cost) {}
      var failures = new ArrayList<Candidate>();
      double budget = work * Math.min(60, scale);
      double drive = Math.min(budget / queue.size(), 0.5 * speed * speed * scale);
      Node[] parents = new Node[6];
      for (int i = queue.size()-1; i >= 0; i--) {
         Node n = queue.get(i);
         Cell c = n.cell;
         int count = 0, mask = 0, fibres = 0, matching = 0;
         for (int k = 0; k < 6; k++) {
            Node neighbor = adjacent(map,c,DIRS[k]);
            if (neighbor == null) continue;
            mask |= 1 << k;
            if (neighbor.cell.kind() == c.kind()) matching++;
            if (neighbor.cell.axisMask() == c.axisMask()) fibres |= 1 << k;
            if (neighbor.depth < n.depth) parents[count++] = neighbor;
         }
         for (int k = 0; k < count; k++) parents[k].load += n.load / count;
         int degree = Integer.bitCount(mask);
         boolean straight = mask == 3 || mask == 12 || mask == 48;
         double section = !c.fullCube() ? 0.42 : straight ? 5.0 : degree >= 5 ? 2.6 : 1.0;
         // Continuous log fibres carry load along their axis even when planks meet the sides.
         if (c.axisMask() != 0) {
            boolean continuous = (fibres & c.axisMask()) == c.axisMask();
            section = continuous ? 7.0 : 0.65;
         }
         // A tile inside a continuous unsupported panel can drop with its neighbours.
         boolean panel = mask == 15 || mask == 51 || mask == 60;
         if (panel && c.material() != MaterialClass.BRITTLE) section = 2.2;
         double cost = c.breakThresholdJ() * section * BondStrength.factor(degree,matching);
         if (!(cost > 0) || !Double.isFinite(cost)) continue;
         double concentration = Math.sqrt(Math.min(16, n.load) / Math.max(1,count));
         double stress = drive * concentration / ((1 + 0.055*n.depth) * cost);
         if (stress >= 1) failures.add(new Candidate(c,stress,cost));
      }
      failures.sort(Comparator.comparingDouble(Candidate::stress).reversed());
      List<Cell> result = new ArrayList<>();
      for (Candidate f : failures) {
         if (f.cost > budget) continue;
         budget -= f.cost;
         result.add(f.cell);
         if (result.size() == MAX_BREAKS_PER_SHOCK) break;
      }
      return result;
   }
}
