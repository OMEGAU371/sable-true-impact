package io.github.omegau371.trueimpact.sable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TrueImpactBlockCallbackRegistry {
   /**
    * Half the side of one sublevel plot. Sable gives every sublevel a private 2048x2048 plot on a fixed
    * grid, and a sublevel block's world position is plot.getCenterBlock() plus a local offset that stays
    * inside +/-1024. Measured on a GameTest run: every plot-side callback landed at centre+8 on both axes
    * (20481032 mod 2048 = 1032 = 1024 + 8), so no block sits further than 1016 from its centre.
    */
   private static final int PLOT_HALF_SIZE = 1024;

   private static final Map<Long, TrueImpactBlockCallbackRegistry.BlockContact> contactsByPos = new LinkedHashMap<>();

   /** Plot centres (x, z) of every live sublevel this tick, refreshed by SableEventBridge.onPreStep. */
   private static final List<int[]> plotCenters = new ArrayList<>();

   private TrueImpactBlockCallbackRegistry() {
   }

   public static void record(int x, int y, int z, String blockId, double speed) {
      if (isPlotSide(x, z)) {
         return;
      }

      long key = posKey(x, y, z);
      TrueImpactBlockCallbackRegistry.BlockContact existing = contactsByPos.get(key);
      if (existing == null || speed > existing.speed()) {
         contactsByPos.put(key, new TrueImpactBlockCallbackRegistry.BlockContact(x, y, z, blockId, speed));
      }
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
      for (int[] c : plotCenters) {
         if (Math.abs(x - c[0]) < PLOT_HALF_SIZE && Math.abs(z - c[1]) < PLOT_HALF_SIZE) {
            return true;
         }
      }

      return false;
   }

   public static void addPlotCenter(int x, int z) {
      plotCenters.add(new int[]{x, z});
   }

   public static List<TrueImpactBlockCallbackRegistry.BlockContact> snapshotAndClear() {
      List<TrueImpactBlockCallbackRegistry.BlockContact> copy = new ArrayList<>(contactsByPos.values());
      contactsByPos.clear();
      return copy;
   }

   static BlockContact at(int x, int y, int z) {
      return contactsByPos.get(posKey(x, y, z));
   }

   public static boolean hasContacts() {
      return !contactsByPos.isEmpty();
   }

   public static void clear() {
      contactsByPos.clear();
      plotCenters.clear();
   }

   /**
    * Packs a position into a long. 26 bits per horizontal axis spans +/-33_554_431, which covers the full
    * world border without aliasing. The previous 22 bits only spanned +/-4_194_303, so coords further
    * apart than that collided.
    */
   private static long posKey(int x, int y, int z) {
      return (long)(x & 67108863) << 37 | (long)(y & 2047) << 26 | (long)(z & 67108863);
   }

   public static record BlockContact(int posX, int posY, int posZ, String blockId, double speed) {
   }
}
