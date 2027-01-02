package io.github.omegau371.trueimpact.glue;

import io.github.omegau371.trueimpact.TrueImpactConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Editing is bound to the held item on the server. No arbitrary stack data crosses the wire. */
public record GlueSettings(int action, InteractionHand hand, int slot, boolean unlimited, long joules,
                           int mask, long min, long max) implements CustomPacketPayload {
    public static final int BEGIN = 0, SAVE = 1, CANCEL_BOX = 2, CANCEL_EDIT = 3;
    private static final String KEY = "true_impact:creative_glue";
    public static final Type<GlueSettings> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "glue_settings"));
    private static final StreamCodec<RegistryFriendlyByteBuf, GlueSettings> CODEC = StreamCodec.ofMember(
            GlueSettings::write, in -> new GlueSettings(in.readByte(), in.readBoolean() ? InteractionHand.OFF_HAND
                    : InteractionHand.MAIN_HAND, in.readByte(), in.readBoolean(), in.readLong(), in.readUnsignedByte(),
                    in.readLong(), in.readLong()));

    public record Range(long min, long max) {
        public boolean contains(GlueRule rule) {
            return rule.unlimited() || rule.joules() >= min && rule.joules() <= max;
        }
    }

    public static Range range() {
        long a = TrueImpactConfig.GLUE_MIN_J.get(), b = TrueImpactConfig.GLUE_MAX_J.get();
        return new Range(Math.min(a, b), Math.max(a, b));
    }

    public static GlueRule read(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(KEY)) return GlueRule.DEFAULT;
        var tag = data.copyTag().getCompound(KEY);
        boolean unlimited = tag.getBoolean("unlimited");
        long joules = tag.getLong("joules");
        int mask = tag.getInt("mask");
        return GlueRule.valid(unlimited, joules, mask) ? new GlueRule(unlimited, joules, mask) : GlueRule.DEFAULT;
    }

    static void store(ItemStack stack, GlueRule rule) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            if (rule.equals(GlueRule.DEFAULT)) {
                data.remove(KEY);
                return;
            }
            var tag = new CompoundTag();
            tag.putBoolean("unlimited", rule.unlimited());
            tag.putLong("joules", rule.joules());
            tag.putInt("mask", rule.mask());
            data.put(KEY, tag);
        });
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(TYPE, CODEC, (edit, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) GlueTool.edit(player, edit);
        });
    }

    private void write(RegistryFriendlyByteBuf out) {
        out.writeByte(action).writeBoolean(hand == InteractionHand.OFF_HAND).writeByte(slot)
                .writeBoolean(unlimited).writeLong(joules).writeByte(mask).writeLong(min).writeLong(max);
    }

    @Override public Type<GlueSettings> type() { return TYPE; }
}
