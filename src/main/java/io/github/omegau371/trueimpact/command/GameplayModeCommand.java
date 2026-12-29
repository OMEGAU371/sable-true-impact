package io.github.omegau371.trueimpact.command;

import com.mojang.brigadier.CommandDispatcher;
import io.github.omegau371.trueimpact.TrueImpactConfig;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.GameplayMode;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Operator-only session override. Never writes the server config. */
public final class GameplayModeCommand {
   private GameplayModeCommand() {}

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      var mode = Commands.literal("mode")
         .requires(source -> source.hasPermission(2))
         .executes(context -> show(context.getSource(), false));
      for (GameplayMode value : GameplayMode.values()) {
         mode.then(Commands.literal(value.id()).executes(context -> {
            TrueImpactMod.setGameplayMode(value);
            return show(context.getSource(), true);
         }));
      }
      mode.then(Commands.literal("reset").executes(context -> {
         TrueImpactMod.setGameplayMode(TrueImpactConfig.GAMEPLAY_MODE.get().mode());
         return show(context.getSource(), true);
      }));
      dispatcher.register(Commands.literal("trueimpact").then(mode));
   }

   private static int show(CommandSourceStack source, boolean changed) {
      GameplayMode mode = ImpactRuntimeConfig.GAMEPLAY_MODE;
      boolean shear = ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR && ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE
         && ImpactRuntimeConfig.ENABLE_PHYSICS_STRUCTURE_DAMAGE && ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING;
      source.sendSuccess(() -> Component.translatableWithFallback("true_impact.mode.status",
         "[TI] Server session mode %s | driving protection %s (%s m/s) | impact shear %s",
         TrueImpactConfig.ModeOption.valueOf(mode.name()).getTranslatedName(), ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED,
         ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS, shear), changed);
      return 1;
   }
}
