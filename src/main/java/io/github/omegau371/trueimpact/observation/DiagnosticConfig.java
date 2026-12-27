package io.github.omegau371.trueimpact.observation;

public final class DiagnosticConfig {
   public static volatile boolean ENABLED = false;
   public static volatile boolean LOG_BODY_SNAPSHOTS = false;
   public static volatile boolean LOG_RAW_CONTACTS = false;
   public static volatile boolean LOG_T1_CALLBACK_THREAD = false;
   public static volatile boolean LOG_T2_CALLBACK_COORD = false;
   public static volatile boolean LOG_T7_VELOCITY_RATIO = false;
   public static final GlobalRateLimiter LIMITER = new GlobalRateLimiter();

   private DiagnosticConfig() {
   }

   public static boolean is(boolean subFlag) {
      return ENABLED && subFlag;
   }
}
