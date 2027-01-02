package io.github.omegau371.trueimpact.glue;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Always register the materials so saves survive changing the optional production recipes. */
public final class GlueContent {
    private static final String MOD_ID = "true_impact";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, MOD_ID);

    private static final DeferredItem<TubeItem> EMPTY = ITEMS.registerItem("empty_glue_tube", TubeItem::new);
    private static final DeferredItem<TubeItem> STANDARD = ITEMS.registerItem("construction_glue", TubeItem::new,
            new Item.Properties().durability(64));
    private static final DeferredItem<TubeItem> TOUGHENED = ITEMS.registerItem("advanced_construction_glue", TubeItem::new,
            new Item.Properties().durability(128));
    private static final DeferredItem<TubeItem> CREATIVE = ITEMS.registerItem("creative_construction_glue", TubeItem::new,
            new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

    static final Resin BLUE = new Resin("structural_resin", MapColor.TERRACOTTA_LIGHT_BLUE, 1200, 1800, 16);
    static final Resin BRONZE = new Resin("toughened_resin", MapColor.TERRACOTTA_ORANGE, 1450, 2700, 24);

    private GlueContent() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(GlueContent::populateTab);
        bus.addListener(GlueView::register);
        bus.addListener(GlueSettings::register);
    }

    private static void populateTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.TOOLS_AND_UTILITIES) return;
        event.accept(EMPTY.get());
        event.accept(STANDARD.get());
        event.accept(TOUGHENED.get());
        event.accept(CREATIVE.get());
    }

    public static int kind(ItemStack stack) {
        if (!(stack.getItem() instanceof TubeItem)) return -1;
        if (stack.is(STANDARD.get())) return 1;
        if (stack.is(TOUGHENED.get())) return 2;
        return stack.is(CREATIVE.get()) ? 3 : 0;
    }

    static ItemStack emptyTube() {
        return new ItemStack(EMPTY.get());
    }

    private static final class TubeItem extends Item {
        private static final ResourceLocation GLUE_SOUND = ResourceLocation.fromNamespaceAndPath("create", "slime_added");

        TubeItem(Properties properties) {
            super(properties);
        }

        // Match Super Glue's local positional cues without broadcasting them to bystanders.
        private static void playAt(ServerPlayer player, Vec3 point, SoundEvent sound, float volume, float pitch) {
            player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound),
                    SoundSource.BLOCKS, point.x, point.y, point.z, volume, pitch, player.getRandom().nextLong()));
        }

        // Consume the first click before an interactive block can open its own menu.
        @Override
        public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
            Player player = context.getPlayer();
            if (player == null || this == EMPTY.get() && !player.isCreative()) return InteractionResult.PASS;
            if (this == CREATIVE.get() && player.isCreative() && player.isShiftKeyDown())
                return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
            if (player instanceof ServerPlayer server) {
                var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), false);
                String result = GlueTool.click(server, context.getHand(), hit);
                boolean first = result.equals("started") || result.equals("creative_start");
                if (first || result.equals("applied") || result.equals("applying")) {
                    var point = GlueContact.worldCenter(server.serverLevel(), hit.getBlockPos());
                    var slime = BuiltInRegistries.SOUND_EVENT.getOptional(GLUE_SOUND).orElse(SoundEvents.SLIME_BLOCK_PLACE);
                    playAt(server, point, slime, .5f, first ? .85f : .95f);
                    playAt(server, point, SoundEvents.ITEM_FRAME_ADD_ITEM, .75f, 1);
                }
            }
            // Holding RMB must not turn the first point into an automatic confirmation.
            if (player.getItemInHand(context.getHand()) == stack) player.startUsingItem(context.getHand());
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity user) {
            return 72000;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (this == EMPTY.get() && !player.isCreative()) return InteractionResultHolder.pass(stack);
            if (this == CREATIVE.get() && player.isCreative() && player.isShiftKeyDown())
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            if (player instanceof ServerPlayer server) GlueTool.cancel(server, hand);
            player.startUsingItem(hand);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
            if (this == CREATIVE.get()) {
                var rule = GlueSettings.read(stack);
                lines.add(Component.translatable("tooltip.true_impact.glue.rule",
                        rule.unlimited() ? "∞" : rule.joules() + " J", Integer.bitCount(rule.mask()))
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (this != EMPTY.get()) {
                lines.add(Component.translatable("tooltip.true_impact.glue.preview").withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    static final class Resin {
        final DeferredHolder<FluidType, FluidType> type;
        private final DeferredHolder<Fluid, BaseFlowingFluid.Source> source;
        private final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing;
        private final DeferredBlock<LiquidBlock> block;
        private final int tickRate;

        Resin(String name, MapColor color, int density, int viscosity, int tickRate) {
            this.tickRate = tickRate;
            type = TYPES.register(name, () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid." + MOD_ID + "." + name).density(density).viscosity(viscosity)));
            source = FLUIDS.register(name, () -> new BaseFlowingFluid.Source(properties()));
            flowing = FLUIDS.register("flowing_" + name, () -> new BaseFlowingFluid.Flowing(properties()));
            block = BLOCKS.register(name, () -> new ResinBlock(source.get(), color));
        }

        private BaseFlowingFluid.Properties properties() {
            return new BaseFlowingFluid.Properties(type, source, flowing).block(block)
                    .tickRate(tickRate).slopeFindDistance(3).levelDecreasePerBlock(2).explosionResistance(100.0F);
        }
    }

    private static final class ResinBlock extends LiquidBlock {
        ResinBlock(FlowingFluid source, MapColor color) {
            super(source, BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).mapColor(color));
        }

        // Vanilla removes the source before asking for its bucket. These fluids have no bucket item.
        @Override
        public ItemStack pickupBlock(Player player, LevelAccessor level, BlockPos pos, BlockState state) {
            return ItemStack.EMPTY;
        }
    }
}
