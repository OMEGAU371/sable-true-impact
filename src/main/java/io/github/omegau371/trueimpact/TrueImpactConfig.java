package io.github.omegau371.trueimpact;

import io.github.omegau371.trueimpact.damage.GameplayMode;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.EnumValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

public final class TrueImpactConfig {
   public static final ModConfigSpec SPEC;
   public static final ModConfigSpec.LongValue GLUE_MIN_J, GLUE_MAX_J;
   public static final EnumValue<ModeOption> GAMEPLAY_MODE;
   public static final EnumValue<FailurePriority> FAILURE_PRIORITY;
   public static final BooleanValue ENABLE_DRIVING_PROTECTION;
   public static final DoubleValue DRIVING_MIN_NORMAL_SPEED_MS;
   public static final BooleanValue ENABLE_BLOCK_BREAKING;
   public static final BooleanValue ENABLE_DAMAGE_ACCUMULATION;
   public static final BooleanValue ENABLE_WORLD_BLOCK_DAMAGE;
   public static final BooleanValue ENABLE_PHYSICS_STRUCTURE_DAMAGE;
   public static final BooleanValue ENABLE_STRUCTURE_VS_STRUCTURE;
   public static final EnumValue<TrueImpactConfig.DropMode> DROP_MODE;
   public static final DoubleValue DROP_CHANCE;
   public static final DoubleValue NETHERITE_PICKAXE_MAX_J;
   public static final DoubleValue DIAMOND_PICKAXE_MAX_J;
   public static final DoubleValue IRON_PICKAXE_MAX_J;
   public static final DoubleValue STONE_PICKAXE_MAX_J;
   public static final DoubleValue WOODEN_PICKAXE_MAX_J;
   public static final DoubleValue BRITTLE_BREAK_MULTIPLIER;
   public static final DoubleValue WOOD_BREAK_MULTIPLIER;
   public static final DoubleValue STONE_BREAK_MULTIPLIER;
   public static final DoubleValue METAL_BREAK_MULTIPLIER;
   public static final DoubleValue HIGH_STRENGTH_BREAK_MULTIPLIER;
   public static final ConfigValue<List<? extends String>> BLOCK_STRENGTH_OVERRIDES;
   public static final BooleanValue ENABLE_COMPACTION;
   public static final ConfigValue<List<? extends String>> COMPACTION_RULES;
   public static final BooleanValue ENABLE_PENETRATION;
   public static final DoubleValue PENETRATION_TRIGGER_J;
   public static final DoubleValue PENETRATION_MAX_SPEED_MS;
   public static final DoubleValue PENETRATION_MIN_SPEED_MS;
   public static final DoubleValue PENETRATION_LOSS_FACTOR;
   public static final IntValue PENETRATION_FOOTPRINT_RADIUS;
   public static final DoubleValue PENETRATION_BUDGET_CAP_J;
   public static final EnumValue<TrueImpactConfig.DamagePreset> DAMAGE_PRESET;
   public static final DoubleValue DETECTION_THRESHOLD_J;
   public static final DoubleValue TOTAL_DAMAGE_MULTIPLIER;
   public static final DoubleValue PHYSICS_STRUCTURE_DAMAGE_MULTIPLIER;
   public static final DoubleValue WORLD_BLOCK_DAMAGE_MULTIPLIER;
   public static final BooleanValue ENABLE_CREATE_INTERACTION;
   public static final DoubleValue CONTRAPTION_ANCHOR_STRENGTH_MULTIPLIER;
   public static final DoubleValue TRAIN_DERAIL_THRESHOLD_J;
   public static final DoubleValue MINECART_KILL_THRESHOLD_J;
   public static final BooleanValue ENABLE_HANDLE_MASS_GRADIENT;
   public static final DoubleValue PLAYER_DEFAULT_MASS_KG;
   public static final IntValue CRACK_UPDATE_COOLDOWN_TICKS;
   public static final DoubleValue CRACK_COEFFICIENT;
   public static final DoubleValue CRACK_EXPONENT;
   public static final DoubleValue CRACK_MIN_J;
   public static final DoubleValue CRACK_MAX_J;
   public static final DoubleValue BREAK_BASE_MULTIPLIER;
   public static final DoubleValue BREAK_COEFFICIENT;
   public static final DoubleValue BREAK_EXPONENT;
   public static final DoubleValue STRIKER_YIELD_TOLERANCE;
   public static final DoubleValue STRUCTURE_VS_STRUCTURE_SPLIT_COEFFICIENT;
   public static final DoubleValue CONFINEMENT_PER_FACE_CAP;
   public static final DoubleValue CONFINEMENT_DIRECTION_BASE;
   public static final DoubleValue CONFINEMENT_DIRECTION_AMPLITUDE;
   public static final DoubleValue OVERBURDEN_EFFICIENCY;
   public static final DoubleValue SOFT_SOIL_THRESHOLD_J;
   public static final DoubleValue BRITTLE_THRESHOLD_J;
   public static final DoubleValue WOOD_THRESHOLD_J;
   public static final DoubleValue STONE_THRESHOLD_J;
   public static final DoubleValue METAL_THRESHOLD_J;
   public static final DoubleValue HIGH_STRENGTH_THRESHOLD_J;
   public static final DoubleValue GENERIC_THRESHOLD_J;
   public static final IntValue FEEDBACK_COOLDOWN_TICKS;
   public static final IntValue FEEDBACK_BUDGET_PER_TICK;
   public static final BooleanValue LOG_PHASE3A_VERBOSE;
   public static final BooleanValue ENABLE_STRESS_SYSTEM;
   public static final BooleanValue ENABLE_STATIC_SELF_STRESS;
   public static final BooleanValue STRESS_PLAYER_BUILT_STRUCTURES;
   public static final IntValue STRESS_CHECK_INTERVAL_TICKS;
   public static final IntValue STRESS_MAX_BLOCKS_PER_TICK;
   public static final DoubleValue STRESS_BRITTLE_MATERIAL_SCALE;
   public static final DoubleValue STRESS_SUPPORT_GRACE_MINUTES;
   public static final BooleanValue LOG_STATIC_STRESS;
   public static final BooleanValue ENABLE_IMPACT_SHEAR;
   public static final DoubleValue SUBLEVEL_ELASTIC_FLOOR;
   public static final IntValue SUBLEVEL_DAMAGE_HALF_LIFE_TICKS;
   public static final DoubleValue SUBLEVEL_MAX_DELTA_V_MS;
   public static final BooleanValue LOG_BLOCK_CALLBACK;
   public static final BooleanValue LOG_PATH1;
   public static final BooleanValue LOG_PHASE3A;
   public static final BooleanValue LOG_PHASE4A;
   public static final BooleanValue LOG_IMPACT_CAPTURE;
   public static final BooleanValue LOG_BODY_SNAPSHOT;
   public static final BooleanValue LOG_ENERGY_SUMMARY;

