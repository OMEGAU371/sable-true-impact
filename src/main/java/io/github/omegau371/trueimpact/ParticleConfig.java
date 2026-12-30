package io.github.omegau371.trueimpact;

import io.github.omegau371.trueimpact.ParticleSettings.Density;
import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Client options. No client classes are referenced during dedicated server registration. */
public final class ParticleConfig {
   private ParticleConfig() {}

   /** Keep the NeoForge translation adapter separate from the pure effect calculations. */
   public enum Preset implements net.neoforged.neoforge.common.TranslatableEnum {
      OFF(Density.OFF), SPARSE(Density.SPARSE), MODERATE(Density.MODERATE),
      DEFAULT(Density.DEFAULT), HIGH(Density.HIGH), FANCY(Density.FANCY);
      private final Density density;
      Preset(Density density) { this.density = density; }
      @Override public net.minecraft.network.chat.Component getTranslatedName() {
         return net.minecraft.network.chat.Component.translatable("true_impact.configuration.density." + name().toLowerCase(java.util.Locale.ROOT));
      }
   }

   public static final ModConfigSpec SPEC;
   public static final ModConfigSpec.EnumValue<Preset> DENSITY;
   public static final ModConfigSpec.DoubleValue LIFETIME, SPREAD, FORCE;
   public static final ModConfigSpec.BooleanValue PHYSICS, ADAPTIVE;
   public static final ModConfigSpec.IntValue MINING;
   public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCKS, MODS;

   static {
      var b = new ModConfigSpec.Builder();
      b.push("particles");
      DENSITY = b.comment("TI effect density within the vanilla particle setting and client budget.")
         .defineEnum("effectDensity", Preset.DEFAULT);
      LIFETIME = b.comment("Multiply debris flight limit, ground rest, dust and wisp duration.")
         .defineInRange("particleLifetime", 1.0, 0.1, 4.0);
      SPREAD = b.comment("Sideways spread relative to the struck face. Zero produces a narrow jet.")
         .defineInRange("splashSpread", 1.0, 0.0, 3.0);
      FORCE = b.comment("Local ejection speed. Inherited structure motion is preserved.")
         .defineInRange("splashForce", 1.0, 0.0, 3.0);
      PHYSICS = b.comment("Use material bounce, drag, adhesion and surface friction. Off keeps basic solid collision.")
         .define("particlePhysics", true);
      MINING = b.comment("1 adds tool-speed particles to vanilla mining. 0 leaves only vanilla particles.")
         .defineInRange("miningParticles", 1, 0, 1);
      ADAPTIVE = b.comment("Infer unrecognised blocks from crafting recipes and material hints.")
         .define("adaptiveParticles", true);
      BLOCKS = b.comment("Example: minecraft:iron_trapdoor=generic. Exact IDs take priority over namespaces.",
            "Styles: auto, off, adaptive, generic, vanilla, wood, log, leaves, stone, brick, metal, glass, wool, gem.")
         .defineListAllowEmpty("blockParticles", List.<String>of(), () -> "minecraft:oak_planks=auto", x -> x instanceof String);
      MODS = b.comment("Example: create=auto. Same styles as blockParticles. Last valid match wins.")
         .defineListAllowEmpty("modParticles", List.<String>of(), () -> "create=auto", x -> x instanceof String);
      b.pop();
      SPEC = b.build();
   }

   private static List<? extends String> previousBlocks = List.of(), previousMods = List.of();
   private static ParticleSettings cached = ParticleSettings.DEFAULT;

   public static ParticleSettings current() {
      if (!SPEC.isLoaded()) return ParticleSettings.DEFAULT;
      var old = cached;
      var blocks = BLOCKS.get();
      var mods = MODS.get();
      if (old.density() == DENSITY.get().density && old.lifetime() == LIFETIME.get() && old.spread() == SPREAD.get()
            && old.force() == FORCE.get() && old.physics() == PHYSICS.get() && old.mining() == (MINING.get() == 1)
            && old.adaptive() == ADAPTIVE.get() && previousBlocks.equals(blocks) && previousMods.equals(mods)) return old;
      previousBlocks = List.copyOf(blocks);
      previousMods = List.copyOf(mods);
      return cached = new ParticleSettings(DENSITY.get().density, LIFETIME.get(), SPREAD.get(), FORCE.get(),
         PHYSICS.get(), MINING.get() == 1, ADAPTIVE.get(), ParticleSettings.rules(blocks, true), ParticleSettings.rules(mods, false));
   }
}
