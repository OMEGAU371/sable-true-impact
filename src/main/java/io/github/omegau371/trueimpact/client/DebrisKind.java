package io.github.omegau371.trueimpact.client;

import java.util.Locale;

/** Small, purely visual fragments. Motion coefficients apply after inheriting the source velocity. */
enum DebrisKind {
   //         weight drag   bounce spin  base rest time after landing (ticks)
   BRICK(      1.15, 0.98, 0.14, 0.17F, 18),
   RUBBLE(     1.00, 0.96, 0.23, 0.25F, 14),
   LEAF(       0.19, 0.87, 0.11F),
   LEAF_BIRCH( 0.14, 0.86, 0.14F),
   LEAF_SPRUCE(0.36, 0.94, 0.21F),
   LEAF_CHERRY(0.10, 0.84, 0.09F),
   LEAF_JUNGLE(0.28, 0.88, 0.08F),
   LEAF_ACACIA(0.22, 0.90, 0.18F),
   LEAF_DARK_OAK(0.26, 0.89, 0.10F),
   LEAF_MANGROVE(0.25, 0.91, 0.13F),
   LEAF_AZALEA(0.16, 0.86, 0.16F),
   LEAF_FLOWERING(0.18, 0.86, 0.12F),
   TWIG(       0.76, 0.94, 0.20, 0.26F, 19),
   SPLINTER(   0.62, 0.92, 0.23, 0.29F, 18),
   BARK(       0.53, 0.91, 0.15, 0.18F, 22),
   FIBRE(      0.15, 0.84, 0.00, 0.15F, 31),
   YARN(       0.65, 0.94, 0.34, 0.24F, 22),
   SHARD(      0.98, 0.97, 0.31, 0.41F, 13),
   SLIVER(     0.78, 0.95, 0.21, 0.51F, 10),
   SLATE(      0.94, 0.93, 0.12, 0.34F, 17),
   PEBBLE(     1.17, 0.98, 0.36, 0.21F, 20),
   CRYSTAL(    0.86, 0.96, 0.28, 0.46F, 19),
   DIAMOND(CRYSTAL),
   DIAMOND_CHIP(CRYSTAL),
   EMERALD(CRYSTAL),
   EMERALD_CHIP(CRYSTAL),
   GOLD_CURL(  0.59, 0.94, 0.09, 0.36F, 22),
   GOLD_FLAKE( 0.32, 0.90, 0.02, 0.27F, 25),
   GOLD_NUGGET(1.24, 0.98, 0.16, 0.22F, 18),
   GOLD_GRIT(  0.91, 0.96, 0.21, 0.34F, 16),
   SAIL_CORNER(0.25, 0.88, 0.00, 0.12F, 27),
   CANVAS_STRIP(0.18, 0.85, 0.00, 0.19F, 24),
   ENVELOPE_PATCH(0.22, 0.87, 0.00, 0.10F, 28),
   SHAFT_PIN(  1.09, 0.98, 0.37, 0.42F, 15),
   SOUL(       0.20, 0.88, 0.00, 0.01F, 13),
   FLINT(      1.08, 0.97, 0.18, 0.23F, 15),
   SHAVING(    0.92, 0.97, 0.38, 0.39F, 16),
   STRAW(      0.31, 0.89, 0.02, 0.24F, 26),
   CERAMIC(    1.00, 0.97, 0.24, 0.37F, 15),
   PAPER(      0.21, 0.86, 0.00, 0.13F, 28),
   SPARK(      0.89, 0.94, 0.32, 0.20F, 6),
   FLAKE(      0.13, 0.83, 0.00, 0.08F, 30);

   final double weight, drag, bounce;
   final float spin;
   final int rest;
   final String texture;
   final boolean leaf;

   DebrisKind(DebrisKind motion) {
      this(motion.weight, motion.drag, motion.bounce, motion.spin, motion.rest);
   }

   DebrisKind(double weight, double drag, float spin) {
      this(weight, drag, 0.0, spin, FragmentFlight.REST);
   }