   private TrueImpactConfig() {
   }

   public static double effectiveMultiplier() {
      return ((TrueImpactConfig.DamagePreset)DAMAGE_PRESET.get()).multiplier() * (Double)TOTAL_DAMAGE_MULTIPLIER.get()
         * ImpactRuntimeConfig.GAMEPLAY_MODE.damageScale();
   }

   public static double effectivePhysicsStructureMultiplier() {
      return effectiveMultiplier() * (Double)PHYSICS_STRUCTURE_DAMAGE_MULTIPLIER.get();
   }

   public static double effectiveWorldBlockMultiplier() {
      return effectiveMultiplier() * (Double)WORLD_BLOCK_DAMAGE_MULTIPLIER.get();
   }

   public static double materialBreakMultiplier(MaterialThresholdProfile.MaterialClass mc) {
      return switch (mc) {
         case BRITTLE -> BRITTLE_BREAK_MULTIPLIER.get();
         case WOOD -> WOOD_BREAK_MULTIPLIER.get();
         case STONE -> STONE_BREAK_MULTIPLIER.get();
         case METAL -> METAL_BREAK_MULTIPLIER.get();
         case HIGH_STRENGTH -> HIGH_STRENGTH_BREAK_MULTIPLIER.get();
         default -> 1.0;
      };
   }

