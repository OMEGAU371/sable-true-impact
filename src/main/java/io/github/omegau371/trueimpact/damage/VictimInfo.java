package io.github.omegau371.trueimpact.damage;

public record VictimInfo(
   VictimInfo.Kind kind,
   String blockId,
   int posX,
   int posY,
   int posZ,
   boolean hasPos,
   VictimInfo.Confidence confidence,
   VictimInfo.Source source,
   MaterialThresholdProfile.MaterialClass materialClass,
   double materialThresholdJ
) {
   public static VictimInfo activeSublevel() {
      return new VictimInfo(
         VictimInfo.Kind.ACTIVE_SUBLEVEL,
         null,
         0,
         0,
         0,
         false,
         VictimInfo.Confidence.EXACT,
         VictimInfo.Source.NONE,
         MaterialThresholdProfile.MaterialClass.GENERIC,
         MaterialThresholdProfile.threshold(MaterialThresholdProfile.MaterialClass.GENERIC)
      );
   }

   public static VictimInfo unknown() {
      return new VictimInfo(
         VictimInfo.Kind.UNKNOWN,
         null,
         0,
         0,
         0,
         false,
         VictimInfo.Confidence.UNKNOWN,
         VictimInfo.Source.NONE,
         MaterialThresholdProfile.MaterialClass.GENERIC,
         MaterialThresholdProfile.threshold(MaterialThresholdProfile.MaterialClass.GENERIC)
      );
   }

   public static VictimInfo worldBlock(String blockId, int x, int y, int z, VictimInfo.Confidence confidence, VictimInfo.Source source) {
      MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(blockId);
      return new VictimInfo(VictimInfo.Kind.WORLD_BLOCK, blockId, x, y, z, true, confidence, source, mc, MaterialThresholdProfile.threshold(mc));
   }

   public static VictimInfo worldContactNoCallback() {
      return new VictimInfo(
         VictimInfo.Kind.UNKNOWN,
         null,
         0,
         0,
         0,
         false,
         VictimInfo.Confidence.UNKNOWN,
         VictimInfo.Source.NO_CALLBACK,
         MaterialThresholdProfile.MaterialClass.GENERIC,
         MaterialThresholdProfile.threshold(MaterialThresholdProfile.MaterialClass.GENERIC)
      );
   }

   public static VictimInfo worldBlockNoPos(String blockId, VictimInfo.Confidence confidence, VictimInfo.Source source) {
      MaterialThresholdProfile.MaterialClass mc = MaterialThresholdProfile.classify(blockId);
      return new VictimInfo(VictimInfo.Kind.WORLD_BLOCK, blockId, 0, 0, 0, false, confidence, source, mc, MaterialThresholdProfile.threshold(mc));
   }

   public static enum Confidence {
      EXACT,
      APPROX,
      UNKNOWN;
   }

   public static enum Kind {
      ACTIVE_SUBLEVEL,
      WORLD_BLOCK,
      UNKNOWN;
   }

   public static enum Source {
      CALLBACK_BLOCK_POS,
      CONTACT_POINT_SAMPLE,
      NO_CALLBACK,
      NONE;
   }
}