   DebrisKind(double weight, double drag, double bounce, float spin, int rest) {
      this.weight = weight;
      this.drag = drag;
      this.bounce = bounce;
      this.spin = spin;
      this.rest = rest;
      this.leaf = name().startsWith("LEAF");
      this.texture = "impact/debris/" + name().toLowerCase(Locale.ROOT);
   }

   int pixels() {
      return leaf ? 2 : this == TWIG ? 3 : this == SPARK ? 1 : 6;
   }

   float halfWidth() {
      return pixels() / 32F;
   }

   /** Multiply the actual leaf texture by the block tint at the burst, once per event. */
   static int foliageColor(int sprite, int tint) {
      int r = (sprite >> 16 & 255) * (tint >> 16 & 255) / 255;
      int g = (sprite >> 8 & 255) * (tint >> 8 & 255) / 255;
      int b = (sprite & 255) * (tint & 255) / 255;
      return (r << 16) | (g << 8) | b;
   }

   static int glassColor(int sampled, int dye) {
      // Light gray stained glass is exactly #999999. Only -1 means no visible texels.
      if (sampled != -1) return sampled;
      return dye != -1 ? dye & 0xffffff : 0xbfe6f6;
   }

   boolean floats() {
      return weight < 0.4;
   }

   static DebrisKind leaf(String path) {
      return switch (path) {
         case "birch_leaves" -> LEAF_BIRCH;
         case "spruce_leaves" -> LEAF_SPRUCE;
         case "cherry_leaves" -> LEAF_CHERRY;
         case "jungle_leaves" -> LEAF_JUNGLE;
         case "acacia_leaves" -> LEAF_ACACIA;
         case "dark_oak_leaves" -> LEAF_DARK_OAK;
         case "mangrove_leaves" -> LEAF_MANGROVE;
         case "azalea_leaves" -> LEAF_AZALEA;
         case "flowering_azalea_leaves" -> LEAF_FLOWERING;
         default -> LEAF;
      };
   }

   enum Family {
      DEFAULT, BRICKWORK, FOLIAGE, BOARD, LOG, CLOTH, GLASS, ROCK, LAYERED, COBBLE, GEM, SCULK, METAL,
      GOLD, RAW_GOLD, SAIL, ENVELOPE, ENVELOPE_SHAFT, HAY, POTTERY, BOOK, SNOW;

      boolean shedsRockDust(boolean stone, String path) {
         return switch (this) {
            case ROCK, LAYERED, COBBLE, BRICKWORK -> true;
            case DEFAULT -> stone && !path.endsWith("_concrete");
            default -> false;
         };
      }

      DebrisKind piece(String path, int index) {
         return switch (this) {
            case BRICKWORK -> index % 3 == 0 ? BRICK : RUBBLE;
            case FOLIAGE -> index % 5 == 3 ? TWIG : leaf(path);
            case BOARD -> SPLINTER;
            case LOG -> switch (index % 5) {
               case 1 -> BARK;
               case 3 -> TWIG;
               default -> SPLINTER;
            };
            case CLOTH -> index % 3 == 1 ? YARN : FIBRE;
            case GLASS -> index % 2 == 0 ? SHARD : SLIVER;
            case LAYERED -> index % 3 == 2 ? null : SLATE;
            case COBBLE -> index % 3 == 2 ? null : PEBBLE;
            // Keep the first facet visible even if the client grants a single particle.
            case GEM -> switch (path) {
               case "diamond_block" -> index % 3 == 0 ? DIAMOND : DIAMOND_CHIP;
               case "emerald_block" -> index % 3 == 0 ? EMERALD : EMERALD_CHIP;
               default -> CRYSTAL;
            };
            case GOLD -> index % 3 == 0 ? GOLD_CURL : GOLD_FLAKE;
            case RAW_GOLD -> index % 3 == 0 ? GOLD_NUGGET : GOLD_GRIT;
            case SAIL -> index % 3 == 0 ? SAIL_CORNER : CANVAS_STRIP;
            case ENVELOPE -> index % 3 == 0 ? ENVELOPE_PATCH : CANVAS_STRIP;
            case ENVELOPE_SHAFT -> switch (index % 4) {
               case 0 -> ENVELOPE_PATCH;
               case 3 -> SHAFT_PIN;
               default -> CANVAS_STRIP;
            };
            case SCULK -> index == 0 ? SOUL : null;
            case ROCK -> index % 3 == 0 ? FLINT : null;
            case METAL -> index % 4 == 1 ? SHAVING : null;
            case HAY -> STRAW;
            case POTTERY -> CERAMIC;
            case BOOK -> index % 4 == 3 ? SPLINTER : PAPER;
            case SNOW -> FLAKE;
            default -> null;
         };
      }

