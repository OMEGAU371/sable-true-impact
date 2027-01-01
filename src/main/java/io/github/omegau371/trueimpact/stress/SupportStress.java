package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Quasi-static self-weight estimate in the local coordinates of a rigid body.
 * No contacts means free fall, not an infinitely long cantilever. Each connected
 * component has its own reactions. The three pairs of section sweeps share scratch
 * space and do not enumerate the empty volume or walk the graph once per cut.
 */
public final class SupportStress {
   public static final int MAX_CELLS = 4096;

   // Equivalent deformations for comparing static loads with TI's fracture energy.
   // These calibrate the game model, not elapsed work. Never integrate them per tick.
   private static final double COMPRESSION_M = 0.035;
   private static final double TENSION_M = 0.065;
   private static final double SHEAR_M = 0.055;
   private static final double BENDING_RAD = 0.32;
   private static final double RELATIVE_TIE = 0.001;

   private SupportStress() {}

   public enum Mode { COMPRESSION, TENSION, SHEAR, BENDING }

   /** Capacity includes the occupied fraction of the block, as in the static scan. */
   public record Cell(int x, int y, int z, double mass, double capacityJ, MaterialClass material,
                      boolean support, double contactFraction, JointShape shape) {
      public Cell(int x, int y, int z, double mass, double capacityJ, MaterialClass material,
                  boolean support, double contactFraction) {
         this(x, y, z, mass, capacityJ, material, support, contactFraction, JointShape.FULL);
      }

      public Cell(int x, int y, int z, double mass, double capacityJ, MaterialClass material, boolean support) {
         this(x, y, z, mass, capacityJ, material, support, support ? 1.0 : 0.0);
      }

      private int at(int axis) {
         return axis == 0 ? x : axis == 1 ? y : z;
      }
   }

   /** Force and moment refer to the whole selected section. Ground reactions have no other cell. */
   public record Peak(Cell cell, Mode mode, double ratio, double loadN, double momentNm,
                      double capacityJ, int supports, Cell other) {
      public Peak(Cell cell, Mode mode, double ratio, double loadN, double momentNm,
                  double capacityJ, int supports) {
         this(cell, mode, ratio, loadN, momentNm, capacityJ, supports, null);
      }
   }

   /**
    * One supported interface, oriented along positive X/Y/Z (0/1/2).
    * Force and moment are section totals. Demand and capacity are equivalent
    * energies of this face in its governing mode. They are never spent per tick.
    */
   public record Joint(Cell low, Cell high, Cell weak, int axis, Mode mode, double area, double sectionArea,
                       double loadN, double momentNm, double capacityJ, double unscaledDemandJ, double damageScale) {
      public double demandJ() { return unscaledDemandJ * damageScale; }
      public double ratio() { return rawRatio() * damageScale; }
      private double rawRatio() { return unscaledDemandJ / capacityJ; }
   }

   /** Critical is null when the ground contact governs or there is no load. */
   public record Snapshot(Peak peak, List<Joint> joints, Joint critical, int unsupportedCells) {
      public Snapshot { joints = List.copyOf(joints); }
   }

   /** Supply a material-limited gain for tension, bending and shear. No compression gain. */
   @FunctionalInterface
   public interface Reinforcement {
      double factor(Cell low, Cell high, int axis);

      /** Damage-only filter. A protected endpoint still carries load and transfers it to its neighbours. */
      default boolean protects(Cell cell) { return false; }
   }

   /** Gravity is the world acceleration transformed into the body's local frame, in m/s². */
   public static Peak solve(List<Cell> cells, double gravityX, double gravityY, double gravityZ) {
      return solve(cells, gravityX, gravityY, gravityZ, 1.0);
   }

   /** The scale only locates the overload threshold for ties. Peak.ratio is always unscaled. */
   public static Peak solve(List<Cell> cells, double gravityX, double gravityY, double gravityZ,
                            double damageScale) {
      return solve(cells, gravityX, gravityY, gravityZ, damageScale, null);
   }

   public static Peak solve(List<Cell> cells, double gravityX, double gravityY, double gravityZ,
                            double damageScale, Reinforcement reinforcement) {
      return run(cells, gravityX, gravityY, gravityZ, damageScale, reinforcement, null);
   }

