package io.github.omegau371.trueimpact.sable;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;

public final class TrueImpactBlockCallbackRegistry {
   /**
    * Half the side of one sublevel plot. Sable gives every sublevel a private 2048x2048 plot on a fixed
    * grid, and a sublevel block's world position is plot.getCenterBlock() plus a local offset that stays
    * inside +/-1024. Measured on a GameTest run: every plot-side callback landed at centre+8 on both axes
    * (20481032 mod 2048 = 1032 = 1024 + 8), so no block sits further than 1016 from its centre.
    */
   private static final int PLOT_HALF_SIZE = 1024;

   // A full hull can touch thousands of cells before the solver returns. Keep
   // first-seen order in the slots and only copy contacts that escape the step.
   private static final int MAX_RETAINED_CELLS = 32768;
   private static final Long2IntOpenHashMap contactsByPos = new Long2IntOpenHashMap();
   private static final ArrayList<Cell> cells = new ArrayList<>();

   private static final class Cell {
      int x, y, z;
      String id;
      double speed;

      BlockContact copy() {
         return new BlockContact(x, y, z, id, speed);
      }
   }

   /** Plot centres (x, z) of every live sublevel this tick, refreshed by SableEventBridge.onPreStep. */
   private record Plot(int x, int z, int id) {}
   private static final List<Plot> plotCenters = new ArrayList<>();
   private static final Long2ObjectOpenHashMap<Plot> plotsByCell = new Long2ObjectOpenHashMap<>();
   private static final Int2ObjectLinkedOpenHashMap<TerrainRecovery> candidates = new Int2ObjectLinkedOpenHashMap<>();
   private static boolean aligned = true;
   private static int originX, originZ;
   private static long tick;
   private static String level;
   private static int minX, minZ, maxX, maxZ;

   private TrueImpactBlockCallbackRegistry() {
   }

   public static void record(int x, int y, int z, String blockId, double speed) {
      if (isPlotSide(x, z)) {
         return;
      }
      recordWorld(x, y, z, blockId, speed);
   }

   private static double recordWorld(int x, int y, int z, String blockId, double speed) {
      // One-based indices reserve zero for an absent key, including (0,0,0).
      int next = contactsByPos.size() + 1;
      int index = contactsByPos.putIfAbsent(posKey(x, y, z), next);
      boolean first = index == 0;
      if (first) {
         index = next;
         if (index > cells.size()) cells.add(new Cell());
      }
      Cell cell = cells.get(index - 1);
      double previous = first ? Double.NEGATIVE_INFINITY : cell.speed;
      if (first || speed > previous) {
         cell.x = x;
         cell.y = y;
         cell.z = z;
         cell.id = blockId;
         cell.speed = speed;
      }
      return previous;
   }

   /** Called once for the world side of a non-thin block. The other position identifies its plot. */
   public static void recordWorldContact(int x, int y, int z, String blockId, double speed, boolean recover,
         int px, int py, int pz, double wx, double wy, double wz, double minSpeed) {
      double previous = recordWorld(x, y, z, blockId, speed);
      if (!recover || plotCenters.size() < 2 || !(speed > minSpeed) || !Double.isFinite(speed)) return;
      Plot plot = findPlot(px, pz);
      if (plot == null || plot.id < 0 || SableImpactCapture.protectedByStaff(plot.id)) return;
      TerrainRecovery body = candidates.get(plot.id);
      if (body == null) {
         body = new TerrainRecovery(plot.id);
         candidates.put(plot.id, body);
      }
      body.offer(px, py, pz, x, y, z, wx, wy, wz, speed, !(previous > minSpeed));
   }

   static Iterable<TerrainRecovery> candidates(String levelKey, long gameTime) {
      return hasCandidates(levelKey, gameTime) ? candidates.values() : List.of();
   }

   static boolean hasCandidates(String levelKey, long gameTime) {
      return !candidates.isEmpty() && level != null && level.equals(levelKey) && tick == gameTime;
   }

   /**
    * True when (x, z) lies inside some live sublevel's plot — that is, the contact belongs to the moving
    * structure rather than to the world.
    *
    * <p>Sable can call both sides with pos/otherPos swapped. Only the world side is required.
    * Feeding plot contacts into terrain damage would make the moving structure shatter itself.
    *
    * <p>A coordinate-range test cannot separate the sides: plot coords sit at ~2.05e7, inside the +/-3e7
    * world border, and GameTest arenas drift across that same range. Plot membership can.
    */
   public static boolean isPlotSide(int x, int z) {
      return findPlot(x, z) != null;
   }

