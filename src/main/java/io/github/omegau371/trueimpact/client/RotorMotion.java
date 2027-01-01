package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.random.RandomGenerator;

/** Break a turning part at a point on its rim. All velocities here are in blocks/tick. */
final class RotorMotion {
   static final RotorMotion STOPPED = new RotorMotion(FragmentMotion.STILL, FragmentMotion.UP);
   private final FragmentMotion omega;
   private final FragmentMotion axis;
   private final FragmentMotion.Spray disk;
   private final double radius;
   final float roll;

   RotorMotion(FragmentMotion omega, FragmentMotion toCamera) {
      this.omega = omega;
      axis = omega.unitOrUp();
      disk = new FragmentMotion.Spray(axis);
      // Sample nearer the shaft of very fast rotors to keep the sweep bounded at the actual RPM.
      radius = Math.min(0.41, 2 / Math.sqrt(omega.lengthSquared()));
      var view = toCamera.unitOrUp();
      // A billboard shows the component around the line of sight. The launch itself is fully 3D.
      roll = (float)(omega.x() * view.x() + omega.y() * view.y() + omega.z() * view.z());
   }

   FragmentMotion offset(RandomGenerator random) {
      double distance = radius * random.nextDouble(0.49, 1.0);
      if (omega.lengthSquared() == 0) {
         // With no shaft direction, use a sphere and a purely radial fracture impulse.
         double y = random.nextDouble(-1, 1), angle = random.nextDouble() * Math.TAU;
         double r = Math.sqrt(1 - y * y);
         return new FragmentMotion(r * Math.cos(angle), y, r * Math.sin(angle)).scaled(distance);
      }
      return disk.sample(FragmentMotion.STILL, 1, 0, random).unitOrUp().scaled(distance);
   }

   FragmentMotion inherit(FragmentMotion source, FragmentMotion r) {
      var v = new FragmentMotion(omega.y()*r.z() - omega.z()*r.y(), omega.z()*r.x() - omega.x()*r.z(),
         omega.x()*r.y() - omega.y()*r.x());
      // A model point can be farther from the shaft than offset()'s speed-limited disk.
      // Preserve its real position and cap only the additional tangential speed.
      double speedSquared = v.lengthSquared();
      if (speedSquared > 4) v = v.scaled(2 / Math.sqrt(speedSquared));
      return new FragmentMotion(source.x() + v.x(), source.y() + v.y(), source.z() + v.z());
   }

   FragmentMotion launch(FragmentMotion source, FragmentMotion r, double spray, RandomGenerator random,
                         ParticleSettings options, FragmentMotion normal) {
      // Apply the player's spread and force only to scatter, never to the shaft or hull motion.
      var inherited = inherit(source, r);
      double radial = spray * (0.35 + random.nextDouble() * 0.65) / Math.sqrt(Math.max(1.0e-9, r.lengthSquared()));
      double axial = omega.lengthSquared() == 0 ? 0 : spray * (random.nextDouble() - 0.5);
      var scattered = new FragmentMotion(inherited.x() + r.x()*radial + axis.x()*axial,
         inherited.y() + r.y()*radial + axis.y()*axial,
         inherited.z() + r.z()*radial + axis.z()*axial);
      return options.launch(inherited, scattered, normal);
   }

   static boolean turns(DebrisKind.Family family, DebrisKind kind) {
      if (kind == null) return false;
      return switch (kind) {
         case HW_PIN, DRILL_FLUTE, DRILL_TIP, SAW_ARC, WHISK, IMPELLER, FLYWHEEL_RIM, PADDLE, CRUSHER_RIM,
            GRINDSTONE, BEARING_RACE, RACK_TOOTH, VALVE_ARC, VALVE_GATE, GEAR_TOOTH, WINCH_RIM -> true;
         case SHAFT_PIN -> family != DebrisKind.Family.SAW;
         case SAW_TOOTH -> family == DebrisKind.Family.SAW;
         case FAN_VANE -> family == DebrisKind.Family.FAN;
         case HINGE_PIN -> family == DebrisKind.Family.CRANK || family == DebrisKind.Family.STEAM;
         case BUSHING, STEEL_CHIP, WOOD_SLIVER, BRASS_SWARF, CHAIN_LINK -> switch (family) {
            case AXLE, COG, GEARBOX, BRASS_GEARBOX, DRIVE, BELT, CHAIN, FLYWHEEL, WHEEL, BEARING, CRUSHER, MILL -> true;
            default -> false;
         };
         default -> false;
      };
   }
}
