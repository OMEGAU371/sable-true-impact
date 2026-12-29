package io.github.omegau371.trueimpact.damage;

public record DeferredDamageEvent(
   long serverTick,
   String levelKey,
   String victimBlock,
   int posX,
   int posY,
   int posZ,
   MaterialThresholdProfile.MaterialClass materialClass,
   double kImpact,
   double threshold,
   VictimInfo.Source source,
   VictimInfo.Confidence confidence,
   double impactDirX,
   double impactDirY,
   double impactDirZ,
   double contactNormalX,
   double contactNormalY,
   double contactNormalZ,
   double tangentialSpeedMs
) {
   public DeferredDamageEvent(
      long serverTick,
      String levelKey,
      String victimBlock,
      int posX,
      int posY,
      int posZ,
      MaterialThresholdProfile.MaterialClass materialClass,
      double kImpact,
      double threshold,
      VictimInfo.Source source,
      VictimInfo.Confidence confidence
   ) {
      this(
         serverTick,
         levelKey,
         victimBlock,
         posX,
         posY,
         posZ,
         materialClass,
         kImpact,
         threshold,
         source,
         confidence,
         Double.NaN,
         Double.NaN,
         Double.NaN,
         Double.NaN,
         Double.NaN,
         Double.NaN,
         Double.NaN
      );
   }

   public DeferredDamageEvent(
      long serverTick,
      String levelKey,
      String victimBlock,
      int posX,
      int posY,
      int posZ,
      MaterialThresholdProfile.MaterialClass materialClass,
      double kImpact,
      double threshold,
      VictimInfo.Source source,
      VictimInfo.Confidence confidence,
      double impactDirX,
      double impactDirY,
      double impactDirZ
   ) {
      this(
         serverTick,
         levelKey,
         victimBlock,
         posX,
         posY,
         posZ,
         materialClass,
         kImpact,
         threshold,
         source,
         confidence,
         impactDirX,
         impactDirY,
         impactDirZ,
         Double.NaN,
         Double.NaN,
         Double.NaN,
         Double.NaN
      );
   }

   public boolean hasDirection() {
      return Double.isFinite(this.impactDirX);
   }

   public boolean hasContactNormal() {
      return Double.isFinite(this.contactNormalX);
   }

   public boolean hasTangentialSpeed() {
      return Double.isFinite(this.tangentialSpeedMs);
   }

   public DeferredDamageEvent withThreshold(double newThreshold) {
      return withMaterial(this.materialClass, newThreshold);
   }

   /** Keep the real block ID for validation, drops and damage keys. */
   public DeferredDamageEvent withMaterial(MaterialThresholdProfile.MaterialClass material, double newThreshold) {
      return new DeferredDamageEvent(
         this.serverTick,
         this.levelKey,
         this.victimBlock,
         this.posX,
         this.posY,
         this.posZ,
         material,
         this.kImpact,
         newThreshold,
         this.source,
         this.confidence,
         this.impactDirX,
         this.impactDirY,
         this.impactDirZ,
         this.contactNormalX,
         this.contactNormalY,
         this.contactNormalZ,
         this.tangentialSpeedMs
      );
   }

   public DeferredDamageEvent withKImpact(double newKImpact) {
      return new DeferredDamageEvent(
         this.serverTick,
         this.levelKey,
         this.victimBlock,
         this.posX,
         this.posY,
         this.posZ,
         this.materialClass,
         newKImpact,
         this.threshold,
         this.source,
         this.confidence,
         this.impactDirX,
         this.impactDirY,
         this.impactDirZ,
         this.contactNormalX,
         this.contactNormalY,
         this.contactNormalZ,
         this.tangentialSpeedMs
      );
   }

   public DeferredDamageEvent withDirection(double dx, double dy, double dz) {
      return new DeferredDamageEvent(
         this.serverTick,
         this.levelKey,
         this.victimBlock,
         this.posX,
         this.posY,
         this.posZ,
         this.materialClass,
         this.kImpact,
         this.threshold,
         this.source,
         this.confidence,
         dx,
         dy,
         dz,
         this.contactNormalX,
         this.contactNormalY,
         this.contactNormalZ,
         this.tangentialSpeedMs
      );
   }
}