   private static Plot findPlot(int x, int z) {
      // The vast majority of terrain callbacks are far outside the plots. Skip even the
      // first plot comparison in that case, regardless of the number of active ships.
      if (x <= minX || x >= maxX || z <= minZ || z >= maxZ) return null;
      if (plotCenters.size() == 1) return plotCenters.getFirst();
      if (aligned) {
         Plot plot = plotsByCell.get(cellKey(x, z));
         // Exact boundaries belong to neither plot, even when both neighbours exist.
         return plot != null && contains(plot, x, z) ? plot : null;
      }
      // Preserve first-registration semantics for nonstandard or overlapping plots.
      for (int i = 0; i < plotCenters.size(); i++) {
         Plot plot = plotCenters.get(i);
         if (contains(plot, x, z)) return plot;
      }
      return null;
   }

   private static boolean contains(Plot plot, int x, int z) {
      return Math.abs(x - plot.x) < PLOT_HALF_SIZE && Math.abs(z - plot.z) < PLOT_HALF_SIZE;
   }

   private static long cellKey(int x, int z) {
      int column = Math.floorDiv(x - originX + PLOT_HALF_SIZE, 2 * PLOT_HALF_SIZE);
      int row = Math.floorDiv(z - originZ + PLOT_HALF_SIZE, 2 * PLOT_HALF_SIZE);
      return ((long)column << 32) | (row & 0xffffffffL);
   }

   public static void addPlotCenter(int x, int z) {
      addPlotCenter(x, z, -1);
   }

   static void addPlotCenter(int x, int z, int runtimeId) {
      boolean first = plotCenters.isEmpty();
      minX = first ? x - PLOT_HALF_SIZE : Math.min(minX, x - PLOT_HALF_SIZE);
      minZ = first ? z - PLOT_HALF_SIZE : Math.min(minZ, z - PLOT_HALF_SIZE);
      maxX = first ? x + PLOT_HALF_SIZE : Math.max(maxX, x + PLOT_HALF_SIZE);
      maxZ = first ? z + PLOT_HALF_SIZE : Math.max(maxZ, z + PLOT_HALF_SIZE);
      Plot plot = new Plot(x, z, runtimeId);
      plotCenters.add(plot);
      if (first) {
         originX = x;
         originZ = z;
      }
      aligned &= (x - originX) % (2 * PLOT_HALF_SIZE) == 0 && (z - originZ) % (2 * PLOT_HALF_SIZE) == 0;
      if (aligned) plotsByCell.putIfAbsent(cellKey(x, z), plot);
   }

   public static List<BlockContact> snapshotAndClear() {
      int count = contactsByPos.size();
      List<BlockContact> copy = new ArrayList<>(count);
      for (int i = 0; i < count; i++) copy.add(cells.get(i).copy());
      clearContacts();
      return copy;
   }

   static BlockContact at(int x, int y, int z) {
      int index = contactsByPos.get(posKey(x, y, z));
      return index == 0 ? null : cells.get(index - 1).copy();
   }

   static boolean hasContact(int x, int y, int z) {
      return contactsByPos.containsKey(posKey(x, y, z));
   }

   static String blockIdAt(int x, int y, int z) {
      int index = contactsByPos.get(posKey(x, y, z));
      return index == 0 ? null : cells.get(index - 1).id;
   }

   public static boolean hasContacts() {
      return !contactsByPos.isEmpty();
   }

   static void beginStep(String levelKey, long gameTime) {
      clear();
      level = levelKey;
      tick = gameTime;
   }

   static void clearContacts() {
      int count = contactsByPos.size();
      contactsByPos.clear();
      for (int i = 0; i < Math.min(count, MAX_RETAINED_CELLS); i++) cells.get(i).id = null;
      // Bound retained scratch, not the number of hits in a large scene.
      if (count > MAX_RETAINED_CELLS) {
         cells.subList(MAX_RETAINED_CELLS, count).clear();
         cells.trimToSize();
         contactsByPos.trim(MAX_RETAINED_CELLS);
      }
      candidates.clear();
   }

   public static void clear() {
      clearContacts();
      plotCenters.clear();
      plotsByCell.clear();
      aligned = true;
      level = null;
   }

   /**
    * Packs a position into a long. 26 bits per horizontal axis spans +/-33_554_431, which covers the full
    * world border without aliasing. The previous 22 bits only spanned +/-4_194_303, so coords further
    * apart than that collided.
    */
   private static long posKey(int x, int y, int z) {
      return (long)(x & 67108863) << 38 | (long)(y & 4095) << 26 | (long)(z & 67108863);
   }

   public static record BlockContact(int posX, int posY, int posZ, String blockId, double speed) {
   }
}
