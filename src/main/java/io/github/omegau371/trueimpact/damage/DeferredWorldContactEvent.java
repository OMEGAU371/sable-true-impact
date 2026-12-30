package io.github.omegau371.trueimpact.damage;

public record DeferredWorldContactEvent(String levelKey, double worldCpX, double worldCpY, double worldCpZ, double kImpact, int sourceId, boolean fastImpact) {
   public DeferredWorldContactEvent(String level, double x, double y, double z, double energy, int id) {
      this(level, x, y, z, energy, id, false);
   }

   public DeferredWorldContactEvent(String level, double x, double y, double z, double energy) {
      this(level, x, y, z, energy, -1);
   }
}
