package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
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

   public record Cell(int x, int y, int z, double mass, double capacityJ, MaterialClass material,
                      boolean support, double contactFraction) {
      public Cell(int x, int y, int z, double mass, double capacityJ, MaterialClass material, boolean support) {
         this(x, y, z, mass, capacityJ, material, support, support ? 1.0 : 0.0);
      }

      private int at(int axis) {
         return axis == 0 ? x : axis == 1 ? y : z;
      }
   }

   /** Ratio above one means overloaded. Force and moment refer to the whole selected section. */
   public record Peak(Cell cell, Mode mode, double ratio, double loadN, double momentNm,
                      double capacityJ, int supports) {}

   /** Gravity is the world acceleration transformed into the body's local frame, in m/s². */
   public static Peak solve(List<Cell> cells, double gravityX, double gravityY, double gravityZ) {
      return solve(cells, gravityX, gravityY, gravityZ, 1.0);
   }

   /** The scale only locates the overload threshold for ties. Peak.ratio is always unscaled. */
   public static Peak solve(List<Cell> cells, double gravityX, double gravityY, double gravityZ,
                            double damageScale) {
      if (cells == null || cells.isEmpty() || cells.size() > MAX_CELLS) return null;
      if (!Double.isFinite(damageScale) || damageScale < 0) return null;
      double g = Math.hypot(Math.hypot(gravityX, gravityY), gravityZ);
      if (!(g > 0.0) || !Double.isFinite(g)) return null;
      boolean anySupport = false;
      for (Cell c : cells) {
         if (c == null || c.material == null || !(c.capacityJ > 0)
               || c.mass < 0 || !Double.isFinite(c.mass)
               || !(c.contactFraction >= 0 && c.contactFraction <= 1)
               || (c.support && c.contactFraction == 0)) return null;
         anySupport |= c.support;
      }
      if (!anySupport) return null;
      Model model = new Model(cells.toArray(Cell[]::new), new double[]{gravityX, gravityY, gravityZ}, g, damageScale);
      if (!model.buildGraph() || !model.reactions()) return null;
      Sections sections = new Sections(model);
      for (int axis = 0; axis < 3; axis++) {
         sections.sweep(axis, 1);
         sections.sweep(axis, -1);
      }
      return model.peak;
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
      boolean buildGraph() {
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
            strength[i] = c.capacityJ == Double.MAX_VALUE ? Double.POSITIVE_INFINITY : c.capacityJ * factor;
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
                  adjacent[2*a][i] = k;
                  adjacent[2*a+1][k] = i;
               }
            }
         }
         return true;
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
            // Split a load between all shortest paths, not whichever root was visited first.
            for (int j = count-1; j >= roots; j--) {
               int i = queue[j], ways = 0;
               for (int[] links : adjacent) {
                  int k = links[i];
                  if (k >= 0 && depth[k] == depth[i]-1) ways++;
               }
               for (int[] links : adjacent) {
                  int k = links[i];
                  if (k >= 0 && depth[k] == depth[i]-1) mass[k] += mass[i]/ways;
               }
               mass[i] = cells[i].mass;
            }
            if (roots > 1) balance(queue, roots, count, normal, lifted);
            for (int j = 0; j < roots; j++) {
               int i = queue[j];
               double force = mass[i]*g;
               if (!Double.isFinite(force)) return false;
               consider(i, Mode.COMPRESSION, force*COMPRESSION_M/cells[i].contactFraction, force, 0);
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

      void consider(int i, Mode mode, double demandJ, double force, double moment) {
         double ratio = demandJ/strength[i];
         if (!(ratio > 0) || !Double.isFinite(ratio)) return;
         if (peak != null) {
            if (ratio <= peak.ratio) return;
            // Sorted coordinates and a fixed sweep order make the first tied section
            // deterministic. Small pose jitter must not alternate symmetric fracture
            // sites, but a genuine crossing of the overload threshold always wins.
            if ((ratio*damageScale > 1) == (peak.ratio*damageScale > 1)
                  && ratio <= peak.ratio*(1 + RELATIVE_TIE)) return;
         }
         peak = new Peak(cells[i], mode, ratio, force, moment, cells[i].capacityJ, supports[i]);
      }
   }

   /** Free-body diagrams for the connected pieces on one side of a section. */
   private static final class Sections {
      final Model m;
      final int[] parent, size, grounded, count;
      final double[] mass, sumU, sumV, inertiaU, inertiaV;
      final double[][] first;

      Sections(Model model) {
         m = model;
         int n = model.n;
         parent = new int[n];
         size = new int[n];
         grounded = new int[n];
         count = new int[n];
         mass = new double[n];
         first = new double[3][n];
         sumU = new double[n];
         sumV = new double[n];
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

      void sweep(int axis, int step) {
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
               count[root] = 0;
               sumU[root] = sumV[root] = inertiaU[root] = inertiaV[root] = 0;
            }
            for (int j = start; j != end; j += step) {
               int i = order[j];
               if (next[i] < 0 || m.supports[i] == 0) continue;
               int root = find(i);
               double x = m.coordinates[u][i], y = m.coordinates[v][i];
               count[root]++;
               sumU[root] += x;
               sumV[root] += y;
               inertiaU[root] += x*x + 1.0/12;
               inertiaV[root] += y*y + 1.0/12;
            }
            for (int j = start; j != end; j += step) {
               int i = order[j], k = next[i];
               if (k < 0 || m.supports[i] == 0) continue;
               int r = find(i);
               // If every reaction is on this side, evaluate the free end in the reverse sweep.
               if (grounded[r] == m.supports[i] || (mass[r] == 0 && first[axis][r] == 0
                     && first[u][r] == 0 && first[v][r] == 0)) continue;
               int area = count[r];
               double cx = sumU[r]/area, cy = sumV[r]/area;
               double axialOffset = first[axis][r] - (m.coordinates[axis][i] + step*0.5)*mass[r];
               double xOffset = first[u][r] - cx*mass[r], yOffset = first[v][r] - cy*mass[r];
               double mx = axialOffset*m.gravity[u] - xOffset*m.gravity[axis];
               double my = axialOffset*m.gravity[v] - yOffset*m.gravity[axis];
               double force = Math.abs(mass[r])*m.g;
               double moment = Math.sqrt(mx*mx + my*my);
               double axial = mass[r]*m.gravity[axis]*step;
               double shear = Math.abs(mass[r])*Math.sqrt(m.gravity[u]*m.gravity[u] + m.gravity[v]*m.gravity[v]);
               int weak = m.strength[i] <= m.strength[k] ? i : k;
               m.consider(weak, axial >= 0 ? Mode.COMPRESSION : Mode.TENSION,
                  Math.abs(axial)*(axial >= 0 ? COMPRESSION_M : TENSION_M)/area, force, moment);
               m.consider(weak, Mode.SHEAR, shear*SHEAR_M/area, force, moment);
               // Outer-fibre bending stress M*y/I. The factor six normalises to a single
               // unit square so doubling the height quadruples bending resistance.
               double ix = inertiaU[r] - cx*sumU[r], iy = inertiaV[r] - cy*sumV[r];
               double bending = Math.abs(mx)*(Math.abs(m.coordinates[u][i]-cx)+0.5)/ix
                              + Math.abs(my)*(Math.abs(m.coordinates[v][i]-cy)+0.5)/iy;
               m.consider(weak, Mode.BENDING, bending*BENDING_RAD/6, force, moment);
            }
            start = end;
         }
      }
   }
}
