package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.glue.GlueContent;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.glue.GlueSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class CreativeGlueInput {
    private static Hold pending;
    private CreativeGlueInput() {}

    record Hold(InteractionHand hand, ItemStack stack, int slot, int tick, boolean advanced,
                boolean focused, GlueSettings.Range range, GlueRule rule) {
        boolean valid(Minecraft mc) {
            return mc.player != null && mc.level != null && mc.player.isAlive() && mc.player.isCreative()
                    && mc.player.getInventory().selected == slot && mc.player.getItemInHand(hand) == stack
                    && (!focused || mc.isWindowActive()) && mc.getConnection() != null;
        }

        void send(int action, GlueRule next) {
            PacketDistributor.sendToServer(new GlueSettings(action, hand, slot, next.unlimited(), next.joules(),
                    next.mask(), range.min(), range.max()));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void press(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || !player.isCreative() || mc.screen != null || mc.getConnection() == null) return;
        if (pending == null) {
            boolean advanced = player.isShiftKeyDown() || mc.options.keyShift.isDown();
            var hand = event.getHand();
            // The main hand can consume the interaction before vanilla checks the off hand.
            if (advanced && GlueContent.kind(player.getMainHandItem()) != 3
                    && GlueContent.kind(player.getOffhandItem()) == 3) hand = InteractionHand.OFF_HAND;
            var stack = player.getItemInHand(hand);
            if (GlueContent.kind(stack) != 3 || !NetworkRegistry.hasChannel(mc.getConnection(), GlueSettings.TYPE.id())) return;
            if (!advanced && mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) return;
            pending = new Hold(hand, stack, player.getInventory().selected, player.tickCount, advanced,
                    mc.isWindowActive(), GlueSettings.range(), GlueSettings.read(stack));
        }
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var hold = pending;
        if (hold == null) return;
        var mc = Minecraft.getInstance();
        if (!hold.valid(mc) || mc.screen != null) {
            pending = null;
            return;
        }
        if (!hold.advanced()) {
            if (!mc.options.keyUse.isDown()) {
                pending = null;
                hold.send(GlueSettings.CANCEL_BOX, hold.rule());
                return;
            }
            if (mc.player.tickCount - hold.tick < 6) return;
        }
        pending = null;
        hold.send(GlueSettings.BEGIN, hold.rule());
        mc.setScreen(new CreativeGlueScreen(hold));
    }
}
