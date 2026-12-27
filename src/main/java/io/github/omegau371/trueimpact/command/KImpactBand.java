package io.github.omegau371.trueimpact.command;

final class KImpactBand {
   private KImpactBand() {
   }

   static String of(double kImpact) {
      if (!Double.isFinite(kImpact)) {
         return "NONE";
      } else if (kImpact < 1.0) {
         return "TOUCH";
      } else if (kImpact < 5.0) {
         return "LIGHT";
      } else if (kImpact < 20.0) {
         return "MEDIUM";
      } else {
         return kImpact < 80.0 ? "HEAVY" : "SEVERE";
      }
   }
}
