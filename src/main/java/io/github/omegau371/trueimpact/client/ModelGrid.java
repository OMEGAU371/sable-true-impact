package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.Arrays;
import java.util.BitSet;
import java.util.random.RandomGenerator;

/** Rasterise baked faces in the block's local coordinates. Each column covers one native block pixel.
 * Signed entry/exit counts preserve holes and the union of overlapping cuboids. A single open
 * face cannot fill a column by itself. No Minecraft classes or world state are required here. */
final class ModelGrid {
   interface Mask {
      boolean visible(double u, double v);
   }

   static final int SIDE = 16;
   static final int CELLS = SIDE * SIDE * SIDE;
   private static final int STRIDE = SIDE + 1;
   private final short[] crossings = new short[3 * SIDE * SIDE * STRIDE];
   private final BitSet occupied = new BitSet(CELLS);

   // The supplied corners are v0, v1 and v3 of the parallelogram in native pixel units.
   // The sign is the component of the outward normal on the dominant axis.
   void face(int axis, int sign, double[] a, double[] b, double[] d, Mask mask) {
      face(axis, sign, a, b, d, mask, false);
   }

   void face(int axis, int sign, double[] a, double[] b, double[] d, Mask mask, boolean shell) {
      int u = (axis + 1) % 3, v = (axis + 2) % 3;
      double bu = b[u] - a[u], bv = b[v] - a[v], du = d[u] - a[u], dv = d[v] - a[v];
      double determinant = bu * dv - bv * du;
      if (Math.abs(determinant) < 1e-7) return;
      int left = edge(a[u] + Math.min(0, bu) + Math.min(0, du));
      int right = edge(a[u] + Math.max(0, bu) + Math.max(0, du));
      int bottom = edge(a[v] + Math.min(0, bv) + Math.min(0, dv));
      int top = edge(a[v] + Math.max(0, bv) + Math.max(0, dv));
      for (int j = bottom; j < top; j++) {
         for (int i = left; i < right; i++) {
            double x = i + 0.5 - a[u], y = j + 0.5 - a[v];
            double s = (x * dv - y * du) / determinant, t = (bu * y - bv * x) / determinant;
            if (!(s >= 0 && s <= 1 && t >= 0 && t <= 1) || mask != null && !mask.visible(s, t)) continue;
            int depth = edge(a[axis] + s * (b[axis] - a[axis]) + t * (d[axis] - a[axis]));
            if (shell) {
               int cell = Math.clamp(depth - (sign > 0 ? 1 : 0), 0, 15);
               occupied.set((cell << (4 * axis)) | (i << (4 * u)) | (j << (4 * v)));
            } else {
               crossings[((axis * SIDE + j) * SIDE + i) * STRIDE + depth] -= (short)sign;
            }
         }
      }
   }

   private static int edge(double coordinate) {
      return Math.clamp((int)Math.ceil(coordinate - 0.50001), 0, SIDE);
   }

   short[] solid() {
      occupied.clear();
      for (int axis = 0; axis < 3; axis++) {
         int along = 1 << (4 * axis), across = 1 << (4 * ((axis + 1) % 3)), up = 1 << (4 * ((axis + 2) % 3));
         for (int j = 0; j < SIDE; j++) {
            for (int i = 0; i < SIDE; i++) {
               int base = ((axis * SIDE + j) * SIDE + i) * STRIDE;
               int total = 0;
               for (int k = 0; k <= SIDE; k++) total += crossings[base + k];
               int inside = 0;
               for (int k = 0; k < SIDE; k++) {
                  inside += crossings[base + k];
                  if (inside > 0 && inside > total) occupied.set(k * along + i * across + j * up);
               }
            }
         }
      }
      return cells();
   }

   // The vanilla composter draws the fill with a single upward-facing quad.
   // Complete that open surface only for the known 12 x 12 cavity above its two-pixel base.
   static int compostTop(int level) {
      return Math.max(2, 1 + 2 * Math.clamp(level, 0, 7));
   }

   void fillComposter(int level) {
      for (int z = 2; z < 14; z++) for (int y = 2; y < compostTop(level); y++) {
         int row = (z << 8) | (y << 4);
         occupied.set(row + 2, row + 14);
      }
   }

   static FragmentMotion compostSample(int level, RandomGenerator random) {
      return new FragmentMotion((random.nextInt(2, 14) - 7.5) / 16,
         (random.nextInt(2, compostTop(level)) - 7.5) / 16, (random.nextInt(2, 14) - 7.5) / 16);
   }

   short[] cells() {
      short[] cells = new short[occupied.cardinality()];
      int n = 0;
      for (int c = occupied.nextSetBit(0); c >= 0; c = occupied.nextSetBit(c + 1)) cells[n++] = (short)c;
      return cells;
   }

   void reset() {
      occupied.clear();
      Arrays.fill(crossings, (short)0);
   }

   static FragmentMotion sample(short[] cells, RandomGenerator random) {
      int c = cells[random.nextInt(cells.length)];
      return new FragmentMotion(((c & 15) - 7.5) / 16, (((c >> 4) & 15) - 7.5) / 16, ((c >> 8) - 7.5) / 16);
   }
}
