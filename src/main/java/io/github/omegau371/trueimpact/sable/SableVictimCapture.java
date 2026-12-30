package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.VictimInfo;

public final class SableVictimCapture {
   private static String lastBlockId;
   private static int lastPosX;
   private static int lastPosY;
   private static int lastPosZ;
   private static boolean lastPosLooksWorld;
   private static VictimInfo.Source lastSource;
   // The physics step writes a single last-contact slot. Publish its fields together
   // through the count, which every reader checks before touching the slot.
   private static volatile int captureCount;

   private SableVictimCapture() {
   }

   public static void captureCallbackBlock(String blockId, int posX, int posY, int posZ, boolean posLooksWorld) {
      storeCapture(blockId, posX, posY, posZ, posLooksWorld, VictimInfo.Source.CALLBACK_BLOCK_POS);
   }

   public static void captureContactPointBlock(String blockId, int posX, int posY, int posZ) {
      storeCapture(blockId, posX, posY, posZ, true, VictimInfo.Source.CONTACT_POINT_SAMPLE);
   }

   private static void storeCapture(String blockId, int posX, int posY, int posZ, boolean posLooksWorld, VictimInfo.Source source) {
      lastBlockId = blockId;
      lastPosX = posX;
      lastPosY = posY;
      lastPosZ = posZ;
      lastPosLooksWorld = posLooksWorld;
      lastSource = source;
      captureCount++;
   }

   public static void clearForTick() {
      lastBlockId = null;
      lastPosX = 0;
      lastPosY = 0;
      lastPosZ = 0;
      lastPosLooksWorld = false;
      lastSource = null;
      captureCount = 0;
   }

   public static boolean hasCaptureThisTick() {
      return captureCount != 0;
   }

   public static int captureCount() {
      return captureCount;
   }

   public static VictimInfo buildWorldVictimInfo() {
      if (!hasCaptureThisTick()) return VictimInfo.unknown();
      String blockId = lastBlockId;
      if (blockId == null) return VictimInfo.unknown();
      VictimInfo.Source source = lastSource != null ? lastSource : VictimInfo.Source.NONE;
      return lastPosLooksWorld
         ? VictimInfo.worldBlock(blockId, lastPosX, lastPosY, lastPosZ, VictimInfo.Confidence.APPROX, source)
         : VictimInfo.worldBlockNoPos(blockId, VictimInfo.Confidence.APPROX, source);
   }
}
