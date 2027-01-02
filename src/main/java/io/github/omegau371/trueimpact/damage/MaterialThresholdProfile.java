package io.github.omegau371.trueimpact.damage;

import io.github.omegau371.trueimpact.TrueImpactConfig;

public final class MaterialThresholdProfile {
   private MaterialThresholdProfile() {
   }

   public static double threshold(MaterialThresholdProfile.MaterialClass mat) {
      return switch (mat) {
         case SOFT_SOIL -> ImpactRuntimeConfig.SOFT_SOIL_THRESHOLD_J;
         case BRITTLE -> ImpactRuntimeConfig.BRITTLE_THRESHOLD_J;
         case WOOD -> ImpactRuntimeConfig.WOOD_THRESHOLD_J;
         case STONE -> ImpactRuntimeConfig.STONE_THRESHOLD_J;
         case METAL -> ImpactRuntimeConfig.METAL_THRESHOLD_J;
         case HIGH_STRENGTH -> ImpactRuntimeConfig.HIGH_STRENGTH_THRESHOLD_J;
         case GENERIC -> ImpactRuntimeConfig.GENERIC_THRESHOLD_J;
      };
   }

   public static double breakMultiplier(MaterialThresholdProfile.MaterialClass mat) {
      double base = switch (mat) {
         case SOFT_SOIL -> 1.0;
         case BRITTLE -> 3.0;
         case WOOD -> 5.0;
         case STONE -> 10.0;
         case METAL -> 15.0;
         case HIGH_STRENGTH -> 25.0;
         case GENERIC -> 7.0;
      };

      try {
         return base * TrueImpactConfig.materialBreakMultiplier(mat);
      } catch (Throwable var4) {
         return base;
      }
   }

