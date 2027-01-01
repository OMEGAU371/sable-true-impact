package io.github.omegau371.trueimpact.glue;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Opaque, animated sprites shared by world blocks, tanks and recipe viewers. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class ResinTextures {
    private ResinTextures() {}

    @SubscribeEvent
    static void register(RegisterClientExtensionsEvent event) {
        register(event, GlueContent.BLUE);
        register(event, GlueContent.BRONZE);
    }

    private static void register(RegisterClientExtensionsEvent event, GlueContent.Resin resin) {
        ResourceLocation id = resin.type.getId().withPrefix("fluid/");
        event.registerFluidType(new Textures(id.withSuffix("_still"), id.withSuffix("_flow")), resin.type.get());
    }

    private record Textures(ResourceLocation still, ResourceLocation flow) implements IClientFluidTypeExtensions {
        @Override public ResourceLocation getStillTexture() { return still; }
        @Override public ResourceLocation getFlowingTexture() { return flow; }
    }
}
