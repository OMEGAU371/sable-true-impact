package io.github.omegau371.trueimpact.observation;

public record RawContactRecord(
   long serverTick,
   int rawRecordIndex,
   long orderedBodyPairKey,
   int idA,
   int idB,
   double forceAmountRaw,
   double normalAx,
   double normalAy,
   double normalAz,
   double normalBx,
   double normalBy,
   double normalBz,
   double pointAx,
   double pointAy,
   double pointAz,
   double pointBx,
   double pointBy,
   double pointBz
) {
   public static long bodyPairKey(int idA, int idB) {
      int lo = Math.min(idA, idB);
      int hi = Math.max(idA, idB);
      return (long)lo << 32 | (long)hi & 4294967295L;
   }
}
