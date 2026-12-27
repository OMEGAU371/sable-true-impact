package io.github.omegau371.trueimpact.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.omegau371.trueimpact.damage.BlockDamageAccumulator;
import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.DamageState;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialResponsePlan;
import io.github.omegau371.trueimpact.damage.MaterialResponsePlanner;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public final class DamageCommand {
   private DamageCommand() {
   }

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("trueimpact")
            .then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("damage").requires(src -> src.hasPermission(2)))
                        .then(
                           ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("inspect")
                                    .then(
                                       Commands.argument("x", IntegerArgumentType.integer())
                                          .then(
                                             Commands.argument("y", IntegerArgumentType.integer())
                                                .then(Commands.argument("z", IntegerArgumentType.integer()).executes(DamageCommand::inspect))
                                          )
                                    ))
                                 .then(Commands.literal("last").executes(DamageCommand::inspectLast)))
                              .then(Commands.literal("here").executes(DamageCommand::inspectHere))
                        ))
                     .then(Commands.literal("clear").executes(DamageCommand::clear)))
                  .then(
                     ((LiteralArgumentBuilder)Commands.literal("breaking").then(Commands.literal("on").executes(DamageCommand::breakingOn)))
                        .then(Commands.literal("off").executes(DamageCommand::breakingOff))
                  )
            )
      );
   }

   private static int inspect(CommandContext<CommandSourceStack> ctx) {
      int x = IntegerArgumentType.getInteger(ctx, "x");
      int y = IntegerArgumentType.getInteger(ctx, "y");
      int z = IntegerArgumentType.getInteger(ctx, "z");
      ServerLevel level = ((CommandSourceStack)ctx.getSource()).getLevel();
      sendInspectResult((CommandSourceStack)ctx.getSource(), level, new BlockPos(x, y, z));
      return 1;
   }

   private static int inspectLast(CommandContext<CommandSourceStack> ctx) {
      BlockDamageAccumulator.Snapshot snap = BlockDamageAccumulator.lastUpdatedSnapshot();
      if (snap == null) {
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI damage] no damage recorded yet").withStyle(ChatFormatting.GRAY), false);
      } else {
         sendInspectResultFromSnapshot((CommandSourceStack)ctx.getSource(), snap);
      }

      return 1;
   }

   private static int inspectHere(CommandContext<CommandSourceStack> ctx) {
      CommandSourceStack source = (CommandSourceStack)ctx.getSource();

      ServerPlayer player;
      try {
         player = source.getPlayerOrException();
      } catch (CommandSyntaxException var5) {
         source.sendFailure(Component.literal("[TI damage] inspect here requires a player (not console)"));
         return 0;
      }

      HitResult hit = player.pick(4.5, 0.0F, false);
      if (hit.getType() != Type.BLOCK) {
         source.sendFailure(Component.literal("[TI damage] inspect here: no block targeted (aim at a block within 4.5 blocks)"));
         return 0;
      } else {
         BlockPos targetPos = ((BlockHitResult)hit).getBlockPos();
         sendInspectResult(source, source.getLevel(), targetPos);
         return 1;
      }
   }

   private static int clear(CommandContext<CommandSourceStack> ctx) {
      int before = BlockDamageAccumulator.entryCount();
      BlockDamageAccumulator.clear();
      List<CrackOverlayTracker.WorldClearAction> crackClears = CrackOverlayTracker.drainForClear();
      if (!crackClears.isEmpty()) {
         ServerLevel level = ((CommandSourceStack)ctx.getSource()).getLevel();
         String levelKey = level.dimension().location().toString();

         for (CrackOverlayTracker.WorldClearAction action : crackClears) {
            if (levelKey.equals(action.key().levelKey())) {
               BlockPos pos = new BlockPos(action.key().posX(), action.key().posY(), action.key().posZ());
               level.destroyBlockProgress(action.fakeBreakerId(), pos, -1);
            }
         }
      }

      int cracksCleared = crackClears.size();
      ((CommandSourceStack)ctx.getSource())
         .sendSuccess(
            () -> Component.literal("[TI damage] accumulator cleared (" + before + " entries, " + cracksCleared + " crack overlays)")
                  .withStyle(ChatFormatting.AQUA),
            false
         );
      return 1;
   }

   private static int breakingOn(CommandContext<CommandSourceStack> ctx) {
      ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = true;
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI damage] block breaking ENABLED").withStyle(ChatFormatting.GREEN), false);
      return 1;
   }

   private static int breakingOff(CommandContext<CommandSourceStack> ctx) {
      ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = false;
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("[TI damage] block breaking DISABLED").withStyle(ChatFormatting.GRAY), false);
      return 1;
   }

   private static void sendInspectResult(CommandSourceStack source, ServerLevel level, BlockPos pos) {
      String levelKey = level.dimension().location().toString();
      String blockId = resolveBlockId(level, pos);
      BlockDamageAccumulator.Snapshot snap = BlockDamageAccumulator.getSnapshot(levelKey, pos.getX(), pos.getY(), pos.getZ(), blockId);
      if (snap == null) {
         String text = DamageInspectFormatter.formatNoEntry(levelKey, pos.getX(), pos.getY(), pos.getZ(), blockId);
         source.sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GRAY), false);
      } else {
         sendInspectResultFromSnapshot(source, snap);
      }
   }

   private static void sendInspectResultFromSnapshot(CommandSourceStack source, BlockDamageAccumulator.Snapshot snap) {
      MaterialResponsePlan plan = MaterialResponsePlanner.plan(snap);
      boolean debrisDropped = MaterialResponsePlanner.hasDroppedDebris(snap.key());
      ChatFormatting color = colorForState(snap.damageState());
      String entryText = DamageInspectFormatter.formatEntry(snap);
      String planText = DamageInspectFormatter.formatPlan(plan, debrisDropped);
      source.sendSuccess(() -> Component.literal(entryText).withStyle(color), false);
      source.sendSuccess(() -> Component.literal(planText).withStyle(ChatFormatting.GRAY), false);
   }

   private static String resolveBlockId(ServerLevel level, BlockPos pos) {
      if (!level.hasChunkAt(pos)) {
         return "minecraft:air";
      } else {
         ResourceLocation loc = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
         return loc != null ? loc.toString() : "minecraft:air";
      }
   }

   static ChatFormatting colorForState(DamageState state) {
      return switch (state) {
         case INTACT -> ChatFormatting.GREEN;
         case BRUISED -> ChatFormatting.YELLOW;
         case CRACKED -> ChatFormatting.GOLD;
         case CRITICAL -> ChatFormatting.RED;
      };
   }
}
