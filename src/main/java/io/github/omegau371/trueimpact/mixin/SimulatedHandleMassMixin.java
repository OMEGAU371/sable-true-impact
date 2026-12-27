package io.github.omegau371.trueimpact.mixin;

import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   targets = {"dev.simulated_team.simulated.content.blocks.handle.HandleBlockEntity$HandleConstraint"},
   remap = false
)
public abstract class SimulatedHandleMassMixin {
   @Unique
   private ServerSubLevel TI$currentSubLevel;

   @Inject(
      method = {"physicsTick"},
      at = {@At("HEAD")},
      require = 0
   )
   private void TI$captureSubLevel(ServerSubLevel subLevel, RigidBodyHandle handle, CallbackInfo ci) {
      this.TI$currentSubLevel = subLevel;
   }

   @Redirect(
      method = {"physicsTick"},
      at = @At(
         value = "INVOKE",
         target = "Ldev/ryanhcode/sable/api/physics/constraint/PhysicsConstraintHandle;setMotor(Ldev/ryanhcode/sable/api/physics/constraint/ConstraintJointAxis;DDDZD)V",
         remap = false
      ),
      require = 0
   )
   private void TI$scaledSetMotor(
      PhysicsConstraintHandle constraint, ConstraintJointAxis axis, double targetVelocity, double stiffness, double damping, boolean enabled, double maxForce
   ) {
      double scaledForce = maxForce;

      try {
         if (ImpactRuntimeConfig.ENABLE_HANDLE_MASS_GRADIENT && this.TI$currentSubLevel != null) {
            double structureMass = this.TI$currentSubLevel.getMassTracker().getMass();
            double playerMass = ImpactRuntimeConfig.PLAYER_DEFAULT_MASS_KG;
            if (Double.isFinite(structureMass) && structureMass > 0.0 && playerMass > 0.0) {
               scaledForce = maxForce * (playerMass / (playerMass + structureMass));
            }
         }
      } catch (Throwable var18) {
         scaledForce = maxForce;
      }

      constraint.setMotor(axis, targetVelocity, stiffness, damping, enabled, scaledForce);
   }
}
