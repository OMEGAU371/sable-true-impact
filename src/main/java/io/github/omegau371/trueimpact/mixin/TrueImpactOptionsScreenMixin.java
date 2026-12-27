package io.github.omegau371.trueimpact.mixin;

import io.github.omegau371.trueimpact.client.TrueImpactConfigurationSectionScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin({OptionsScreen.class})
public abstract class TrueImpactOptionsScreenMixin extends Screen {
   protected TrueImpactOptionsScreenMixin(Component title) {
      super(title);
   }

   @Redirect(
      method = {"init"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/layouts/LinearLayout;addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;",
         ordinal = 0
      ),
      slice = @Slice(
         from = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/layouts/LinearLayout;horizontal()Lnet/minecraft/client/gui/layouts/LinearLayout;"
         )
      )
   )
   @Unique
   private LayoutElement trueImpact$addFovButtonWithSettings(LinearLayout linearLayout, LayoutElement fovButton) {
      if (this.minecraft.level != null && this.minecraft.hasSingleplayerServer()) {
         LinearLayout stack = LinearLayout.vertical().spacing(5);
         stack.addChild(fovButton);
         stack.addChild(
            Button.builder(
                  Component.translatable("true_impact.optionsButton"),
                  button -> ModList.get()
                        .getModContainerById("true_impact")
                        .ifPresent(container -> this.minecraft.setScreen(new ConfigurationScreen(container, this, TrueImpactConfigurationSectionScreen::new)))
               )
               .size(150, 20)
               .build()
         );
         return linearLayout.addChild(stack);
      } else {
         return linearLayout.addChild(fovButton);
      }
   }
}