   public static Snapshot sample(List<Cell> cells, double gravityX, double gravityY, double gravityZ,
                                 double damageScale) {
      return sample(cells, gravityX, gravityY, gravityZ, damageScale, null);
   }

   public static Snapshot sample(List<Cell> cells, double gravityX, double gravityY, double gravityZ,
                                 double damageScale, Reinforcement reinforcement) {
      Samples out = new Samples();
      Peak peak = run(cells, gravityX, gravityY, gravityZ, damageScale, reinforcement, out);
      return out.finish(peak);
   }

   private static Peak run(List<Cell> cells, double gravityX, double gravityY, double gravityZ,
                           double damageScale, Reinforcement reinforcement, Samples out) {
      if (cells == null || cells.isEmpty() || cells.size() > MAX_CELLS) return null;
      if (!Double.isFinite(damageScale) || damageScale < 0) return null;
      double g = Math.hypot(Math.hypot(gravityX, gravityY), gravityZ);
      if (!(g > 0.0) || !Double.isFinite(g)) return null;
      boolean anySupport = false;
      for (Cell c : cells) {
         if (c == null || c.material == null || c.shape == null || !(c.capacityJ > 0)
               || c.mass < 0 || !Double.isFinite(c.mass)
               || !(c.contactFraction >= 0 && c.contactFraction <= 1)
               || (c.support && c.contactFraction == 0)) return null;
         anySupport |= c.support;
      }
      if (!anySupport) {
         if (out != null) out.unsupported = cells.size();
         return null;
      }
      Model model = new Model(cells.toArray(Cell[]::new), new double[]{gravityX, gravityY, gravityZ}, g, damageScale);
      if (!model.buildGraph(reinforcement) || !model.reactions()) return null;
      if (out != null) out.start(model);
      Sections sections = new Sections(model);
      for (int axis = 0; axis < 3; axis++) {
         sections.sweep(axis, 1, out);
         sections.sweep(axis, -1, out);
      }
      return model.peak;
   }

   // Optional per-face storage, absent from periodic damage scans. Index by the
   // lesser endpoint and axis so the reverse sweep never doubles a load.
   private static final class Samples {
      Joint[] joints;
      int[] order;
      int critical = -1;
      int unsupported;

      void start(Model model) {
         joints = new Joint[3*model.n];
         order = model.order[0];
         for (int n : model.supports) if (n == 0) unsupported++;
      }

      Snapshot finish(Peak peak) {
         if (joints == null) return new Snapshot(null, List.of(), null, unsupported);
         List<Joint> ordered = new ArrayList<>();
         for (int i : order) for (int axis = 0; axis < 3; axis++) {
            Joint j = joints[3*i+axis];
            if (j != null) ordered.add(j);
         }
         return new Snapshot(peak, ordered, critical < 0 ? null : joints[critical], unsupported);
      }
   }

   private static final class Model {
      final int n;
      final Cell[] cells;
      final double[] gravity;
      final double g, damageScale;
      final int[][] order, adjacent;
      final int[] supports;
      final double[][] coordinates;
      final double[] mass, strength;
      JointShape.Face[] faces;
      double[] gains;
      Peak peak;

      Model(Cell[] cells, double[] gravity, double g, double damageScale) {
         this.n = cells.length;
         this.cells = cells;
         this.gravity = gravity;
         this.g = g;
         this.damageScale = damageScale;
         this.order = new int[3][n];
         this.adjacent = new int[6][n];
         this.supports = new int[n];
         this.coordinates = new double[3][n];
         this.mass = new double[n];
         this.strength = new double[n];
      }

