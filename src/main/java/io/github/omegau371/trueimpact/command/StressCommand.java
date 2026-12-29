package io.github.omegau371.trueimpact.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.sable.StaticStressSystem;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Read-only inspection by dimension-local runtime ID, or nearest centre of mass. */
public final class StressCommand {
   private StressCommand() {}

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(Commands.literal("trueimpact")
         .then(Commands.literal("stress").requires(s -> s.hasPermission(2))
            .executes(ctx -> inspect(ctx.getSource(), -1))
            .then(Commands.argument("id", IntegerArgumentType.integer(0))
               .executes(ctx -> inspect(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"))))));
   }

   private static int inspect(CommandSourceStack source, int id) {
      var result = StaticStressSystem.inspect(source.getLevel(), source.getPosition(), id);
      var enabled = ImpactRuntimeConfig.STATIC_STRESS.enabled() && ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE
         && ImpactRuntimeConfig.GAMEPLAY_MODE.allowsStructureDamage();
      source.sendSuccess(() -> Component.translatableWithFallback("true_impact.stress.summary",
         "[TI] Body %s | %s | %s blocks, %s supports | periodic scans %s, damage permitted %s",
         result.id(), Component.translatableWithFallback("true_impact.stress." + result.status(), result.status()),
         result.blocks(), result.supports(), enabled, StaticStressSystem.damageAllowed()), false);
      if (result.peak() != null) {
         var peak = result.peak();
         var c = peak.cell();
         var mode = peak.mode().name().toLowerCase(Locale.ROOT);
         source.sendSuccess(() -> Component.translatableWithFallback("true_impact.stress.peak",
            "[TI] %s at local (%s, %s, %s) | %s× capacity | %s N, %s N·m",
            Component.translatableWithFallback("true_impact.stress." + mode, mode), c.x(), c.y(), c.z(),
            format(result.ratio()), format(peak.loadN()), format(peak.momentNm())), false);
      }
      return result.blocks() > 0 ? 1 : 0;
   }

   private static String format(double number) {
      return String.format(Locale.ROOT, "%.3f", number);
   }
}
