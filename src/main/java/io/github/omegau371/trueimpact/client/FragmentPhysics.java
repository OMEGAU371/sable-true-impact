package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.damage.MaterialPropertiesProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;

/** Per-burst estimates for visible fragments only. Never feed these back into structural damage. */
record FragmentPhysics(double density, double elasticity, double friction) {
   static final FragmentPhysics LIQUID = new FragmentPhysics(1000, 0, 0.85);

   static FragmentPhysics of(DebrisKind.Family family, MaterialClass material, float resistance) {
      // Relative effective densities for thin, porous and composite blocks, in the TI material scale.
      switch (family) {
         case GOLD, RAW_GOLD: return new FragmentPhysics(19300, 0.12, 0.48);
         case CARDBOARD, BOUND_BOARD: return new FragmentPhysics(280, 0.06, 0.69);
         case FOLIAGE, SAIL, ENVELOPE, CLOTH, HAY, SNOW: return new FragmentPhysics(180, 0.04, 0.78);
         case GEM, ROSE: return new FragmentPhysics(3200, 0.27, 0.43);
         case SLIME: return new FragmentPhysics(1050, 0.83, 0.72);
         case WATER, LAVA, HONEY, CHOCOLATE: return LIQUID;
         case MASONRY, ORE, MILL, CRUSHER, ROLLER: material = MaterialClass.STONE; break;
         case SEDIMENT: material = MaterialClass.SOFT_SOIL; break;
         case BAMBOO, WOOD_WINDOW, WHEEL, CHASSIS, COG, WOOD_ROTOR, BOARD, LOG: material = MaterialClass.WOOD; break;
         case GLASS, POTTERY: material = MaterialClass.BRITTLE; break;
         case COPPER, BRASS, ALLOY, METAL, AXLE, CHAIN, COIL, DRUM, WINCH, ALLOY_ROTOR, SMART_ROTOR,
            DRILL, SAW, FAN, MIXER, PRESS, ARM, CUTTER, FLYWHEEL, BEARING, DRIVE, MOTOR, RACK, BOGEY, RAIL,
            PIPE, CLEAR_PIPE, CASED_PIPE, SMART_PIPE, VALVE, PUMP, TANK, UNWINDOWED_TANK, CREATIVE_TANK,
            DRAIN, SPOUT, FLUID_PORT, BASIN, STEAM, WHISTLE, BACKTANK, ARMOURED_TANK, BURNER, VAULT:
            material = MaterialClass.METAL;
            break;
         default: break;
      }
      // Hardness only affects failure thresholds, which the burst already passed.
      var profile = MaterialPropertiesProfile.of(0, Float.isFinite(resistance) ? resistance : 0, material);
      return new FragmentPhysics(profile.densityKgM3(), profile.elasticity(), profile.friction());
   }

   FragmentPhysics withSable(double mass, double volume, double surfaceFriction, double restitution) {
      // Sable uses relative units. Preserve material differences even for blocks with the default 1/1.
      double ratio = Double.isFinite(mass) && mass >= 0 && Double.isFinite(volume) && volume > 0
         ? Math.clamp(mass / volume, 0.125, 8) : 1;
      double grip = Double.isFinite(surfaceFriction) ? Math.clamp(surfaceFriction, 0, 2) : 1;
      double rebound = Double.isFinite(restitution) ? Math.clamp(restitution, 0, 1) : 0;
      return new FragmentPhysics(density * Math.sqrt(ratio),
         elasticity + (1 - elasticity) * rebound, Math.min(0.95, friction * grip));
   }

   double airLoss(DebrisKind kind) {
      // Dense or thick pieces lose less velocity per tick. Gravity is independent of mass.
      if (kind != null && (kind.weight == 0 || kind == DebrisKind.SPARK || kind == DebrisKind.SOUL
         || WallFilm.of(kind) != null)) return 1;
      double thickness = kind == null ? 1 : kind.weight;
      return Math.clamp(Math.sqrt(2400 / (density * thickness)), 0.24, 3.8);
   }

   double bounce(DebrisKind kind) {
      if (kind == null) return Math.min(0.85, 0.8 * elasticity);
      return Math.min(0.9, kind.bounce * (0.8 + 0.8 * elasticity));
   }

   double tangential() {
      return 1 - 0.8 * friction;
   }
}
