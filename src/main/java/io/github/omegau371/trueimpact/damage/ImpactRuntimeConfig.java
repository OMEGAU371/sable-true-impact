package io.github.omegau371.trueimpact.damage;

import java.util.List;

public final class ImpactRuntimeConfig {
   public static volatile GameplayMode GAMEPLAY_MODE = GameplayMode.CUSTOM;
   public static volatile boolean DRIVING_PROTECTION_ENABLED = true;
   public static volatile double DRIVING_MIN_NORMAL_SPEED_MS = 2.0;
   public static volatile boolean APPLY_BLOCK_EFFECTS = true;
   public static volatile boolean ENABLE_COMPACTION = true;
   public static volatile List<CompactionRule> COMPACTION_RULES = List.of(
      new CompactionRule("minecraft:grass_block", "minecraft:dirt", 5.0, 1.0),
      new CompactionRule("minecraft:farmland", "minecraft:dirt", 5.0, 1.0),
      new CompactionRule("minecraft:podzol", "minecraft:dirt", 5.0, 1.0),
      new CompactionRule("minecraft:mycelium", "minecraft:dirt", 5.0, 1.0),
      new CompactionRule("minecraft:suspicious_sand", "minecraft:sand", 5.0, 1.0),
      new CompactionRule("minecraft:suspicious_gravel", "minecraft:gravel", 5.0, 1.0)
   );
   public static volatile List<BlockStrengthOverride> BLOCK_STRENGTH_OVERRIDES = List.of();
   public static volatile boolean ENABLE_DAMAGE_FEEDBACK = true;
   public static volatile boolean ENABLE_DEBRIS_DROPS = false;
   public static volatile boolean ENABLE_DAMAGE_ACCUMULATION = true;
   public static volatile boolean ENABLE_BLOCK_BREAKING = true;
   public static volatile boolean ENABLE_PHYSICS_STRUCTURE_DAMAGE = true;
   public static volatile boolean ENABLE_STRUCTURE_VS_STRUCTURE = true;
   public static volatile boolean ENABLE_CREATE_INTERACTION = true;
   public static volatile double CONTRAPTION_ANCHOR_STRENGTH_MULTIPLIER = 1.0;
   public static volatile double TRAIN_DERAIL_THRESHOLD_J = 800.0;
   public static volatile double MINECART_KILL_THRESHOLD_J = 500.0;
   public static volatile boolean ENABLE_HANDLE_MASS_GRADIENT = true;
   public static volatile double PLAYER_DEFAULT_MASS_KG = 80.0;
   public static volatile boolean LOG_BLOCK_CALLBACK = false;
   public static volatile boolean LOG_PATH1 = true;
   public static volatile boolean LOG_PHASE3A = false;
   public static volatile boolean LOG_PHASE4A = false;
   public static volatile boolean LOG_IMPACT_CAPTURE = false;
   public static volatile boolean LOG_BODY_SNAPSHOT = false;
   public static volatile boolean LOG_ENERGY_SUMMARY = true;
   public static volatile boolean ENABLE_STRESS_FRACTURE = true;
   public static volatile boolean PREFER_FRACTURE = false;
   public record StaticStress(boolean enabled, boolean damageBuilds, int intervalTicks, int maxCells,
                              double brittleScale, int graceTicks, boolean log) {}
   public static volatile StaticStress STATIC_STRESS = new StaticStress(false, false, 20, 8192, 1.0, 1200, false);
   public static volatile boolean LOG_STRESS = false;
   public static volatile boolean LOG_PHASE3A_VERBOSE = false;
   public static volatile boolean ENABLE_IMPACT_SHEAR = false;
   public static volatile double SUBLEVEL_ELASTIC_FLOOR = 0.2;
   public static volatile int SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = 60;
   public static volatile double SUBLEVEL_MAX_DELTA_V_MS = 40.0;
   public static volatile boolean ENABLE_PENETRATION = true;
   public static volatile double PENETRATION_TRIGGER_J = 1200.0;
   public static volatile double PENETRATION_MAX_SPEED_MS = 30.0;
   public static volatile double PENETRATION_MIN_SPEED_MS = 8.0;
   public static volatile double PENETRATION_LOSS_FACTOR = 2.0;
   public static volatile int PENETRATION_FOOTPRINT_RADIUS = 8;
   public static volatile double PENETRATION_BUDGET_CAP_J = 40000.0;
   public static volatile double CRACK_MIN = 3.0;
   public static volatile double CRACK_MAX = 500.0;
   public static volatile double CRACK_COEFF = 15.0;
   public static volatile double CRACK_EXPONENT = 0.6;
   public static volatile double BREAK_BASE = 5.0;
   public static volatile double BREAK_COEFF = 3.0;
   public static volatile double BREAK_EXPONENT = 0.4;
   public static volatile double CONFINEMENT_PER_FACE_CAP = 3.0;
   public static volatile double CONFINEMENT_DIRECTION_BASE = 0.5;
   public static volatile double CONFINEMENT_DIRECTION_AMPLITUDE = 0.5;
   public static volatile double OVERBURDEN_EFFICIENCY = 0.15;
   public static volatile double STRIKER_YIELD_TOLERANCE = 1.5;
   public static volatile double STRUCTURE_VS_STRUCTURE_SPLIT_COEFFICIENT = 2.0;
   public static volatile boolean ENABLE_STRUCTURE_VS_TERRAIN_YIELD = true;
   public static volatile double STRUCTURE_VS_TERRAIN_SPLIT_COEFFICIENT = 2.0;
   public static volatile double SOFT_SOIL_THRESHOLD_J = 5.0;
   public static volatile double BRITTLE_THRESHOLD_J = 15.0;
   public static volatile double WOOD_THRESHOLD_J = 20.0;
   public static volatile double STONE_THRESHOLD_J = 50.0;
   public static volatile double METAL_THRESHOLD_J = 120.0;
   public static volatile double HIGH_STRENGTH_THRESHOLD_J = 300.0;
   public static volatile double GENERIC_THRESHOLD_J = 40.0;
   public static volatile int FEEDBACK_COOLDOWN_TICKS = 10;
   public static volatile int FEEDBACK_BUDGET_PER_TICK = 16;

   private ImpactRuntimeConfig() {
   }
}
