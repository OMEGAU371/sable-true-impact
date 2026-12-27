package io.github.omegau371.trueimpact.damage;

public final class MaterialPropertiesProfile {
   private MaterialPropertiesProfile() {
   }

   public static MaterialProperties of(float hardness, float blastResist, MaterialThresholdProfile.MaterialClass mc) {
      double crackJ = BlockHardnessProfile.crackThresholdJ(hardness, blastResist);
      boolean indestructible = crackJ == Double.MAX_VALUE;
      return new MaterialProperties(
         toughnessFor(mc, blastResist),
         ductilityFor(mc),
         brittlenessFor(mc),
         elasticityFor(mc),
         frictionFor(mc),
         densityFor(mc, blastResist),
         indestructible ? Double.MAX_VALUE : yieldThresholdFor(mc, crackJ),
         indestructible ? Double.MAX_VALUE : compactionThresholdFor(mc, crackJ)
      );
   }

   static double toughnessFor(MaterialThresholdProfile.MaterialClass mc, float blastResist) {
      double base = switch (mc) {
         case SOFT_SOIL -> 0.2;
         case BRITTLE -> 0.05;
         case WOOD -> 0.35;
         case STONE -> 0.25;
         case METAL -> 0.7;
         case HIGH_STRENGTH -> 0.85;
         case GENERIC -> 0.3;
      };
      double bonus = Math.min((double)Math.max(0.0F, blastResist), 200.0) / 200.0 * 0.1;
      return Math.min(1.0, base + bonus);
   }

   static double ductilityFor(MaterialThresholdProfile.MaterialClass mc) {
      return switch (mc) {
         case SOFT_SOIL -> 0.45;
         case BRITTLE -> 0.01;
         case WOOD -> 0.35;
         case STONE -> 0.05;
         case METAL -> 0.75;
         case HIGH_STRENGTH -> 0.8;
         case GENERIC -> 0.15;
      };
   }

   static double brittlenessFor(MaterialThresholdProfile.MaterialClass mc) {
      return switch (mc) {
         case SOFT_SOIL -> 0.1;
         case BRITTLE -> 0.95;
         case WOOD -> 0.35;
         case STONE -> 0.7;
         case METAL -> 0.1;
         case HIGH_STRENGTH -> 0.05;
         case GENERIC -> 0.5;
      };
   }

   static double elasticityFor(MaterialThresholdProfile.MaterialClass mc) {
      return switch (mc) {
         case SOFT_SOIL -> 0.05;
         case BRITTLE -> 0.1;
         case WOOD -> 0.35;
         case STONE -> 0.25;
         case METAL -> 0.55;
         case HIGH_STRENGTH -> 0.6;
         case GENERIC -> 0.25;
      };
   }

   static double frictionFor(MaterialThresholdProfile.MaterialClass mc) {
      return switch (mc) {
         case SOFT_SOIL -> 0.65;
         case BRITTLE -> 0.35;
         case WOOD -> 0.55;
         case STONE -> 0.65;
         case METAL -> 0.4;
         case HIGH_STRENGTH -> 0.45;
         case GENERIC -> 0.5;
      };
   }

   static double densityFor(MaterialThresholdProfile.MaterialClass mc, float blastResist) {
      double base = switch (mc) {
         case SOFT_SOIL -> 1600.0;
         case BRITTLE -> 2500.0;
         case WOOD -> 700.0;
         case STONE -> 2400.0;
         case METAL -> 7800.0;
         case HIGH_STRENGTH -> 9500.0;
         case GENERIC -> 1500.0;
      };
      double scale = 1.0 + Math.min((double)Math.max(0.0F, blastResist), 100.0) / 1000.0;
      return base * scale;
   }

   static double yieldThresholdFor(MaterialThresholdProfile.MaterialClass mc, double crackThresholdJ) {
      double fraction = switch (mc) {
         case SOFT_SOIL -> 0.4;
         case BRITTLE -> 0.95;
         case WOOD -> 0.6;
         case STONE -> 0.85;
         case METAL -> 0.4;
         case HIGH_STRENGTH -> 0.35;
         case GENERIC -> 0.7;
      };
      return crackThresholdJ * fraction;
   }

   static double compactionThresholdFor(MaterialThresholdProfile.MaterialClass mc, double crackThresholdJ) {
      return mc != MaterialThresholdProfile.MaterialClass.SOFT_SOIL ? Double.MAX_VALUE : crackThresholdJ * 0.3;
   }
}
