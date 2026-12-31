package io.github.omegau371.trueimpact.damage;

import io.github.omegau371.trueimpact.physics.RigidMotion;
import io.github.omegau371.trueimpact.physics.LoadCell;
import java.util.List;

public record DeferredSublevelDamageEvent(
   long serverTick,
   String levelKey,
   int sublevelRuntimeId,
   double cpX,
   double cpY,
   double cpZ,
   double kImpact,
   double impactDirX,
   double impactDirY,
   double impactDirZ,
   double visX,
   double visY,
   double visZ,
   double gridDirX,
   double gridDirY,
   double gridDirZ,
   double massKpg,
   int otherRuntimeId,
   double otherCpX,
   double otherCpY,
   double otherCpZ,
   RigidMotion motion,
   List<LoadCell> surface,
   boolean fastImpact,
   double closingSpeed
) {
   public DeferredSublevelDamageEvent {
      surface = List.copyOf(surface);
   }

   public DeferredSublevelDamageEvent(long serverTick, String levelKey, int sublevelRuntimeId,
         double cpX, double cpY, double cpZ, double kImpact, double impactDirX, double impactDirY, double impactDirZ,
         double visX, double visY, double visZ, double gridDirX, double gridDirY, double gridDirZ, double massKpg,
         int otherRuntimeId, double otherCpX, double otherCpY, double otherCpZ, RigidMotion motion,
         List<LoadCell> surface, boolean fastImpact) {
      this(serverTick, levelKey, sublevelRuntimeId, cpX, cpY, cpZ, kImpact, impactDirX, impactDirY, impactDirZ,
         visX, visY, visZ, gridDirX, gridDirY, gridDirZ, massKpg, otherRuntimeId, otherCpX, otherCpY, otherCpZ,
         motion, surface, fastImpact, Double.NaN);
   }

   public DeferredSublevelDamageEvent(long serverTick, String levelKey, int sublevelRuntimeId,
         double cpX, double cpY, double cpZ, double kImpact, double impactDirX, double impactDirY, double impactDirZ,
         double visX, double visY, double visZ, double gridDirX, double gridDirY, double gridDirZ, double massKpg,
         int otherRuntimeId, double otherCpX, double otherCpY, double otherCpZ) {
      this(serverTick, levelKey, sublevelRuntimeId, cpX, cpY, cpZ, kImpact, impactDirX, impactDirY, impactDirZ,
         visX, visY, visZ, gridDirX, gridDirY, gridDirZ, massKpg, otherRuntimeId, otherCpX, otherCpY, otherCpZ,
         null, List.of(), false, Double.NaN);
   }
}
