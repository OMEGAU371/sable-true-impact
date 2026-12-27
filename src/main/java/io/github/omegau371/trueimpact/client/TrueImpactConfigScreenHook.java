package io.github.omegau371.trueimpact.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(
   modid = "true_impact",
   bus = Bus.MOD,
   value = {Dist.CLIENT}
)
public final class TrueImpactConfigScreenHook {
   private TrueImpactConfigScreenHook() {
   }

   @SubscribeEvent
   static void onClientSetup(FMLClientSetupEvent event) {
      ModList.get()
         .getModContainerById("true_impact")
         .ifPresent(
            container -> container.registerExtensionPoint(
                  IConfigScreenFactory.class,
                  (IConfigScreenFactory)(mod, parent) -> new ConfigurationScreen(mod, parent, TrueImpactConfigurationSectionScreen::new)
               )
         );
   }
}