   public static MaterialThresholdProfile.MaterialClass classify(String blockId) {
      if (blockId == null) {
         return MaterialThresholdProfile.MaterialClass.GENERIC;
      } else {
         String id = blockId.startsWith("minecraft:") ? blockId.substring("minecraft:".length()) : blockId;

         return switch (id) {
            // Snow yields and damps a pulse like loose grains. GENERIC would resist more work than ice.
            case "snow", "snow_block", "powder_snow" -> MaterialThresholdProfile.MaterialClass.SOFT_SOIL;
            case "dirt", "coarse_dirt", "grass_block", "gravel", "sand", "red_sand", "farmland", "rooted_dirt", "podzol", "mycelium", "soul_sand", "soul_soil", "mud", "muddy_mangrove_roots", "suspicious_sand", "suspicious_gravel" -> MaterialThresholdProfile.MaterialClass.SOFT_SOIL;
            case "glass", "glass_pane", "white_stained_glass", "orange_stained_glass", "magenta_stained_glass", "light_blue_stained_glass", "yellow_stained_glass", "lime_stained_glass", "pink_stained_glass", "gray_stained_glass", "light_gray_stained_glass", "cyan_stained_glass", "purple_stained_glass", "blue_stained_glass", "brown_stained_glass", "green_stained_glass", "red_stained_glass", "black_stained_glass", "white_stained_glass_pane", "orange_stained_glass_pane", "magenta_stained_glass_pane", "light_blue_stained_glass_pane", "yellow_stained_glass_pane", "lime_stained_glass_pane", "pink_stained_glass_pane", "gray_stained_glass_pane", "light_gray_stained_glass_pane", "cyan_stained_glass_pane", "purple_stained_glass_pane", "blue_stained_glass_pane", "brown_stained_glass_pane", "green_stained_glass_pane", "red_stained_glass_pane", "black_stained_glass_pane", "tinted_glass", "ice", "frosted_ice", "packed_ice", "blue_ice", "terracotta", "white_terracotta", "orange_terracotta", "magenta_terracotta", "light_blue_terracotta", "yellow_terracotta", "lime_terracotta", "pink_terracotta", "gray_terracotta", "light_gray_terracotta", "cyan_terracotta", "purple_terracotta", "blue_terracotta", "brown_terracotta", "green_terracotta", "red_terracotta", "black_terracotta", "white_glazed_terracotta", "orange_glazed_terracotta", "magenta_glazed_terracotta", "light_blue_glazed_terracotta", "yellow_glazed_terracotta", "lime_glazed_terracotta", "pink_glazed_terracotta", "gray_glazed_terracotta", "light_gray_glazed_terracotta", "cyan_glazed_terracotta", "purple_glazed_terracotta", "blue_glazed_terracotta", "brown_glazed_terracotta", "green_glazed_terracotta", "red_glazed_terracotta", "black_glazed_terracotta" -> MaterialThresholdProfile.MaterialClass.BRITTLE;
            case "oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks", "mangrove_planks", "cherry_planks", "bamboo_planks", "crimson_planks", "warped_planks", "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log", "dark_oak_log", "mangrove_log", "cherry_log", "bamboo_block", "crimson_stem", "warped_stem", "stripped_oak_log", "stripped_spruce_log", "stripped_birch_log", "stripped_jungle_log", "stripped_acacia_log", "stripped_dark_oak_log", "stripped_mangrove_log", "stripped_cherry_log", "stripped_crimson_stem", "stripped_warped_stem", "oak_wood", "spruce_wood", "birch_wood", "jungle_wood", "acacia_wood", "dark_oak_wood", "mangrove_wood", "cherry_wood", "oak_fence", "spruce_fence", "birch_fence", "jungle_fence", "acacia_fence", "dark_oak_fence", "mangrove_fence", "cherry_fence", "crimson_fence", "warped_fence" -> MaterialThresholdProfile.MaterialClass.WOOD;
            case "stone", "cobblestone", "granite", "diorite", "andesite", "polished_granite", "polished_diorite", "polished_andesite", "deepslate", "cobbled_deepslate", "polished_deepslate", "chiseled_deepslate", "deepslate_bricks", "deepslate_tiles", "cracked_deepslate_bricks", "cracked_deepslate_tiles", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks", "mossy_cobblestone", "bricks", "sandstone", "chiseled_sandstone", "cut_sandstone", "smooth_sandstone", "red_sandstone", "chiseled_red_sandstone", "cut_red_sandstone", "smooth_red_sandstone", "smooth_stone", "nether_bricks", "cracked_nether_bricks", "chiseled_nether_bricks", "red_nether_bricks", "blackstone", "polished_blackstone", "chiseled_polished_blackstone", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "basalt", "polished_basalt", "smooth_basalt", "quartz_block", "chiseled_quartz_block", "quartz_pillar", "smooth_quartz", "purpur_block", "purpur_pillar", "end_stone", "end_stone_bricks", "calcite", "tuff", "dripstone_block", "white_concrete", "orange_concrete", "magenta_concrete", "light_blue_concrete", "yellow_concrete", "lime_concrete", "pink_concrete", "gray_concrete", "light_gray_concrete", "cyan_concrete", "purple_concrete", "blue_concrete", "brown_concrete", "green_concrete", "red_concrete", "black_concrete", "white_concrete_powder", "orange_concrete_powder", "magenta_concrete_powder", "light_blue_concrete_powder", "yellow_concrete_powder", "lime_concrete_powder", "pink_concrete_powder", "gray_concrete_powder", "light_gray_concrete_powder", "cyan_concrete_powder", "purple_concrete_powder", "blue_concrete_powder", "brown_concrete_powder", "green_concrete_powder", "red_concrete_powder", "black_concrete_powder" -> MaterialThresholdProfile.MaterialClass.STONE;
            case "iron_block", "gold_block", "copper_block", "exposed_copper", "weathered_copper", "oxidized_copper", "cut_copper", "exposed_cut_copper", "weathered_cut_copper", "oxidized_cut_copper", "waxed_copper_block", "waxed_exposed_copper", "waxed_weathered_copper", "waxed_oxidized_copper", "raw_iron_block", "raw_gold_block", "raw_copper_block", "iron_bars", "chain", "diamond_block", "emerald_block", "amethyst_block" -> MaterialThresholdProfile.MaterialClass.METAL;
            case "obsidian", "crying_obsidian", "reinforced_deepslate", "ancient_debris", "netherite_block", "bedrock" -> MaterialThresholdProfile.MaterialClass.HIGH_STRENGTH;
            default -> MaterialThresholdProfile.MaterialClass.GENERIC;
         };
      }
   }

   public static boolean wouldExceed(double kImpact, MaterialThresholdProfile.MaterialClass mat) {
      return Double.isFinite(kImpact) && kImpact > threshold(mat);
   }

   public static enum MaterialClass {
      SOFT_SOIL,
      BRITTLE,
      WOOD,
      STONE,
      METAL,
      HIGH_STRENGTH,
      GENERIC;
   }
}