      // Sorting by two transverse axes and then by the length axis yields both
      // the face neighbours on each line and the order for a transverse sweep.
      boolean buildGraph(Reinforcement reinforcement) {
         int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
         int[] high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
         for (int i = 0; i < n; i++) {
            order[0][i] = i;
            Cell c = cells[i];
            for (int a = 0; a < 3; a++) {
               low[a] = Math.min(low[a], c.at(a));
               high[a] = Math.max(high[a], c.at(a));
            }
            mass[i] = c.mass;
            double factor = switch (c.material) {
               case BRITTLE -> 0.8;
               case SOFT_SOIL -> 0.7;
               case METAL -> 1.15;
               case HIGH_STRENGTH -> 1.2;
               default -> 1.0;
            };
            strength[i] = c.capacityJ == Double.MAX_VALUE || (reinforcement != null && reinforcement.protects(c))
               ? Double.POSITIVE_INFINITY : c.capacityJ * factor;
         }
         // Stable counting passes z,y,x then z,y yield all three cyclic orders.
         // Bound memory by voxel count even for disjoint pieces very far apart.
         int maxBuckets = 0;
         for (int a = 0; a < 3; a++) {
            long range = (long)high[a] - low[a] + 1;
            if (range <= MAX_CELLS) maxBuckets = Math.max(maxBuckets, (int)range);
         }
         int[] buckets = new int[maxBuckets];
         for (int pass = 5; pass >= 1; pass--) {
            int a = pass%3;
            int[] from = order[(a+1)%3], to = order[a];
            if ((long)high[a] - low[a] >= MAX_CELLS) {
               long[] keys = new long[n];
               for (int j = 0; j < n; j++) keys[j] = ((long)cells[from[j]].at(a) << 32) | j;
               Arrays.sort(keys);
               for (int j = 0; j < n; j++) to[j] = from[(int)keys[j]];
            } else {
               Arrays.fill(buckets, 0);
               for (int i : from) buckets[cells[i].at(a) - low[a]]++;
               for (int j = 1; j < buckets.length; j++) buckets[j] += buckets[j-1];
               for (int j = n-1; j >= 0; j--) {
                  int i = from[j];
                  to[--buckets[cells[i].at(a) - low[a]]] = i;
               }
            }
         }
         for (int[] links : adjacent) Arrays.fill(links, -1);
         for (int axis = 0; axis < 3; axis++) {
            int a = axis, b = (a+1)%3, c = (a+2)%3;
            int[] ids = order[b];
            for (int j = 0; j < n; j++) {
               int i = ids[j];
               if (j == 0) continue;
               int k = ids[j-1];
               if (cells[k].at(b) != cells[i].at(b) || cells[k].at(c) != cells[i].at(c)) continue;
               long delta = (long)cells[i].at(a) - cells[k].at(a);
               if (delta == 0) return false;
               if (delta == 1) {
                  JointShape.Face face = JointShape.between(cells[k].shape, cells[i].shape, axis);
                  if (face == null) continue;
                  if (face != JointShape.Face.FULL) {
                     if (faces == null) faces = new JointShape.Face[3*n];
                     faces[3*k+axis] = face;
                  }
                  if (reinforcement != null) {
                     double gain = reinforcement.factor(cells[k], cells[i], axis);
                     if (gain > 1 && Double.isFinite(gain)) {
                        if (gains == null) gains = new double[3*n];
                        gains[3*k+axis] = gain;
                     }
                  }
                  adjacent[2*a][i] = k;
                  adjacent[2*a+1][k] = i;
               }
            }
         }
         return true;
      }

      JointShape.Face face(int index) {
         return faces == null || faces[index] == null ? JointShape.Face.FULL : faces[index];
      }

      private double contactArea(int from, int to, int direction) {
         if (faces == null) return 1;
         int low = (direction & 1) == 0 ? to : from;
         return face(3*low + direction/2).area();
      }

