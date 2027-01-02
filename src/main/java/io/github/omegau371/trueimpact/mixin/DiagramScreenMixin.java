package io.github.omegau371.trueimpact.mixin;

import io.github.omegau371.trueimpact.client.DiagramBridge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both the full sheet and its zoom note call this after drawing their own framebuffer. */
@Pseudo
@Mixin(targets = "dev.simulated_team.simulated.content.entities.diagram.screen.DiagramScreen", remap = false)
public abstract class DiagramScreenMixin implements DiagramBridge.Attached {
    @Inject(method = "renderArrows(Lnet/minecraft/client/gui/GuiGraphics;IIIILorg/joml/Quaternionfc;"
            + "Lorg/joml/Vector3dc;Lorg/joml/Matrix4fc;II)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void ti$drawSeams(GuiGraphics g, int mouseX, int mouseY, int x, int y, Quaternionfc orientation,
                              Vector3dc camera, Matrix4fc projection, int width, int height, CallbackInfo ci) {
        if (DiagramBridge.draw((Screen)(Object)this, g, mouseX, mouseY, x, y,
                orientation, camera, projection, width, height)) ci.cancel();
    }
}