   static {
      Builder b = new Builder();
      b.comment(
            new String[]{
               "Basic on/off toggles for casual players: whether blocks break at all,", "whether damage accumulates over multiple hits, and drop behavior."
            }
         )
         .push("general");
      GAMEPLAY_MODE = b.comment(
            "CUSTOM uses individual settings. PRACTICE only shows impact particles.",
            "SURVIVAL scales damage by 0.6, raises the driving threshold to at least 3.5 m/s and disables impact shear.",
            "COMBAT protects terrain and Create machinery. REALISTIC enables impact shear.",
            "DESTRUCTION enables impact shear and scales damage by 2.5. Existing damage multipliers still apply."
         ).defineEnum("gameplayMode", ModeOption.CUSTOM);
      FAILURE_PRIORITY = b.comment(
            "SHATTER crushes overloaded blocks. FRACTURE first tries to separate connected, solid pieces.",
            "Requires the stress system. Fragile materials and unsafe splits still shatter."
         ).defineEnum("failurePriority", FailurePriority.SHATTER);
      ENABLE_DRIVING_PROTECTION = b.comment(
            "Require an approaching contact for damage. Disable for legacy velocity-based detection."
         ).define("enableDrivingProtection", true);
      DRIVING_MIN_NORMAL_SPEED_MS = b.comment(
            "Minimum closing speed along the contact normal in m/s. Sliding speed does not count."
         ).defineInRange("drivingMinNormalSpeed", 2.0, 0.0, 20.0);
      ENABLE_BLOCK_BREAKING = b.comment(
            new String[]{
               "Whether damaged blocks are actually destroyed. Does NOT gate damage",
               "accumulation or crack display -- those are controlled by damageAccumulation below."
            }
         )
         .define("enableBlockBreaking", true);
      ENABLE_DAMAGE_ACCUMULATION = b.comment(
            new String[]{
               "Whether damage persists and accumulates across multiple hits (with crack",
               "overlays showing intermediate progress). When OFF, there is no accumulated",
               "state at all: each hit is judged alone -- if it alone reaches the break",
               "threshold the block is destroyed outright (subject to enableBlockBreaking), otherwise",
               "nothing happens and no crack is shown."
            }
         )
         .define("damageAccumulation", true);
      ENABLE_WORLD_BLOCK_DAMAGE = b.comment(
            new String[]{
               "Master switch for whether world blocks take damage from impacts",
               "(damage accumulation, crack overlay, destruction). Mirrors physicsStructureDamage",
               "for physics structures. Does NOT gate surface compaction (grass -> dirt etc.) --",
               "see [advanced.compaction], which is independent."
            }
         )
         .define("worldBlockDamage", true);
      ENABLE_PHYSICS_STRUCTURE_DAMAGE = b.comment("Whether physics structures take damage when colliding with terrain.").define("physicsStructureDamage", true);
      ENABLE_STRUCTURE_VS_STRUCTURE = b.comment("Whether physics structures take damage when colliding with each other.")
         .define("structureVsStructureDamage", true);
      DROP_MODE = b.comment(
            "Block drop mode: DISABLED=no drops, BY_FORCE=drops depend on impact energy (see [advanced.mining]), ALL=always drop as if mined by netherite pickaxe."
         )
         .defineEnum("dropMode", TrueImpactConfig.DropMode.BY_FORCE);
      DROP_CHANCE = b.comment(
            new String[]{
               "Chance (0.0-1.0) that a destroyed block actually drops its item, independent of dropMode.",
               "Lower this to reduce item-entity and particle load when a lot of blocks break at once."
            }
         )
         .defineInRange("dropChance", 1.0, 0.0, 1.0);
      b.pop();
      b.comment(new String[]{"Fine-tuning for players who want more control over damage formulas,", "thresholds, logging, and Create integration."})
         .push("advanced");
      b.comment("Per-material-class break multipliers (brittle/wood/stone/metal/high-strength).").push("materials");
      BRITTLE_BREAK_MULTIPLIER = b.comment("Break multiplier for brittle materials (glass, ice, terracotta). Base threshold: 45 J.")
         .defineInRange("brittleBreakMultiplier", 1.0, 0.1, 20.0);
      WOOD_BREAK_MULTIPLIER = b.comment("Break multiplier for wood materials (planks, logs). Base threshold: 100 J.")
         .defineInRange("woodBreakMultiplier", 1.0, 0.1, 20.0);
      STONE_BREAK_MULTIPLIER = b.comment("Break multiplier for stone materials (stone, cobblestone, concrete). Base threshold: 500 J.")
         .defineInRange("stoneBreakMultiplier", 1.0, 0.1, 20.0);
      METAL_BREAK_MULTIPLIER = b.comment("Break multiplier for metal materials (iron, gold, copper). Base threshold: 1800 J.")
         .defineInRange("metalBreakMultiplier", 1.0, 0.1, 20.0);
      HIGH_STRENGTH_BREAK_MULTIPLIER = b.comment("Break multiplier for high-strength materials (obsidian, netherite). Base threshold: 7500 J.")
         .defineInRange("highStrengthBreakMultiplier", 1.0, 0.1, 20.0);
      BLOCK_STRENGTH_OVERRIDES = b.comment(
            new String[]{
               "Per-block strength overrides, one per line: \"blockId;multiplier\".",
               "Multiplies BOTH the crack and break threshold for that exact block ID,",
               "on top of its vanilla-hardness-derived base and the material-class",
               "multiplier above. Use this to single out individual blocks that should",
               "be tougher or weaker than their material class implies, without",
               "retuning the class-wide multiplier and affecting every other block in",
               "that class. Example: \"minecraft:netherite_block;2.0\" makes netherite",
               "blocks twice as tough while leaving obsidian/ancient_debris untouched.",
               "Empty by default (no overrides). Malformed lines are ignored."
            }
         )
         .defineListAllowEmpty("blockStrengthOverrides", List.of(), () -> "minecraft:netherite_block;2.0", obj -> obj instanceof String);
      b.pop();
      b.comment(
            new String[]{
               "Surface-layer compaction (grass -> dirt, farmland -> dirt, etc.) -- a transformation,",
               "not damage, so it runs independently of worldBlockDamage."
            }
         )
         .push("compaction");
      ENABLE_COMPACTION = b.comment(
            new String[]{
               "Whether impacts compact soft-soil surface blocks into their denser form",
               "according to the rules below. Independent of worldBlockDamage: can stay on",
               "even with world block damage disabled, and vice versa."
            }
         )
         .define("enableCompaction", true);
      COMPACTION_RULES = b.comment(
            new String[]{
               "Compaction rules, one per line: \"fromBlockId;toBlockId;thresholdJ;probability\".",
               "An impact on fromBlockId exceeding thresholdJ has probability (0.0-1.0) chance",
               "of transforming it into toBlockId. Add/edit/remove lines to add your own rules;",
               "a block with no matching rule is left alone by compaction (still accumulates",
               "damage and breaks normally). Malformed lines are ignored."
            }
         )
         .defineList(
            "compactionRules",
            List.of(
               "minecraft:grass_block;minecraft:dirt;5.0;1.0",
               "minecraft:farmland;minecraft:dirt;5.0;1.0",
               "minecraft:podzol;minecraft:dirt;5.0;1.0",
               "minecraft:mycelium;minecraft:dirt;5.0;1.0",
               "minecraft:suspicious_sand;minecraft:sand;5.0;1.0",
               "minecraft:suspicious_gravel;minecraft:gravel;5.0;1.0"
            ),
            () -> "minecraft:sand;minecraft:sandstone;500.0;0.5",
            obj -> obj instanceof String
         );
      b.pop();
      b.comment(new String[]{"Tuning for high-energy impacts that punch through terrain layer by layer", "instead of stopping elastically at first contact."})
         .push("penetrationDynamics");
      ENABLE_PENETRATION = b.comment(
            new String[]{
               "Penetration dynamics: when a high-energy impact crushes the structure's",
               "leading face, leftover kinetic energy is re-injected as velocity so heavy",
               "bodies smash THROUGH material layer by layer (meteor craters) instead of",
               "stopping elastically at first contact."
            }
         )
         .define("enablePenetration", true);
      PENETRATION_TRIGGER_J = b.comment(
            new String[]{"Minimum per-contact impact energy (J) to enter penetration mode.", "Ordinary falls stay in the elastic/crack regime. Default 1200."}
         )
         .defineInRange("penetrationTriggerEnergy", 1200.0, 100.0, 1000000.0);
      PENETRATION_MAX_SPEED_MS = b.comment(
            new String[]{
               "Cap on re-injected speed (m/s). Above ~50 the engine can tunnel through thin", "obstacles; excess energy is lost to crushing/heat. Default 30."
            }
         )
         .defineInRange("penetrationMaxSpeed", 30.0, 1.0, 50.0);
      PENETRATION_MIN_SPEED_MS = b.comment(
            new String[]{
               "Minimum contact speed (m/s) to enter penetration mode — the mass-independent",
               "dynamic/static criterion. A heavy body settling 1 block falls at ~4.4 m/s;",
               "without this gate its m·g·h energy alone re-triggers penetration every drop,",
               "so massive bodies ratchet-sink into soft ground forever. Below this speed",
               "the contact is STATIC bearing: Rapier supports the body, nothing is dug.",
               "Default 8 (kills ≤2-block settle re-triggers, keeps 20-30 m/s real slams)."
            }
         )
         .defineInRange("penetrationMinSpeed", 8.0, 0.0, 30.0);
      PENETRATION_LOSS_FACTOR = b.comment(
            new String[]{
               "Energy loss multiplier per crushed layer: E_left = E − Σ(breakJ) × factor.",
               "Above 1.0 accounts for terrain-side crushing, deformation and heat.",
               "Higher = shallower penetration. Default 2.0."
            }
         )
         .defineInRange("penetrationLossFactor", 2.0, 1.0, 20.0);
      PENETRATION_FOOTPRINT_RADIUS = b.comment(
            new String[]{
               "Footprint radius (blocks) crushed per penetration layer. Large structures",
               "need their WHOLE leading face and the terrain under it cleared, or they",
               "rest on intact ground around the single-contact hole and stop dead.",
               "Each crushed cell charges its breakJ to the energy budget. 0 = patch only."
            }
         )
         .defineInRange("penetrationFootprintRadius", 8, 0, 16);
      PENETRATION_BUDGET_CAP_J = b.comment(
            new String[]{
               "Work budget per terrain hit in joules, including penetrationLossFactor.",
               "Also caps restored energy for continuous drilling through thick terrain.",
               "A perforated single layer with air behind it only costs the actual work.",
               "The configured speed limit still applies. Default 40000 J."
            }
         )
         .defineInRange("penetrationBudgetCap", 40000.0, 5000.0, 1000000.0);
      b.pop();
      b.comment(new String[]{"Overall damage intensity preset and the minimum energy needed for any", "damage to be registered at all."}).push("balance");
      DAMAGE_PRESET = b.comment(
            new String[]{
               "Damage intensity preset. Multiplied with damageMultipliers.totalDamageMultiplier.",
               "MILD=0.3x  CONSERVATIVE=0.6x  DEFAULT=1.0x  INTENSE=2.5x  DRAMATIC=6.0x"
            }
         )
         .defineEnum("damagePreset", TrueImpactConfig.DamagePreset.DEFAULT);
      DETECTION_THRESHOLD_J = b.comment("Minimum impact energy (J) for any damage to be registered. Impacts below this are ignored entirely.")
         .defineInRange("detectionThreshold", 40.0, 1.0, 500.0);
      b.pop();
      b.comment(
            new String[]{
               "Global and per-category damage multipliers, plus physics-structure", "elastic floor, stress-relaxation decay, and impact-speed cap tuning."
            }
         )
         .push("damageMultipliers");
      TOTAL_DAMAGE_MULTIPLIER = b.comment("Global damage multiplier applied to all impacts. Stacks with damagePreset.")
         .defineInRange("totalDamageMultiplier", 1.0, 0.1, 10.0);
      PHYSICS_STRUCTURE_DAMAGE_MULTIPLIER = b.comment("Additional damage multiplier applied only to physics structure blocks.")
         .defineInRange("physicsStructureDamageMultiplier", 1.0, 0.1, 10.0);
      WORLD_BLOCK_DAMAGE_MULTIPLIER = b.comment("Additional damage multiplier applied only to world blocks.")
         .defineInRange("worldBlockDamageMultiplier", 1.0, 0.1, 10.0);
      ENABLE_IMPACT_SHEAR = b.comment(
         "Experimental terrain-impact shear on thin load-bearing sections. May split player-built structures.",
         "Uses a bounded share of the existing impact energy. Requires structure damage and block breaking."
      ).define("enableImpactShear", false);
      SUBLEVEL_ELASTIC_FLOOR = b.comment(
            new String[]{
               "Elastic floor (fatigue limit): a single hit below this fraction of a block's",
               "adjusted break threshold causes ZERO damage — purely elastic contact.",
               "Prevents gentle repeated contacts (waving a structure) from grinding blocks",
               "to destruction via unbounded accumulation. Default 0.2 (20%)."
            }
         )
         .defineInRange("physicsStructureElasticFloor", 0.2, 0.0, 1.0);
      SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = b.comment(
            new String[]{
               "Stress relaxation half-life in server ticks: accumulated block damage",
               "halves every N ticks between hits. Real crashes land within a few ticks",
               "(unaffected); scattered sub-critical hits fade instead of stacking forever.",
               "0 disables decay. Default 60 (3 seconds)."
            }
         )
         .defineInRange("physicsStructureDamageHalfLife", 60, 0, 12000);
      SUBLEVEL_MAX_DELTA_V_MS = b.comment(
            new String[]{
               "Sanity cap on per-contact velocity change (m/s) for physics structure kImpact.",
               "Grab-tool constraint yanks and post-break angular whip can report 100+ m/s,",
               "producing absurd energies (400 000+ J observed). kImpact is clamped to",
               "0.5 × bodyMass × cap². 0 disables. Default 40 m/s."
            }
         )
         .defineInRange("physicsStructureMaxImpactSpeed", 40.0, 0.0, 1000.0);
      b.pop();
      b.comment("Supported Sable structures. Static damage requires both opt-ins.").push("stress");
      ENABLE_STRESS_SYSTEM = b.comment("Master switch for secondary fracture, impact shear and static self-weight.")
         .define("enableStressSystem", true);
      ENABLE_STATIC_SELF_STRESS = b.comment("Periodically calculate loads on stationary structures supported by terrain. Off by default.")
         .define("enableStaticSelfStress", false);
      STRESS_PLAYER_BUILT_STRUCTURES = b.comment(
            "Allow static loads to damage builds. Sable does not identify every builder.",
            "All structures are protected unless this is enabled. Leave false for monitoring only.")
         .define("stressPlayerBuiltStructures", false);
      STRESS_CHECK_INTERVAL_TICKS = b.comment("Minimum interval between scans of each body in server ticks.")
         .defineInRange("stressCheckIntervalTicks", 20, 5, 200);
      STRESS_MAX_BLOCKS_PER_TICK = b.comment("Server-wide bounding-box cell budget per tick for scheduled scans.",
            "Operator inspections share a separate allowance of the same size. Bodies above 4096 cells are skipped.")
         .defineInRange("stressMaxBlocksPerTick", 8192, 64, 32768);
      STRESS_BRITTLE_MATERIAL_SCALE = b.comment("Static stress multiplier for brittle blocks. Higher values weaken them.")
         .defineInRange("stressBrittleMaterialScale", 1.0, 0.1, 10.0);
      STRESS_SUPPORT_GRACE_MINUTES = b.comment("Minutes of protection after first observation of a loaded structure.")
         .defineInRange("stressSupportGraceMinutes", 1.0, 0.0, 120.0);
      LOG_STATIC_STRESS = b.comment("Log static load samples, skip reasons and fractures for diagnostics.")
         .define("logStaticStress", false);
      b.pop();
      b.comment("Integration toggles for other mods.").push("compatibility");
      b.comment(new String[]{"Create mod dynamic structure (contraption) impact interactions:", "anchor damage, train derailment, minecart destruction."})
         .push("create");
      ENABLE_CREATE_INTERACTION = b.comment(
            new String[]{
               "Whether impacts involving Create mod dynamic structures are processed.",
               "When enabled, damage is transferred to the anchor block of the dynamic structure",
               "(the block/entity that, when destroyed, collapses the structure — e.g. bearings, rails)."
            }
         )
         .define("enableContraptionInteraction", true);
      CONTRAPTION_ANCHOR_STRENGTH_MULTIPLIER = b.comment(
            new String[]{
               "Multiplier applied to the auto-computed anchor break threshold.",
               "Threshold = (Σ block breakThresholdJ + anchor breakThresholdJ) × this value.",
               "Higher = more durable contraption anchors. Default 1.0 = no scaling."
            }
         )
         .defineInRange("anchorStrengthMultiplier", 1.0, 0.1, 20.0);
      TRAIN_DERAIL_THRESHOLD_J = b.comment(
            new String[]{"Minimum impact energy (J) required to derail a Create train.", "Default 800 J ≈ a serious collision. Lower = easier to derail."}
         )
         .defineInRange("trainDerailThreshold", 800.0, 1.0, 100000.0);
      MINECART_KILL_THRESHOLD_J = b.comment(
            new String[]{
               "Minimum impact energy (J) required to destroy a minecart contraption.",
               "Default 500 J ≈ a moderate-to-heavy collision. Lower = more fragile minecarts."
            }
         )
         .defineInRange("minecartKillThreshold", 500.0, 1.0, 100000.0);
      b.pop();
      b.comment(
            new String[]{
               "Create: Aeronautics interactions (spans the Create, Aeronautics, and Simulated", "mods, which are normally installed together as a bundle)."
            }
         )
         .push("createAeronautics");
      ENABLE_HANDLE_MASS_GRADIENT = b.comment(
            new String[]{
               "Whether grabbing a structure with a Simulated Handle block scales down",
               "with the structure's mass relative to the player's, instead of every",
               "structure being equally easy to fling around regardless of how heavy it is."
            }
         )
         .define("enableHandleMassGradient", true);
      PLAYER_DEFAULT_MASS_KG = b.comment("Assumed player mass (kg) used for the Handle grab-strength scaling above.")
         .defineInRange("playerDefaultMassKg", 80.0, 1.0, 1000.0);
      b.pop();
      b.pop();
      b.comment("Crack overlay network update timing.").push("crackOverlay");
      CRACK_UPDATE_COOLDOWN_TICKS = b.comment(
            "Minimum ticks between crack overlay updates for the same block. Lower = more responsive but more packet traffic."
         )
         .defineInRange("crackUpdateCooldown", 10, 1, 100);
      b.pop();
      b.comment("Formula coefficients and base thresholds for the damage calculation system.").push("calibration");
      CRACK_COEFFICIENT = b.comment("Coefficient in crackThresholdJ = clamp(coefficient × blastResist^exponent, min, max).")
         .defineInRange("crackCoefficient", 15.0, 0.1, 1000.0);
      CRACK_EXPONENT = b.comment("Exponent in the crackThresholdJ formula. Higher = threshold grows faster with blast resistance.")
         .defineInRange("crackExponent", 0.6, 0.01, 2.0);
      CRACK_MIN_J = b.comment("Floor on crackThresholdJ (J) -- fragile blocks (blastResist<=0) use this directly.")
         .defineInRange("crackMinJ", 3.0, 0.1, 1000.0);
      CRACK_MAX_J = b.comment("Ceiling on crackThresholdJ (J) -- very blast-resistant blocks (obsidian, etc.) clamp here.")
         .defineInRange("crackMaxJ", 500.0, 1.0, 100000.0);
      BREAK_BASE_MULTIPLIER = b.comment(
            new String[]{"Base term in breakMult = base + blastResist^exponent × coefficient;", "breakThresholdJ = crackThresholdJ × breakMult."}
         )
         .defineInRange("breakBaseMultiplier", 5.0, 0.1, 100.0);
      BREAK_COEFFICIENT = b.comment("Coefficient in the breakMult formula (see breakBaseMultiplier).").defineInRange("breakCoefficient", 3.0, 0.1, 100.0);
      BREAK_EXPONENT = b.comment("Exponent in the breakMult formula (see breakBaseMultiplier).").defineInRange("breakExponent", 0.4, 0.01, 2.0);
      STRIKER_YIELD_TOLERANCE = b.comment(
            new String[]{
               "Material-yield immunity ratio: a victim survives when its own break threshold",
               "exceeds the striker's break threshold × this value. Used across world block",
               "damage, physics structure damage, penetration, and structure-vs-structure collisions."
            }
         )
         .defineInRange("strikerYieldTolerance", 1.5, 1.0, 10.0);
      STRUCTURE_VS_STRUCTURE_SPLIT_COEFFICIENT = b.comment(
            new String[]{
               "Structure-vs-structure hardness-split coefficient: the softer body's energy share", "is coefficient × otherBreakJ / (myBreakJ + otherBreakJ)."
            }
         )
         .defineInRange("structureVsStructureSplitCoefficient", 2.0, 0.1, 10.0);
      CONFINEMENT_PER_FACE_CAP = b.comment("Max contribution of a single neighbor block, relative to the victim's crack threshold.")
         .defineInRange("confinementPerFaceCap", 3.0, 0.1, 20.0);
      CONFINEMENT_DIRECTION_BASE = b.comment("Baseline directional confinement weight (0-1) before the impact-direction bonus.")
         .defineInRange("confinementDirectionBase", 0.5, 0.0, 1.0);
      CONFINEMENT_DIRECTION_AMPLITUDE = b.comment("Amplitude of the impact-direction bonus added to confinementDirectionBase.")
         .defineInRange("confinementDirectionAmplitude", 0.5, 0.0, 1.0);
      OVERBURDEN_EFFICIENCY = b.comment(
            new String[]{
               "Fraction of raw hydrostatic overburden pressure (density × gravity × depth)",
               "that becomes penetration resistance energy. Higher = terrain resists deep",
               "drilling sooner. Default 0.15 (the undamped physical value of 1.0 stops",
               "penetration within a few blocks for almost any striker)."
            }
         )
         .defineInRange("overburdenEfficiency", 0.15, 0.01, 1.0);
      SOFT_SOIL_THRESHOLD_J = b.comment(
            new String[]{
               "Base accumulation threshold (J) for SOFT_SOIL blocks (dirt, sand, gravel, etc.),", "before the material break multiplier is applied."
            }
         )
         .defineInRange("softSoilThresholdJ", 5.0, 0.1, 10000.0);
      BRITTLE_THRESHOLD_J = b.comment("Base accumulation threshold (J) for BRITTLE blocks (glass, ice, terracotta).")
         .defineInRange("brittleThresholdJ", 15.0, 0.1, 10000.0);
      WOOD_THRESHOLD_J = b.comment("Base accumulation threshold (J) for WOOD blocks (planks, logs).").defineInRange("woodThresholdJ", 20.0, 0.1, 10000.0);
      STONE_THRESHOLD_J = b.comment("Base accumulation threshold (J) for STONE blocks (stone, cobblestone, concrete).")
         .defineInRange("stoneThresholdJ", 50.0, 0.1, 10000.0);
      METAL_THRESHOLD_J = b.comment("Base accumulation threshold (J) for METAL blocks (iron, gold, copper).")
         .defineInRange("metalThresholdJ", 120.0, 0.1, 10000.0);
      HIGH_STRENGTH_THRESHOLD_J = b.comment("Base accumulation threshold (J) for HIGH_STRENGTH blocks (obsidian, netherite).")
         .defineInRange("highStrengthThresholdJ", 300.0, 0.1, 10000.0);
      GENERIC_THRESHOLD_J = b.comment("Base accumulation threshold (J) for unclassified (GENERIC) blocks.")
         .defineInRange("genericThresholdJ", 40.0, 0.1, 10000.0);
      b.pop();
      b.comment("Cosmetic particle/sound feedback rate limiting (CRACKED/CRITICAL states only).").push("feedback");
      FEEDBACK_COOLDOWN_TICKS = b.comment("Minimum ticks between feedback events for the same block position.")
         .defineInRange("feedbackCooldownTicks", 10, 0, 200);
      FEEDBACK_BUDGET_PER_TICK = b.comment("Shared damage feedback budget per tick. Below 12 also limits the break packet to this many positions.",
            "At 12 or above compatible nearby clients can receive up to 96 positions during a fast collapse.")
         .defineInRange("feedbackBudgetPerTick", 16, 1, 1000);
      b.pop();
      b.comment("Per-tool-tier impact energy thresholds, used when Drop Mode is set to By Force.").push("mining");
      NETHERITE_PICKAXE_MAX_J = b.comment("Max impact energy (J) that still drops as netherite-pickaxe tier. Only used when dropMode=BY_FORCE.")
         .defineInRange("netheritePickaxeMax", 100.0, 0.0, 100000.0);
      DIAMOND_PICKAXE_MAX_J = b.comment("Max impact energy (J) for diamond-pickaxe-tier drops.").defineInRange("diamondPickaxeMax", 300.0, 0.0, 100000.0);
      IRON_PICKAXE_MAX_J = b.comment("Max impact energy (J) for iron-pickaxe-tier drops.").defineInRange("ironPickaxeMax", 800.0, 0.0, 100000.0);
      STONE_PICKAXE_MAX_J = b.comment("Max impact energy (J) for stone-pickaxe-tier drops.").defineInRange("stonePickaxeMax", 2000.0, 0.0, 100000.0);
      WOODEN_PICKAXE_MAX_J = b.comment("Max impact energy (J) for wooden-pickaxe-tier drops. Impacts above this yield no drops (bare hand).")
         .defineInRange("woodenPickaxeMax", 5000.0, 0.0, 100000.0);
      b.pop();
      b.comment(new String[]{"Diagnostic logging toggles. High-frequency options generate heavy console output;", "useful when troubleshooting."})
         .push("debug");
      LOG_BLOCK_CALLBACK = b.comment(
            new String[]{
               "World block collision callback — logs blockId, pos, speed, and thin-block filter",
               "result on every collision. Extremely high frequency (one line per contact",
               "face, every physics step); suited to short test sessions."
            }
         )
         .define("worldBlockCollisionCallback", false);
      LOG_PATH1 = b.comment(
            new String[]{
               "World block damage — full enqueue + apply pipeline: kImpact, confinement factor,", "blockId, pos, ratio, damage state, and destruction result."
            }
         )
         .define("worldBlockDamageLog", false);
      LOG_PHASE3A = b.comment(
            new String[]{
               "Physics structure damage — full pipeline: enqueue (plotCp/bodyLocalCp/com/",
               "plotCenter), sublevel matching, break attempt (blockId/local coords/ratio/state),",
               "and destroy-block result."
            }
         )
         .define("physicsStructureDamageLog", false);
      LOG_PHASE4A = b.comment(
            new String[]{
               "Dynamic structure damage — full pipeline: contraption search, anchor",
               "accumulation/break threshold comparison, train derailment (kImpact/threshold/",
               "track beneath), minecart destruction (vehicle type/kImpact)."
            }
         )
         .define("dynamicStructureDamageLog", false);
      LOG_IMPACT_CAPTURE = b.comment(
            new String[]{
               "Raw physics capture — internals of the collision-processing pipeline: pair map",
               "size, whether a world contact was seen, snapshot map size. Extremely high",
               "frequency, fires every Rapier physics step."
            }
         )
         .define("impactCaptureDetail", false);
      LOG_BODY_SNAPSHOT = b.comment(
            new String[]{
               "Rigid body snapshots — logs position, linear/angular velocity, mass, center of",
               "mass, and rotation quaternion every time a body is sampled. High frequency,",
               "one line per active body per physics step."
            }
         )
         .define("rigidBodySnapshot", false);
      LOG_ENERGY_SUMMARY = b.comment(
            new String[]{
               "Energy summary — one summary line per tick with any collision: event count,",
               "kImpact range (min/max/sum), and which damage paths were active. Low frequency,",
               "enabled by default."
            }
         )
         .define("energySummary", true);
      LOG_PHASE3A_VERBOSE = b.comment(
            new String[]{
               "Verbose physics structure damage — adds the full per-block calculation path on",
               "top of physicsStructureDamageLog: mass, mass-normalization factor, hardness, blast resistance,",
               "per-block crack/break threshold, confinement factor, adjusted threshold, current",
               "accumulated kImpact, ratio, and damage state. Requires physicsStructureDamageLog also enabled.",
               "Disabled by default."
            }
         )
         .define("physicsStructureDamageVerbose", false);
      b.pop();
      b.pop();
      b.comment("Finite immunity thresholds available on new creative glue applications, in joules.")
         .push("creativeGlue");
      GLUE_MIN_J = b.comment("Weakest finite setting. Existing coatings keep their saved thresholds.")
         .defineInRange("minJoules", 100L, 1L, 1_000_000_000_000L);
      GLUE_MAX_J = b.comment("Strongest finite setting. Unlimited is a separate option.")
         .defineInRange("maxJoules", 100_000_000L, 1L, 1_000_000_000_000L);
      b.pop();
      SPEC = b.build();
   }