      boolean reactions() {
         int[] members = new int[n], queue = new int[n], depth = new int[n];
         boolean[] seen = new boolean[n], lifted = new boolean[n];
         Arrays.fill(depth, -1);
         int normal = 0;
         for (int a = 1; a < 3; a++) {
            if (Math.abs(gravity[a]) > Math.abs(gravity[normal])) normal = a;
         }
         for (int start : order[0]) {
            if (seen[start]) continue;
            members[0] = start;
            seen[start] = true;
            int count = 1, roots = 0;
            for (int j = 0; j < count; j++) {
               int i = members[j];
               // Recentre before taking first moments, including at large plot coordinates.
               for (int a = 0; a < 3; a++) coordinates[a][i] = (double)cells[i].at(a) - cells[start].at(a);
               if (cells[i].support) {
                  queue[roots++] = i;
                  depth[i] = 0;
               }
               for (int[] links : adjacent) {
                  int k = links[i];
                  if (k < 0 || seen[k]) continue;
                  members[count++] = k;
                  seen[k] = true;
               }
            }
            if (roots == 0) continue;
            int tail = roots;
            for (int j = 0; j < tail; j++) {
               int i = queue[j];
               supports[i] = roots;
               for (int[] links : adjacent) {
                  int k = links[i];
                  if (k < 0 || depth[k] >= 0) continue;
                  queue[tail++] = k;
                  depth[k] = depth[i]+1;
               }
            }
            // Share the load between shortest paths by the actual area at each fork.
            for (int j = count-1; j >= roots; j--) {
               int i = queue[j];
               double area = 0;
               for (int dir = 0; dir < 6; dir++) {
                  int k = adjacent[dir][i];
                  if (k >= 0 && depth[k] == depth[i]-1)
                     area += contactArea(i, k, dir);
               }
               double pressure = mass[i]/area;
               for (int dir = 0; dir < 6; dir++) {
                  int k = adjacent[dir][i];
                  if (k >= 0 && depth[k] == depth[i]-1)
                     mass[k] += pressure*contactArea(i, k, dir);
               }
               mass[i] = cells[i].mass;
            }
            if (roots > 1) balance(queue, roots, count, normal, lifted);
            for (int j = 0; j < roots; j++) {
               int i = queue[j];
               double force = mass[i]*g;
               if (!Double.isFinite(force)) return false;
               double capacity = strength[i]*cells[i].contactFraction;
               double ratio = force*COMPRESSION_M/capacity;
               if (wins(ratio))
                  peak = new Peak(cells[i], Mode.COMPRESSION, ratio, force, 0, capacity, supports[i]);
               // A supported voxel contributes its own weight minus the reaction.
               mass[i] = cells[i].mass - mass[i];
            }
         }
         return true;
      }

      private double projected(int i, int a, int normal) {
         return coordinates[a][i] - coordinates[normal][i] * (gravity[a]/gravity[normal]);
      }

      // Correct asymmetric bridge loads by balancing the two horizontal first moments.
      // Apply the smallest affine correction to the initial reactions. Ground contacts
      // can push but never pull. Clamp lifted roots and repeat on the active contacts.
      void balance(int[] queue, int roots, int count, int normal, boolean[] lifted) {
         int a = (normal+1)%3, b = (normal+2)%3;
         double total = 0, targetA = 0, targetB = 0;
         for (int j = 0; j < count; j++) {
            int i = queue[j];
            total += cells[i].mass;
            targetA += cells[i].mass * projected(i, a, normal);
            targetB += cells[i].mass * projected(i, b, normal);
         }
         for (int pass = 0; pass < 8; pass++) {
            double centerA = 0, centerB = 0, area = 0;
            double da = targetA, db = targetB;
            for (int j = 0; j < roots; j++) {
               int i = queue[j];
               if (lifted[i]) continue;
               double x = projected(i, a, normal), y = projected(i, b, normal);
               double fraction = cells[i].contactFraction;
               centerA += fraction*x;
               centerB += fraction*y;
               area += fraction;
               da -= mass[i]*x;
               db -= mass[i]*y;
            }
            if (Math.abs(da) + Math.abs(db) <= 1e-10*total) break;
            centerA /= area;
            centerB /= area;
            double aa = 0, ab = 0, bb = 0;
            for (int j = 0; j < roots; j++) {
               int i = queue[j];
               if (lifted[i]) continue;
               double x = projected(i, a, normal)-centerA, y = projected(i, b, normal)-centerB;
               double fraction = cells[i].contactFraction;
               aa += fraction*x*x;
               ab += fraction*x*y;
               bb += fraction*y*y;
            }
            double det = aa*bb - ab*ab;
            double trace = aa + bb;
            if (trace <= 1e-12*area) break;
            double u, v;
            if (det > 1e-10*trace*trace) {
               u = (bb*da - ab*db)/det;
               v = (aa*db - ab*da)/det;
            } else {
               // A line of supports can only balance moments along that line.
               u = (aa*da + ab*db)/(trace*trace);
               v = (ab*da + bb*db)/(trace*trace);
            }
            double sum = 0;
            boolean clipped = false;
            for (int j = 0; j < roots; j++) {
               int i = queue[j];
               if (lifted[i]) continue;
               double change = u*(projected(i, a, normal)-centerA) + v*(projected(i, b, normal)-centerB);
               mass[i] += cells[i].contactFraction * change;
               if (mass[i] < 0) {
                  lifted[i] = clipped = true;
                  mass[i] = 0;
               }
               sum += mass[i];
            }
            for (int j = 0; j < roots; j++) mass[queue[j]] *= total/sum;
            if (!clipped) break;
         }
      }

