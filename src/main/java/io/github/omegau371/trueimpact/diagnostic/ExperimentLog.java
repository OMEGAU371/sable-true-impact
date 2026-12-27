package io.github.omegau371.trueimpact.diagnostic;

import io.github.omegau371.trueimpact.observation.DiagnosticConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ExperimentLog {
   private static final Logger LOG = LoggerFactory.getLogger("true_impact/diag");

   private ExperimentLog() {
   }

   public static void infoAlways(String fmt, Object... args) {
      LOG.info(fmt, args);
   }

   public static boolean info(String msg) {
      if (!DiagnosticConfig.LIMITER.tryLog()) {
         return false;
      } else {
         LOG.info(msg);
         return true;
      }
   }

   public static boolean info(String fmt, Object... args) {
      if (!DiagnosticConfig.LIMITER.tryLog()) {
         return false;
      } else {
         LOG.info(fmt, args);
         return true;
      }
   }

   public static boolean warn(String fmt, Object... args) {
      if (!DiagnosticConfig.LIMITER.tryLog()) {
         return false;
      } else {
         LOG.warn(fmt, args);
         return true;
      }
   }

   public static int logDroppedSummaryIfNeeded() {
      int dropped = DiagnosticConfig.LIMITER.tryLogDroppedSummary();
      if (dropped > 0) {
         LOG.info("[TI diag] {} messages dropped this tick (hard limit reached)", dropped);
      }

      return dropped;
   }
}
