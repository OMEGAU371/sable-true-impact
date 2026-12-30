package io.github.omegau371.trueimpact.sable;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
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

   private static final Long2ObjectLinkedOpenHashMap<BlockContact> contactsByPos =
      new Long2ObjectLinkedOpenHashMap<>();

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

   private static BlockContact recordWorld(int x, int y, int z, String blockId, double speed) {
      long key = posKey(x, y, z);
      TrueImpactBlockCallbackRegistry.BlockContact existing = contactsByPos.get(key);
      if (existing == null || speed > existing.speed()) {
         contactsByPos.put(key, new TrueImpactBlockCallbackRegistry.BlockContact(x, y, z, blockId, speed));
      }
      return existing;
   }

   /** Called once for the world side of a non-thin block. The other position identifies its plot. */
   public static void recordWorldContact(int x, int y, int z, String blockId, double speed, boolean recover,
         int px, int py, int pz, double wx, double wy, double wz, double minSpeed) {
      BlockContact previous = recordWorld(x, y, z, blockId, speed);
      if (!recover || plotCenters.size() < 2 || !(speed > minSpeed) || !Double.isFinite(speed)) return;
      Plot plot = findPlot(px, pz);
      if (plot == null || plot.id < 0 || SableImpactCapture.protectedByStaff(plot.id)) return;
      TerrainRecovery body = candidates.get(plot.id);
      if (body == null) {
         body = new TerrainRecovery(plot.id);
         candidates.put(plot.id, body);
      }
      body.offer(px, py, pz, x, y, z, wx, wy, wz, speed, previous == null || !(previous.speed > minSpeed));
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
    * <p>Sable fires each collision twice with pos/otherPos swapped, so every hit delivers one plot-side and
    * one world-side contact. This registry feeds Path 1, which damages blocks with world thresholds; feeding
    * it the plot side made a moving structure shatter itself on contact instead of the terrain it hit.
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

   public static List<TrueImpactBlockCallbackRegistry.BlockContact> snapshotAndClear() {
      List<TrueImpactBlockCallbackRegistry.BlockContact> copy = new ArrayList<>(contactsByPos.values());
      clearContacts();
      return copy;
   }

   static BlockContact at(int x, int y, int z) {
      return contactsByPos.get(posKey(x, y, z));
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
      contactsByPos.clear();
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
