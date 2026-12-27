package io.github.omegau371.trueimpact.diagnostic;

import java.util.concurrent.ConcurrentHashMap;

public final class T4ApplyForceExperiment {
   public static final double MAX_INPUT_MAGNITUDE = 200.0;
   public static final double MAX_PRE_VELOCITY_THRESHOLD = 2.0;
   public static final int PENDING_TIMEOUT_TICKS = 100;
   public static final ConcurrentHashMap<String, T4ApplyForceExperiment.Pending> pendingByKey = new ConcurrentHashMap<>();

   private T4ApplyForceExperiment() {
   }

   public static String key(String levelDimension, int runtimeId) {
      return levelDimension + ":" + runtimeId;
   }

   public static void clearAll() {
      pendingByKey.clear();
   }

   public static record Pending(
      String levelKey,
      int runtimeId,
      double fx,
      double fy,
      double fz,
      double vbx,
      double vby,
      double vbz,
      double massKpg,
      double substepDt,
      long tickApplied,
      String variant
   ) {
   }
}
