package io.github.omegau371.trueimpact.observation;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class DiagnosticStateManager {
   private static final List<Runnable> FLUSH_HOOKS = new CopyOnWriteArrayList<>();

   private DiagnosticStateManager() {
   }

   public static void registerFlushHook(Runnable hook) {
      FLUSH_HOOKS.add(hook);
   }

   public static void clearAll() {
      DiagnosticConfig.ENABLED = false;
      DiagnosticConfig.LOG_BODY_SNAPSHOTS = false;
      DiagnosticConfig.LOG_RAW_CONTACTS = false;
      DiagnosticConfig.LOG_T1_CALLBACK_THREAD = false;
      DiagnosticConfig.LOG_T2_CALLBACK_COORD = false;
      DiagnosticConfig.LOG_T7_VELOCITY_RATIO = false;
      DiagnosticConfig.LIMITER.resetTick();
      DiagnosticConfig.LIMITER.resetSecond();

      for (Runnable hook : FLUSH_HOOKS) {
         try {
            hook.run();
         } catch (Throwable var3) {
         }
      }
   }
}
