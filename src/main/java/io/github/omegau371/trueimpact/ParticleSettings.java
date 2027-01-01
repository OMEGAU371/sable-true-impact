package io.github.omegau371.trueimpact;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One immutable snapshot per particle batch. These controls never change damage or rigid-body velocity. */
public record ParticleSettings(Density density, double lifetime, double spread, double force, boolean physics,
                               boolean mining, boolean adaptive, Map<String, Style> blocks, Map<String, Style> mods,
                               int limit, int burstLimit, double groundRestSeconds) {
   public static final int DEFAULT_LIMIT = 16_384;
   public static final int DEFAULT_BURST = 768;
   public static final double DEFAULT_REST_SECONDS = 5.0;

   public ParticleSettings(Density density, double lifetime, double spread, double force, boolean physics,
                           boolean mining, boolean adaptive, Map<String, Style> blocks, Map<String, Style> mods) {
      this(density, lifetime, spread, force, physics, mining, adaptive, blocks, mods, DEFAULT_LIMIT, DEFAULT_BURST, DEFAULT_REST_SECONDS);
   }

   public static final ParticleSettings DEFAULT = new ParticleSettings(Density.DEFAULT, 1, 1, 1, true, true, true, Map.of(), Map.of());

   public enum Density {
      OFF(0), SPARSE(0.25), MODERATE(0.6), DEFAULT(1), HIGH(1.4), FANCY(2);
      private final double multiplier;
      Density(double multiplier) { this.multiplier = multiplier; }
      public int amount(int count) {
         if (this == OFF || count <= 0) return 0;
         return Math.max(1, (int)Math.round(count * multiplier));
      }
   }

   public enum Style { AUTO, OFF, ADAPTIVE, GENERIC, VANILLA, WOOD, LOG, LEAVES, STONE, BRICK, METAL, GLASS, WOOL, GEM }

   public Style style(String namespace, String path) {
      if (!blocks.isEmpty()) {
         var exact = blocks.get(namespace + ":" + path);
         if (exact != null) return exact;
      }
      return mods.getOrDefault(namespace, Style.AUTO);
   }

   static Map<String, Style> rules(List<? extends String> lines, boolean block) {
      if (lines.isEmpty()) return Map.of();
      Map<String, Style> rules = new HashMap<>();
      for (String line : lines) {
         int eq = line.indexOf('=');
         if (eq < 1) continue;
         var id = line.substring(0, eq).strip().toLowerCase(Locale.ROOT);
         if (!id.matches(block ? "[a-z0-9_.-]+:[a-z0-9_./-]+" : "[a-z0-9_.-]+")) continue;
         try {
            rules.put(id, Style.valueOf(line.substring(eq+1).strip().toUpperCase(Locale.ROOT)));
         } catch (IllegalArgumentException ignored) {
            // Ignore an incomplete editor row without replacing valid settings.
         }
      }
      return Map.copyOf(rules);
   }

   public int groundRestTicks() {
      return (int)Math.round(20 * groundRestSeconds * lifetime);
   }

   public int ticks(int ticks) { return Math.max(1, (int)Math.round(ticks * lifetime)); }

   /** Scale the local ejection only. Preserve the velocity inherited from a moving source. */
   public FragmentMotion launch(FragmentMotion origin, FragmentMotion v, FragmentMotion normal) {
      if (force == 1 && spread == 1) return v;
      if (force == 0) return origin;
      double x = v.x() - origin.x(), y = v.y() - origin.y(), z = v.z() - origin.z();
      double along = (x * normal.x() + y * normal.y() + z * normal.z()) * (1 - spread);
      return new FragmentMotion(origin.x() + force * (x * spread + normal.x() * along),
         origin.y() + force * (y * spread + normal.y() * along),
         origin.z() + force * (z * spread + normal.z() * along));
   }
}
