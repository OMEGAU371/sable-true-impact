package io.github.omegau371.trueimpact.damage;

public record CompactionRule(String fromBlockId, String toBlockId, double thresholdJ, double probability) {
   public static CompactionRule parse(String line) {
      if (line == null) {
         return null;
      } else {
         String[] parts = line.split(";", -1);
         if (parts.length != 4) {
            return null;
         } else {
            String from = parts[0].trim();
            String to = parts[1].trim();
            if (!from.isEmpty() && !to.isEmpty()) {
               double threshold;
               double probability;
               try {
                  threshold = Double.parseDouble(parts[2].trim());
                  probability = Double.parseDouble(parts[3].trim());
               } catch (NumberFormatException var9) {
                  return null;
               }

               if (!Double.isFinite(threshold) || threshold < 0.0) {
                  return null;
               } else {
                  return Double.isFinite(probability) && !(probability < 0.0) && !(probability > 1.0)
                     ? new CompactionRule(from, to, threshold, probability)
                     : null;
               }
            } else {
               return null;
            }
         }
      }
   }

   public String toConfigLine() {
      return this.fromBlockId + ";" + this.toBlockId + ";" + this.thresholdJ + ";" + this.probability;
   }
}
