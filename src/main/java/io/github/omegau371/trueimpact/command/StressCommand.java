package io.github.omegau371.trueimpact.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.sable.StaticStressSystem;
import io.github.omegau371.trueimpact.stress.SupportStress;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Read-only inspection by dimension-local runtime ID, or nearest centre of mass. */
public final class StressCommand {
   private StressCommand() {}

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      var body = Commands.argument("id", IntegerArgumentType.integer(0))
         .executes(ctx -> joints(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"), null))
         .then(Commands.argument("x", IntegerArgumentType.integer())
            .then(Commands.argument("y", IntegerArgumentType.integer())
               .then(Commands.argument("z", IntegerArgumentType.integer())
                  .executes(ctx -> joints(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"),
                     new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "y"),
                        IntegerArgumentType.getInteger(ctx, "z")))))));
      dispatcher.register(Commands.literal("trueimpact")
         .then(Commands.literal("stress").requires(s -> s.hasPermission(2))
            .executes(ctx -> inspect(ctx.getSource(), -1))
            .then(Commands.literal("joints").executes(ctx -> joints(ctx.getSource(), -1, null)).then(body))
            .then(Commands.argument("id", IntegerArgumentType.integer(0))
               .executes(ctx -> inspect(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "id"))))));
   }

   private static int inspect(CommandSourceStack source, int id) {
      var result = StaticStressSystem.inspect(source.getLevel(), source.getPosition(), id);
      return summary(source, result);
   }

   private static int summary(CommandSourceStack source, StaticStressSystem.Reading result) {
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

   private static int joints(CommandSourceStack source, int id, BlockPos local) {
      var result = StaticStressSystem.inspectJoints(source.getLevel(), source.getPosition(), id);
      summary(source, result);
      var sample = result.sample();
      if (sample == null) return 0;
      var shown = sample.joints().stream()
         .filter(j -> local == null || matches(local, j.low()) || matches(local, j.high()))
         .sorted(Comparator.comparingDouble(SupportStress.Joint::ratio).reversed())
         .limit(local == null ? 3 : 6).toList();
      source.sendSuccess(() -> Component.translatableWithFallback("true_impact.stress.joints",
         "[TI] %s sampled joints, %s shown, %s unsupported blocks excluded",
         sample.joints().size(), shown.size(), sample.unsupportedCells()), false);
      for (var joint : shown) {
         source.sendSuccess(() -> Component.translatableWithFallback("true_impact.stress.joint",
            "%s ↔ %s | %s ×%s | area %s m² | demand/capacity %s/%s J | section %s N, %s N·m",
            coordinates(joint.low()), coordinates(joint.high()),
            Component.translatable("true_impact.stress." + joint.mode().name().toLowerCase(Locale.ROOT)),
            format(joint.ratio()), format(joint.area()), format(joint.demandJ()), format(joint.capacityJ()),
            format(joint.loadN()), format(joint.momentNm())), false);
      }
      return shown.size();
   }

   private static boolean matches(BlockPos at, SupportStress.Cell cell) {
      return at.getX() == cell.x() && at.getY() == cell.y() && at.getZ() == cell.z();
   }

   private static String coordinates(SupportStress.Cell cell) {
      return "(" + cell.x() + ", " + cell.y() + ", " + cell.z() + ")";
   }

   private static String format(double number) {
      return String.format(Locale.ROOT, "%.3f", number);
   }
}