      boolean wins(double ratio) {
         return ratio > 0 && Double.isFinite(ratio) && (peak == null || stronger(ratio, peak.ratio));
      }

      // Small pose jitter must not alternate symmetric fracture sites. A genuine
      // crossing of the scaled threshold always wins, even within the tolerance.
      boolean stronger(double ratio, double current) {
         return ratio > current && (ratio > current*(1 + RELATIVE_TIE)
               || (ratio*damageScale > 1) != (current*damageScale > 1));
      }

      // The static scan has already applied the occupied-volume fraction. A slab
      // meeting on half a face should not pay both a volume and an area penalty.
      double capacity(int i, double area) {
         return strength[i]*Math.min(1.0, area/cells[i].shape.occupiedFraction());
      }

      void consider(int edge, int weak, int other, Mode mode, double demand, double capacity,
                    double force, double moment, double sectionArea, Samples out) {
         double ratio = demand/capacity;
         boolean winner = wins(ratio);
         if (winner)
            peak = new Peak(cells[weak], mode, ratio, force, moment, capacity, supports[weak], cells[other]);
         if (out == null || !Double.isFinite(ratio)) return;
         Joint current = out.joints[edge];
         // An unbreakable pair still transmits forces. All utilization ratios
         // there are zero, so retain the mode with the largest actual demand.
         if (!winner && current != null && !stronger(ratio, current.rawRatio())
               && !(ratio == 0 && current.rawRatio() == 0 && demand > current.unscaledDemandJ())) return;
         int low = edge/3;
         out.joints[edge] = new Joint(cells[low], cells[low == weak ? other : weak], cells[weak],
               edge%3, mode, face(edge).area(), sectionArea, force, moment, capacity, demand, damageScale);
         if (winner) out.critical = edge;
      }
   }

   /** Free-body diagrams for the connected pieces on one side of a section. */
   private static final class Sections {
      final Model m;
      final int[] parent, size, grounded;
      final double[] mass, area, centerU, centerV, inertiaU, inertiaV;
      final double[][] first;

      Sections(Model model) {
         m = model;
         int n = model.n;
         parent = new int[n];
         size = new int[n];
         grounded = new int[n];
         area = new double[n];
         mass = new double[n];
         first = new double[3][n];
         centerU = new double[n];
         centerV = new double[n];
         inertiaU = new double[n];
         inertiaV = new double[n];
      }

      int find(int i) {
         while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
         }
         return i;
      }

      void join(int i, int k) {
         int p = find(i), q = find(k);
         if (p == q) return;
         if (size[p] < size[q]) {
            int swap = p;
            p = q;
            q = swap;
         }
         parent[q] = p;
         size[p] += size[q];
         grounded[p] += grounded[q];
         mass[p] += mass[q];
         for (int a = 0; a < 3; a++) first[a][p] += first[a][q];
      }