      static Family identify(String namespace, String path) {
         switch (namespace) {
            case "minecraft" -> {
               if (path.equals("gold_block")) return GOLD;
               if (path.equals("raw_gold_block")) return RAW_GOLD;
            }
            case "create" -> {
               if (dyed(path, "_sail")) return SAIL;
            }
            case "simulated" -> {
               if (dyed(path, "_symmetric_sail")) return SAIL;
            }
            case "aeronautics" -> {
               if (dyed(path, "_envelope")) return ENVELOPE;
               if (dyed(path, "_envelope_encased_shaft")) return ENVELOPE_SHAFT;
            }
         }
         return identify(path);
      }

      private static boolean dyed(String path, String suffix) {
         if (!path.endsWith(suffix)) return false;
         return switch (path.substring(0, path.length() - suffix.length())) {
            case "white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
               "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink" -> true;
            default -> false;
         };
      }

      static Family identify(String path) {
         if (path.equals("sculk") || path.startsWith("sculk_") || path.equals("calibrated_sculk_sensor")) return SCULK;
         if (path.equals("diamond_block") || path.equals("emerald_block")) return GEM;
         if (path.equals("amethyst_block") || path.equals("budding_amethyst") || path.equals("amethyst_cluster")
            || path.endsWith("_amethyst_bud") || path.equals("quartz_block") || path.equals("quartz_pillar")
            || path.equals("smooth_quartz") || path.equals("chiseled_quartz_block")
            || path.endsWith("_crystal") || path.endsWith("_crystal_block") || path.endsWith("_crystal_cluster")) return GEM;
         if (path.startsWith("deepslate_") && path.endsWith("_ore")) return LAYERED;
         if (path.equals("cobblestone") || path.equals("mossy_cobblestone") || path.startsWith("cobblestone_")
            || path.startsWith("mossy_cobblestone_")) return COBBLE;
         if (path.endsWith("_leaves")) return FOLIAGE;
         if (path.endsWith("_wool") || path.endsWith("_carpet") && !path.contains("moss")) return CLOTH;
         if (path.startsWith("stripped_") || path.endsWith("_planks")) return BOARD;
         if (path.endsWith("_log") || path.endsWith("_wood") || path.equals("crimson_stem")
            || path.equals("warped_stem") || path.endsWith("_hyphae")) return LOG;
         if (path.equals("glass") || path.equals("glass_pane") || path.endsWith("_glass")
            || path.endsWith("_glass_pane") || path.equals("ice") || path.endsWith("_ice")) return GLASS;
         if (path.equals("bricks") || path.endsWith("_bricks") || path.startsWith("brick_") || path.contains("_brick_")) return BRICKWORK;
         if (path.equals("terracotta") || path.endsWith("_terracotta") || path.equals("decorated_pot")
            || path.equals("flower_pot")) return POTTERY;
         return switch (path) {
            case "hay_block", "dried_kelp_block" -> HAY;
            case "bookshelf", "chiseled_bookshelf", "lectern" -> BOOK;
            case "snow", "snow_block", "powder_snow" -> SNOW;
            case "deepslate", "cobbled_deepslate", "polished_deepslate", "reinforced_deepslate",
               "cobbled_deepslate_stairs", "cobbled_deepslate_slab", "cobbled_deepslate_wall",
               "deepslate_tiles", "cracked_deepslate_tiles", "chiseled_deepslate" -> LAYERED;
            case "gravel", "suspicious_gravel", "stone",
               "granite", "diorite", "andesite", "tuff", "basalt", "blackstone" -> ROCK;
            default -> DEFAULT;
         };
      }
   }
}
