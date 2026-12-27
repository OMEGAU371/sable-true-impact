package io.github.omegau371.trueimpact.damage;

import io.github.omegau371.trueimpact.physics.ContactType;
import io.github.omegau371.trueimpact.physics.ImpactRecord;

public final class DamageResolver {
   private DamageResolver() {
   }

   public static DamageResolver.DamageEvent resolve(ImpactRecord impact) {
      return impact.contactType() != ContactType.ACTIVE_IMPACT ? DamageResolver.DamageEvent.NONE : DamageResolver.DamageEvent.NONE;
   }

   public static enum DamageEvent {
      NONE;
   }
}