      void sweep(int axis, int step, Samples out) {
         int[] order = m.order[axis];
         int u = (axis+1)%3, v = (axis+2)%3;
         int[] next = m.adjacent[2*axis + (step > 0 ? 1 : 0)];
         Arrays.fill(parent, -1);
         for (int start = step > 0 ? 0 : m.n-1; start >= 0 && start < m.n; ) {
            int plane = m.cells[order[start]].at(axis), end = start;
            while (end >= 0 && end < m.n && m.cells[order[end]].at(axis) == plane) {
               int i = order[end];
               end += step;
               if (m.supports[i] == 0) continue;
               parent[i] = i;
               size[i] = 1;
               grounded[i] = m.cells[i].support ? 1 : 0;
               mass[i] = m.mass[i];
               for (int a = 0; a < 3; a++) first[a][i] = mass[i]*m.coordinates[a][i];
               for (int[] links : m.adjacent) {
                  int k = links[i];
                  if (k >= 0 && parent[k] >= 0) join(i, k);
               }
            }
            // Only actual face bonds crossing this plane contribute to its area and inertia.
            for (int j = start; j != end; j += step) {
               int i = order[j];
               if (next[i] < 0 || m.supports[i] == 0) continue;
               int root = find(i);
               area[root] = 0;
               centerU[root] = centerV[root] = inertiaU[root] = inertiaV[root] = 0;
            }
            for (int j = start; j != end; j += step) {
               int i = order[j];
               if (next[i] < 0 || m.supports[i] == 0) continue;
               int root = find(i);
               var face = m.face(3*(step > 0 ? i : next[i])+axis);
               double du = m.coordinates[u][i] + face.u() - centerU[root];
               double dv = m.coordinates[v][i] + face.v() - centerV[root];
               double total = area[root] + face.area();
               double fraction = face.area()/total, shift = area[root]*fraction;
               inertiaU[root] += face.inertiaU() + du*du*shift;
               inertiaV[root] += face.inertiaV() + dv*dv*shift;
               centerU[root] += du*fraction;
               centerV[root] += dv*fraction;
               area[root] = total;
            }
            for (int j = start; j != end; j += step) {
               int i = order[j], k = next[i];
               if (k < 0 || m.supports[i] == 0) continue;
               int r = find(i);
               // If every reaction is on this side, evaluate the free end in the reverse sweep.
               if (grounded[r] == m.supports[i] || (out == null && mass[r] == 0 && first[axis][r] == 0
                     && first[u][r] == 0 && first[v][r] == 0)) continue;
               int edge = 3*(step > 0 ? i : k)+axis;
               var face = m.face(edge);
               double cx = centerU[r], cy = centerV[r];
               double axialOffset = first[axis][r] - (m.coordinates[axis][i] + step*0.5)*mass[r];
               double xOffset = first[u][r] - cx*mass[r], yOffset = first[v][r] - cy*mass[r];
               double mx = axialOffset*m.gravity[u] - xOffset*m.gravity[axis];
               double my = axialOffset*m.gravity[v] - yOffset*m.gravity[axis];
               double force = Math.abs(mass[r])*m.g;
               double moment = Math.sqrt(mx*mx + my*my);
               double axial = mass[r]*m.gravity[axis]*step;
               double shear = Math.abs(mass[r])*Math.sqrt(m.gravity[u]*m.gravity[u] + m.gravity[v]*m.gravity[v]);
               double firstCap = m.capacity(i, face.area()), secondCap = m.capacity(k, face.area());
               int weak = firstCap <= secondCap ? i : k, other = weak == i ? k : i;
               double capacity = Math.min(firstCap, secondCap);
               double strengthened = m.gains == null ? capacity : capacity*Math.max(1.0, m.gains[edge]);
               double fraction = face.area()/area[r];
               m.consider(edge, weak, other, axial >= 0 ? Mode.COMPRESSION : Mode.TENSION,
                  Math.abs(axial)*(axial >= 0 ? COMPRESSION_M : TENSION_M)*fraction,
                  axial >= 0 ? capacity : strengthened, force, moment, area[r], out);
               m.consider(edge, weak, other, Mode.SHEAR, shear*SHEAR_M*fraction,
                  strengthened, force, moment, area[r], out);
               // Outer-fibre bending stress M*y/I. The factor six normalises to a single
               // unit square so doubling the height quadruples bending resistance.
               double dx = m.coordinates[u][i]-cx, dy = m.coordinates[v][i]-cy;
               double armU = Math.max(Math.abs(dx+face.minU()), Math.abs(dx+face.maxU()));
               double armV = Math.max(Math.abs(dy+face.minV()), Math.abs(dy+face.maxV()));
               double bending = Math.abs(mx)*armU/inertiaU[r] + Math.abs(my)*armV/inertiaV[r];
               m.consider(edge, weak, other, Mode.BENDING, bending*BENDING_RAD*face.area()/6,
                  strengthened, force, moment, area[r], out);
            }
            start = end;
         }
      }
   }
}
