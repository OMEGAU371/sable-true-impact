package io.github.omegau371.trueimpact.damage;

public final class Phase3ADamage {
   private static final double FACE_EPSILON = 0.01;

   private Phase3ADamage() {
   }

   public static boolean applyDamage(Phase3ADamage.BlockDestroyer destroyer, DeferredSublevelDamageEvent event) {
      return applyDamage(destroyer, event, stoneBreakThreshold());
   }

   public static boolean applyDamage(Phase3ADamage.BlockDestroyer destroyer, DeferredSublevelDamageEvent event, double breakThreshold) {
      int localX = faceAwareRound(event.cpX());
      int localY = faceAwareRound(event.cpY());
      int localZ = faceAwareRound(event.cpZ());
      return event.kImpact() > breakThreshold && destroyer.destroy(localX, localY, localZ);
   }

   public static double stoneBreakThreshold() {
      return MaterialThresholdProfile.threshold(MaterialThresholdProfile.MaterialClass.STONE)
         * MaterialThresholdProfile.breakMultiplier(MaterialThresholdProfile.MaterialClass.STONE);
   }

   public static int faceAwareRound(double cp) {
      return (int)Math.round(cp - FACE_EPSILON * Math.signum(cp));
   }

   @FunctionalInterface
   public interface BlockDestroyer {
      boolean destroy(int localX, int localY, int localZ);
   }
}
