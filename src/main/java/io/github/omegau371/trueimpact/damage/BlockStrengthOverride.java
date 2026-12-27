package io.github.omegau371.trueimpact.damage;

public record BlockStrengthOverride(String blockId, double multiplier) {
   public static BlockStrengthOverride parse(String line) {
      if (line == null) {
         return null;
      } else {
         String[] parts = line.split(";", -1);
         if (parts.length != 2) {
            return null;
         } else {
            String id = parts[0].trim();
            if (id.isEmpty()) {
               return null;
            } else {
               double multiplier;
               try {
                  multiplier = Double.parseDouble(parts[1].trim());
               } catch (NumberFormatException var6) {
                  return null;
               }

               return Double.isFinite(multiplier) && !(multiplier <= 0.0) ? new BlockStrengthOverride(id, multiplier) : null;
            }
         }
      }
   }

   public String toConfigLine() {
      return this.blockId + ";" + this.multiplier;
   }
}
