package io.github.omegau371.trueimpact.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import io.github.omegau371.trueimpact.diagnostic.ImpactPerformance;
import io.github.omegau371.trueimpact.storage.DamageSession;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Read-only, server-side rolling tick and damage metrics. */
public final class PerfCommand {
    private PerfCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("trueimpact")
                .then(Commands.literal("perf")
                        .requires(source -> source.hasPermission(2))
                        .executes(PerfCommand::execute)));
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        var stats = ImpactPerformance.snapshot();
        if (stats.samples() == 0) {
            send(source, "empty", "[TI] No complete server ticks yet.");
            return 0;
        }
        var tick = stats.tick();
        var damage = stats.damage();
        send(source, "tick", "[TI] Last %s ticks (Pre to Post) in ms | median %s, p95 %s, p99 %s, over 50 ms %s",
                stats.samples(), ms(tick.medianNs()), ms(tick.p95Ns()), ms(tick.p99Ns()), stats.slowTicks());
        send(source, "damage", "[TI] Damage processing (Post) in ms | median %s, p95 %s, p99 %s, max %s",
                ms(damage.medianNs()), ms(damage.p95Ns()), ms(damage.p99Ns()), ms(damage.maxNs()));
        send(source, "queues", "[TI] Raw events drained | world %s, sublevel %s, contraption %s, terrain contact %s",
                stats.world(), stats.sublevel(), stats.contraption(), stats.contacts());
        send(source, "shear", "[TI] Shear scans %s | bounding-box cells %s, peak per tick %s",
                stats.shearScans(), stats.shearCells(), stats.peakShearCells());
        send(source, "static", "[TI] Self-weight scans %s | bounding-box cells %s, peak per tick %s",
                stats.staticScans(), stats.staticCells(), stats.peakStaticCells());
        var store = DamageSession.stats();
        send(source, "storage", "[TI] Loaded sections %s/%s, impact records %s, dirty %s, pending %s, peak %s, crack packets %s, I/O failures %s",
                store.loaded(), store.sections(), store.records(), store.dirty(), store.pending(),
                store.peakPending(), store.packets(), store.failures());
        return 1;
    }

    private static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.3f", nanos / 1_000_000.0);
    }

    private static void send(CommandSourceStack source, String key, String fallback, Object... values) {
        source.sendSuccess(() -> Component.translatableWithFallback("true_impact.perf." + key, fallback, values), false);
    }
}
