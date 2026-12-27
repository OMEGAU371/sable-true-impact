package io.github.omegau371.trueimpact.observation;

import java.util.concurrent.atomic.AtomicInteger;

public final class GlobalRateLimiter {
   public static final int MAX_LOGS_PER_TICK = 20;
   public static final int MAX_LOGS_PER_SECOND = 100;
   private final AtomicInteger logsThisTick = new AtomicInteger(0);
   private final AtomicInteger logsThisSecond = new AtomicInteger(0);
   private final AtomicInteger droppedThisTick = new AtomicInteger(0);

   public boolean tryLog() {
      int newTick = this.logsThisTick.incrementAndGet();
      if (newTick > 20) {
         this.logsThisTick.decrementAndGet();
         this.droppedThisTick.incrementAndGet();
         return false;
      } else {
         int newSec = this.logsThisSecond.incrementAndGet();
         if (newSec > 100) {
            this.logsThisSecond.decrementAndGet();
            this.logsThisTick.decrementAndGet();
            this.droppedThisTick.incrementAndGet();
            return false;
         } else {
            return true;
         }
      }
   }

   public int tryLogDroppedSummary() {
      int dropped = this.droppedThisTick.get();
      if (dropped == 0) {
         return 0;
      } else {
         return !this.tryLog() ? 0 : dropped;
      }
   }

   public int droppedThisTick() {
      return this.droppedThisTick.get();
   }

   public void resetTick() {
      this.logsThisTick.set(0);
      this.droppedThisTick.set(0);
   }

   public void resetSecond() {
      this.logsThisSecond.set(0);
   }
}
