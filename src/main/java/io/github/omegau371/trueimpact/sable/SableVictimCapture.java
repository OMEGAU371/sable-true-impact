package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.VictimInfo;

public final class SableVictimCapture {
   private static volatile String lastBlockId;
   private static volatile int lastPosX;
   private static volatile int lastPosY;
   private static volatile int lastPosZ;
   private static volatile boolean lastPosLooksWorld;
   private static volatile VictimInfo.Source lastSource;
   private static volatile int captureCount;
   private static volatile boolean hasCaptureThisTick;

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
      hasCaptureThisTick = true;
   }

   public static void clearForTick() {
      lastBlockId = null;
      lastPosX = 0;
      lastPosY = 0;
      lastPosZ = 0;
      lastPosLooksWorld = false;
      lastSource = null;
      captureCount = 0;
      hasCaptureThisTick = false;
   }

   public static boolean hasCaptureThisTick() {
      return hasCaptureThisTick;
   }

   public static int captureCount() {
      return captureCount;
   }

   public static VictimInfo buildWorldVictimInfo() {
      if (!hasCaptureThisTick) {
         return VictimInfo.unknown();
      } else {
         String bid = lastBlockId;
         if (bid == null) {
            return VictimInfo.unknown();
         } else {
            VictimInfo.Source src = lastSource != null ? lastSource : VictimInfo.Source.NONE;
            return lastPosLooksWorld
               ? VictimInfo.worldBlock(bid, lastPosX, lastPosY, lastPosZ, VictimInfo.Confidence.APPROX, src)
               : VictimInfo.worldBlockNoPos(bid, VictimInfo.Confidence.APPROX, src);
         }
      }
   }
}
