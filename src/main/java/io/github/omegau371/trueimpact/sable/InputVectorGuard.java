package io.github.omegau371.trueimpact.sable;

final class InputVectorGuard {
   private InputVectorGuard() {
   }

   static boolean isFiniteInput(double fx, double fy, double fz) {
      return Double.isFinite(fx) && Double.isFinite(fy) && Double.isFinite(fz) ? Double.isFinite(Math.sqrt(fx * fx + fy * fy + fz * fz)) : false;
   }
}