   // Keep the core damage rules loadable without Minecraft or NeoForge.
   public enum ModeOption implements TranslatableEnum {
      CUSTOM, PRACTICE, SURVIVAL, COMBAT, REALISTIC, DESTRUCTION;

      public GameplayMode mode() {
         return GameplayMode.valueOf(name());
      }

      @Override
      public Component getTranslatedName() {
         return Component.translatableWithFallback("true_impact.gameplayMode." + mode().id(), mode().id());
      }
   }

   public enum FailurePriority implements TranslatableEnum {
      FRACTURE, SHATTER;

      @Override
      public Component getTranslatedName() {
         return Component.translatable("true_impact.failurePriority." + name().toLowerCase(Locale.ROOT));
      }
   }

   public static enum DamagePreset implements TranslatableEnum {
      MILD(0.3),
      CONSERVATIVE(0.6),
      DEFAULT(1.0),
      INTENSE(2.5),
      DRAMATIC(6.0);

      private final double multiplier;

      private DamagePreset(double multiplier) {
         this.multiplier = multiplier;
      }

      public double multiplier() {
         return this.multiplier;
      }

      public Component getTranslatedName() {
         return Component.translatable("true_impact.damagePreset." + this.name().toLowerCase(Locale.ROOT));
      }
   }

   public static enum DropMode implements TranslatableEnum {
      DISABLED,
      BY_FORCE,
      ALL;

      public Component getTranslatedName() {
         return Component.translatable("true_impact.dropMode." + this.name().toLowerCase(Locale.ROOT));
      }
   }
}
