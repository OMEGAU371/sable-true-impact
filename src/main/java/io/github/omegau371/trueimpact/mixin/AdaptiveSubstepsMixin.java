package io.github.omegau371.trueimpact.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import io.github.omegau371.trueimpact.sable.AdaptiveSubsteps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SubLevelPhysicsSystem.class, remap = false)
public abstract class AdaptiveSubstepsMixin {
    @Shadow private int currentSubstep;
    @Unique private final AdaptiveSubsteps trueImpact$predictor = new AdaptiveSubsteps();

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Ldev/ryanhcode/sable/sublevel/system/SubLevelPhysicsSystem;tickPipelinePhysics(Ldev/ryanhcode/sable/api/sublevel/ServerSubLevelContainer;)V",
        remap = false), require = 1, remap = false)
    private void trueImpact$step(SubLevelPhysicsSystem system, ServerSubLevelContainer container, Operation<Void> original) {
        var config = system.getConfig();
        int base = config.substepsPerTick;
        int steps = trueImpact$predictor.choose(system, container, base);
        if (steps == base) {
            original.call(system, container);
            return;
        }

        // Sable's dt, partial tick, Forge callbacks and final contact drain must all see
        // the same count. Only touch this dimension's runtime copy for this call.
        try {
            config.substepsPerTick = steps;
            original.call(system, container);
        } finally {
            config.substepsPerTick = base;
            currentSubstep = base;
        }
    }
}
