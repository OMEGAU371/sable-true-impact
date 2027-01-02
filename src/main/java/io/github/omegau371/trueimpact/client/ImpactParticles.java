package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.omegau371.trueimpact.ParticleConfig;
import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.ParticleSettings.Style;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.network.ImpactBurst;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import io.github.omegau371.trueimpact.platform.DistInfo;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.particles.ParticleGroup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import org.joml.Quaternionf;

/** Consumes visible world-space contacts on the client thread only. Never spawns entities. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class ImpactParticles {
   // One stable group across config reloads. Vanilla counts queued particles immediately,
   // releases slots on death, and clears its counts with the particle engine on reload.
   static final Optional<ParticleGroup> FRAGMENTS = Optional.of(new ParticleGroup(ParticleSettings.DEFAULT_LIMIT) {
      @Override public int getLimit() {
         return ParticleConfig.SPEC.isLoaded() ? ParticleConfig.PARTICLE_LIMIT.getAsInt() : super.getLimit();
      }
   });

   private static TextureAtlasSprite sparkGlow;
   private static TextureAtlasSprite sculkGlow;
   private static final TextureAtlasSprite[] detailed = new TextureAtlasSprite[DebrisKind.values().length];
   private static final TextureAtlasSprite[] neutral = new TextureAtlasSprite[DebrisKind.values().length];
   private static final TextureAtlasSprite[] pieces = new TextureAtlasSprite[DebrisKind.values().length];

   @SubscribeEvent
   static void reloadPieces(TextureAtlasStitchedEvent event) {
      TextureAtlas atlas = event.getAtlas();
      if (!TextureAtlas.LOCATION_PARTICLES.equals(atlas.location())) return;
      BlockVolume.reload();
      FireParticle.reload(atlas);
      for (var part : new DebrisKind[]{DebrisKind.BRICK, DebrisKind.RUBBLE, DebrisKind.GEL_BIT,
            DebrisKind.GEL_CUBE, DebrisKind.MAS_FINES, DebrisKind.MAS_SAND}) {
         if (part != DebrisKind.MAS_FINES && part != DebrisKind.MAS_SAND) {
            var art = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("true_impact", "clay_gel/" + part.texture));
            detailed[part.ordinal()] = art.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : art;
         }
         var gray = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("true_impact", "neutral/" + part.texture));
         neutral[part.ordinal()] = gray.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : gray;
      }
      var glow = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("true_impact", "impact/spark_glow"));
      sparkGlow = glow.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : glow;
      var halo = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("true_impact", "neutral/impact/spark_glow"));
      sculkGlow = halo.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : halo;
      for (var kind : DebrisKind.values()) {
         var sprite = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("true_impact", kind.texture));
         pieces[kind.ordinal()] = sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : sprite;
      }
   }

   private static WeakReference<ClientLevel> owner = new WeakReference<>(null);
   private static ImpactParticleBudget budget = new ImpactParticleBudget();
   private static FractureDust.Layers dustLayers = new FractureDust.Layers();
   private static long bursts, chips, dust, sparks, skipped;
   private static FragmentMotion lastChip = FragmentMotion.STILL;

   // Instance fields live only for one synchronous packet, including the sprite reference.
   private final Minecraft mc;
   private final ClientLevel level;
   private final Vec3 camera;
   private final int limit;
   private final ParticleSettings options = ParticleConfig.current();
   private final ThreadLocalRandom random = ThreadLocalRandom.current();
   private FragmentMotion acceleration;
   private TextureAtlasSprite lastSprite;
   private int lastColor;
   private TextureAtlasSprite lastLeaves;
   private int leafColor;
   private TextureAtlasSprite cherrySprite;
   private final CherryPalette cherry = new CherryPalette();
   private final FractureDust.Budget rockBudget = new FractureDust.Budget();
   private final FractureDust.Budget woodBudget = new FractureDust.Budget();
   private final FractureDust.Budget glassBudget = new FractureDust.Budget();
   private final FractureDust.Budget sculkBudget = new FractureDust.Budget();
   private int sculkMotes;
   private int souls;
   private TextureAtlasSprite lastGlass;
   private int glassColor;
   private GritTexels gritTexels;

   private ImpactParticles(Minecraft mc, ClientLevel level) {
      this.mc = mc;
      this.level = level;
      camera = mc.gameRenderer.getMainCamera().getPosition();
      limit = switch (mc.options.particles().get()) {
         case ALL -> ImpactParticleBudget.FULL;
         case DECREASED -> ImpactParticleBudget.REDUCED;
         case MINIMAL -> 0;
      };
   }

   public record Stats(long bursts, long chips, long dust, long sparks, long skipped, int peak) {}

   public static Stats stats() {
      return new Stats(bursts, chips, dust, sparks, skipped, budget.peak());
   }

   public static FragmentMotion lastChipVelocity() {
      return lastChip;
   }

   @SubscribeEvent
   public static void beginFrame(RenderFrameEvent.Pre event) {
      budget.beginFrame(System.nanoTime());
   }

   public static void emit(ImpactBurst b) {
      var batch = beginBatch();
      if (batch == null) return;
      if (b.valid()) batch.spawn(b, List.of(b));
      else skipped++;
   }

   public static void emitBatch(List<ImpactBurst> events) {
      if (events.isEmpty()) return;
      var batch = beginBatch();
      if (batch == null) return;
      // Optional contact puffs are appended after real impacts. They never divide a break's grant.
      int end = events.size();
      while (end > 0 && (events.get(end - 1).flags() & ImpactBurst.DUST_ONLY) != 0) end--;
      if (end > 0) batch.emitImpacts(end == events.size() ? events : events.subList(0, end));
      for (int i = end; i < events.size(); i++) {
         var puff = events.get(i);
         if (puff.valid()) batch.spawn(puff, List.of(puff));
      }
   }

   private void emitImpacts(List<ImpactBurst> events) {
      // Leave a visible patch of the ground even when a breaking metal plate arrives first.
      int first = -1;
      for (int i = 0; i < events.size(); i++) {
         var b = events.get(i);
         if (b.valid() && b.terrainBreak()) {
            first = i;
            spawn(b, events);
            break;
         }
      }
      for (int i = 0; i < events.size(); i++) {
         var b = events.get(i);
         if (i != first && b.valid()) spawn(b, events);
      }
   }

   private static ImpactParticles beginBatch() {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level == null) return null;
      if (owner.get() != level) {
         owner = new WeakReference<>(level);
         budget = new ImpactParticleBudget();
         dustLayers = new FractureDust.Layers();
         bursts = chips = dust = sparks = skipped = 0;
         lastChip = FragmentMotion.STILL;
      }
      return new ImpactParticles(mc, level);
   }

   private void spawn(ImpactBurst b, List<ImpactBurst> events) {
      spawn(b, events, false);
   }

   static void mine(ImpactBurst hit) {
      var batch = beginBatch();
      if (batch != null && hit.valid()) batch.spawn(hit, List.of(hit), true);
   }

   private void spawn(ImpactBurst b, List<ImpactBurst> events, boolean mining) {
      if (limit == 0 || options.limit() == 0 || options.density() == ParticleSettings.Density.OFF) return;
      BlockState state = b.state();
      ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
      var style = options.style(id.getNamespace(), id.getPath());
      if (style == Style.OFF) return;
      boolean custom = style != Style.AUTO;
      boolean blend = id.getNamespace().equals("aeronautics") && id.getPath().equals("levitite_blend");
      boolean liquid = state.is(Blocks.WATER) || state.is(Blocks.LAVA) || blend;
      boolean broken = (b.flags() & ImpactBurst.BREAK) != 0;
      boolean dustOnly = !broken && (b.flags() & ImpactBurst.DUST_ONLY) != 0;
      if (dustOnly && (custom || liquid || !ImpactBurst.drySolid(state))) return;
      boolean bare = state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE);
      if (bare ? !broken : !liquid && (state.is(Blocks.MOVING_PISTON) || !state.shouldSpawnTerrainParticles())) {
         skipped++;
         return;
      }
      boolean scrape = !broken && (b.flags() & ImpactBurst.SCRAPE) != 0;
      boolean moving = (b.flags() & ImpactBurst.MOVING) != 0;
      boolean sculk = broken && !custom && !mining && SculkBloom.matches(id.getNamespace(), id.getPath());
      double distance = camera.distanceToSqr(b.x(), b.y(), b.z());
      double power = Math.min(1.0, Math.sqrt(b.energy() / 1800.0));
      boolean wire = broken && state.is(Blocks.REDSTONE_WIRE);
      if (distance > 48 * 48) {
         skipped++;
         return;
      }
      var family = DebrisKind.Family.identify(id.getNamespace(), id.getPath())
         .withRope(broken && (b.flags() & ImpactBurst.ROPE) != 0);
      if (family == DebrisKind.Family.NO_DEBRIS || custom && bare) return;
      DeviceState properties = key -> DeviceFragments.read(b, key);
      var fire = broken && !custom ? FireSource.select(id.getNamespace(), id.getPath(), properties) : null;
      var shape = b.pose().shape() == null ? state : b.pose().shape();
      var geometry = broken && !bare && !wire && !liquid ? BlockVolume.of(shape) : null;
      boolean chain = !custom && state.is(Blocks.CHAIN);
      boolean links = chain && broken && shape.is(Blocks.CHAIN);
      // Count links instead of estimating metal volume. Cropping would remove the entire wire.
      var volume = geometry == null || links ? FragmentVolume.FULL : geometry.volume();
      boolean cake = !custom && shape == state && CakeFragments.matches(id.getNamespace(), id.getPath());
      int bites = cake && state.hasProperty(BlockStateProperties.BITES) ? state.getValue(BlockStateProperties.BITES) : 0;
      boolean composter = !custom && state.is(Blocks.COMPOSTER);
      int fill = composter && shape.is(Blocks.COMPOSTER)
         ? shape.getValue(net.minecraft.world.level.block.ComposterBlock.LEVEL) : 0;
      var shell = fill > 0 && broken ? BlockVolume.of(Blocks.COMPOSTER.defaultBlockState()) : geometry;
      int sourceLimit = wire ? RedstonePowder.wireLimit(b.energy()) : fire != null ? fire.limit() : ImpactParticleBudget.FULL;
      if (state.hasProperty(BlockStateProperties.CANDLES)) sourceLimit = 1 + state.getValue(BlockStateProperties.CANDLES);
      if (cake) sourceLimit = Math.min(sourceLimit, CakeFragments.limit(bites));
      boolean linkSparks = links && (b.flags() & ImpactBurst.FAST_IMPACT) != 0
         && pieces[DebrisKind.SPARK.ordinal()] != null && state.getFluidState().isEmpty() && !submerged(b.x(), b.y(), b.z());
      if (links) sourceLimit = UtilityFragments.LINKS + (linkSparks ? 2 : 0);
      boolean collapse = !mining && ImpactCloud.collapse(b, events);
      long now = System.nanoTime();
      int fps = mc.getFps();
      int count = budget.takeImpact(level.getGameTime(), now, limit, fps,
         distance, power, broken, scrape, broken || b.energy() >= 500, events.size(),
         dustOnly ? 1 : mining ? 5 : sourceLimit, volume, options.density(), options.burstLimit(), collapse);
      if (count == 0) {
         skipped++;
         return;
      }

      if (custom || family == DebrisKind.Family.DEFAULT) {
         family = ParticleStyle.resolve(style, family, options.adaptive(), level, state);
      } else if (options.adaptive() && ParticleStyle.external(id.getNamespace())) {
         var inferred = AdaptiveFragments.resolve(level, state);
         if (inferred != DebrisKind.Family.DEFAULT) family = inferred;
      }
      MaterialClass material = MaterialThresholdProfile.classify(id.toString());
      boolean metal = material == MaterialClass.METAL || state.is(Blocks.NETHERITE_BLOCK);
      var device = custom ? null : DeviceFragments.at(id, b);
      boolean hardware = family == DebrisKind.Family.HARDWARE;
      boolean natural = family == DebrisKind.Family.NATURAL;
      boolean masonry = family == DebrisKind.Family.MASONRY || family == DebrisKind.Family.BAMBOO || family == DebrisKind.Family.SEDIMENT;
      int biome = -1;
      var position = BlockPos.containing(b.x(), b.y(), b.z());
      var shift = !moving && shape.hasOffsetFunction() ? shape.getOffset(level, position) : Vec3.ZERO;
      if (family == DebrisKind.Family.TANK) {
         var tankShape = state.getBlock().getStateDefinition().getProperty("shape");
         if (tankShape != null && state.getValue(tankShape).toString().equalsIgnoreCase("plain")) {
            family = DebrisKind.Family.UNWINDOWED_TANK;
         }
      }
      var source = FragmentMotion.inherit(moving, b.vx(), b.vy(), b.vz());
      var machine = b.machine();
      var rotor = machine.wx() == 0 && machine.wy() == 0 && machine.wz() == 0 ? RotorMotion.STOPPED : new RotorMotion(
         new FragmentMotion(machine.wx(), machine.wy(), machine.wz()), new FragmentMotion(camera.x - b.x(), camera.y - b.y(), camera.z - b.z()));
      boolean redstone = !custom && (wire || broken && state.is(Blocks.REDSTONE_BLOCK));
      var normal = wire ? new FragmentMotion(machine.direction().x, machine.direction().y, machine.direction().z).unitOrUp()
         : new FragmentMotion(b.nx(), b.ny(), b.nz()).unitOrUp();
      var basis = new FragmentMotion.Spray(normal);
      var dir = machine.direction();
      var ejection = dir.lengthSqr() > 0 ? new FragmentMotion.Spray(new FragmentMotion(dir.x, dir.y, dir.z).unitOrUp()) : null;
      boolean dry = !mining && !custom && !liquid && !bare && !scrape && !cake && !wire && fire == null
         && !(natural && NaturalFragments.fleshy(id.getPath()))
         && family != DebrisKind.Family.FOLIAGE && family != DebrisKind.Family.SLIME && family != DebrisKind.Family.HONEY
         && family != DebrisKind.Family.WATER && family != DebrisKind.Family.LAVA && ImpactBurst.drySolid(state);
      DustProfile profile = custom || mining || scrape ? null : redstone ? DustProfile.REDSTONE : metal ? null : ImpactDust.profile(state);
      if (profile == DustProfile.DIRT && !dry) profile = null;
      if (profile == null && broken && !mining && !custom && !metal && ImpactDust.timber(state, id.getNamespace().equals("minecraft"))) {
         profile = DustProfile.WOOD;
      }
      if (profile == null && dry && broken && family.shedsRockDust(material == MaterialClass.STONE
         || material == MaterialClass.GENERIC && state.getSoundType() == net.minecraft.world.level.block.SoundType.STONE,
         id.getPath())) {
         profile = DustProfile.ROCK;
      }
      if (!broken) profile = dry ? DustProfile.FINES : null;
      else if (sculk) profile = DustProfile.FINES;
      else if (dry && profile == null) profile = DustProfile.FINES;
      boolean fast = (b.flags() & ImpactBurst.FAST_IMPACT) != 0;
      boolean gentle = !collapse && FractureDust.gentle(profile, broken, fast, b.energy());
      double scale = profile == null || gentle || profile == DustProfile.WOOD ? 0 : ImpactCloud.scale(b, events, redstone);
      if (collapse && profile == DustProfile.DIRT && !moving) scale = Math.max(0.65, scale);
      if (profile == DustProfile.POWDER && !gentle) scale *= 0.52;
      FractureDust plan = profile == null ? null
         : sculk ? new FractureDust(DustProfile.Size.MEDIUM, 0.18)
         : broken && profile == DustProfile.FINES && family == DebrisKind.Family.GLASS
            ? FractureDust.glass(fast, b.energy(), scale)
            : FractureDust.plan(profile, family, id.getPath(), material,
               state.getBlock().defaultDestroyTime(), state.getBlock().getExplosionResistance(), b.energy(), scale);
      if (plan == null && dry) {
         profile = DustProfile.FINES;
         plan = new FractureDust(DustProfile.Size.SMALL, 0);
      } else if (plan == null) profile = null;
      else if (gentle) plan = new FractureDust(DustProfile.Size.LARGE, plan.fraction());
      var lineOffset = wire ? normal.scaled(-0.5 + 1.0 / 32) : FragmentMotion.STILL;
      FragmentMotion face = FragmentMotion.STILL;
      boolean partialSolid = (dry || sculk) && geometry != null && geometry.canSample() && !geometry.isCube();
      if (profile != null) {
         // Terrain feedback uses the block centre. Moving and scrape contacts are already in world space.
         if (!wire && !moving && !scrape && !partialSolid) {
            face = DustProfile.toSurface(b.x(), b.y(), b.z(), normal);
            if (face.y() == 0.5 && (state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH))) {
               face = face.scaled(0.875);
            }
         }
         if (!state.getFluidState().isEmpty() || submerged(b.x(), b.y(), b.z())
            || (face != FragmentMotion.STILL && submerged(b.x() + face.x(), b.y() + face.y(), b.z() + face.z()))) {
            profile = null;
         } else if (!ImpactDust.ready(profile, plan.size())) profile = null;
      }
      // Liquid splashes replace a share of the chips. Never create a second unbudgeted burst.
      boolean internal = broken && machine.fluid() != null;
      ImpactSplash splash = !dustOnly && !custom && !mining && !liquid && !scrape && count >= 2 && (internal || b.energy() >= 100)
         ? ImpactSplash.at(level, b, family) : null;
      if (acceleration == null) acceleration = gravity(level);
      if (fire != null && (splash != null || !state.getFluidState().isEmpty() || submerged(b.x(), b.y(), b.z()))) fire = null;
      if (bare && fire == null) return;
      if (splash != null || fire != null) profile = null;
      if (dustOnly && profile == null) return;
      if (fire != null) {
         int airborne = fire.airborne(count);
         emitFire(b, source, fire, airborne, power, geometry);
         count -= airborne;
         if (count == 0) {
            bursts++;
            return;
         }
      }
      // Sparks and splashes use the ordinary grant even on a detailed single break.
      int secondary = Math.min(count, Math.min(6 + (int)(power * 6), Math.max(1, ImpactParticleBudget.FULL / events.size())));
      // Bulk velocity can be zero for struck terrain, or large for two bodies travelling together.
      // Only the server knows the relative approach at the actual point of contact.
      int hotCount = !dustOnly && !custom && fire == null && splash == null && pieces[DebrisKind.SPARK.ordinal()] != null
         ? MetalSparks.amount(id.getNamespace(), id.getPath(), family, scrape,
            (b.flags() & ImpactBurst.FAST_IMPACT) != 0, secondary) : 0;
      boolean spark = hotCount > 0 && (links ? linkSparks
         : state.getFluidState().isEmpty() && !submerged(b.x(), b.y(), b.z()));
      if (links) count = Math.min(count, UtilityFragments.LINKS + (spark ? hotCount : 0));
      boolean singleCube = broken && !mining && events.size() == 1 && geometry != null && geometry.isCube()
         && sourceLimit == ImpactParticleBudget.FULL && fire == null && !links && !cake;
      int extra = singleCube ? budget.singleBreakBonus(now, limit, fps, distance, power, count, options.density(), options.burstLimit()) : 0;
      int effects = splash != null ? Math.max(1, count / 4) : spark ? hotCount : 0;
      int puffs = 0;
      int grains = 0;
      double crushed = 0;
      if (profile != null) {
         var fines = sculk ? sculkBudget : profile == DustProfile.WOOD ? woodBudget
            : family == DebrisKind.Family.GLASS ? glassBudget : rockBudget;
         int base = plan.amount(profile, fines, broken, gentle, count, extra, secondary, scale, collapse, events.size());
         if (dry && broken && profile != DustProfile.SNOW) {
            var strength = profile == DustProfile.WOOD ? MaterialClass.WOOD : metal ? MaterialClass.METAL : material;
            crushed = ImpactPowder.fraction(b.energy(), state.getBlock().defaultDestroyTime(),
               state.getBlock().getExplosionResistance(), strength);
            var peak = ImpactPowder.peak(plan.size(), crushed);
            if (crushed > 0 && ImpactDust.ready(DustProfile.FINES, peak)) {
               profile = DustProfile.FINES;
               plan = new FractureDust(peak, 0);
               scale = Math.max(scale, crushed);
               gentle = false;
            } else crushed = 0;
         }
         var split = ImpactPowder.split(count + extra, base, effects, crushed, events.size());
         puffs = split.dust();
         grains = split.grit();
         effects = puffs + split.sparks();
         count = split.chips() + grains + effects;
      } else {
         count += extra;
      }
      // The first soil fragment supplies the material colour. Keep it even at low density.
      boolean soulSoil = !custom && SoulFlight.fromSoil(id.getNamespace(), id.getPath(), broken, count - effects, souls)
         && pieces[DebrisKind.SOUL.ordinal()] != null;
      var moteSprite = pieces[DebrisKind.SPARK.ordinal()];
      int motes = sculk && moteSprite != null ? SculkBloom.motes(count - effects, sculkMotes, device != null) : 0;
      int seed = extra > 0 ? random.nextInt(64) : 0;
      boolean clothOrPaper = family == DebrisKind.Family.CARDBOARD || family == DebrisKind.Family.BOUND_BOARD
         || family == DebrisKind.Family.SAIL || family == DebrisKind.Family.ENVELOPE
         || family == DebrisKind.Family.ENVELOPE_SHAFT || family == DebrisKind.Family.CLOTH
         || family == DebrisKind.Family.HAY || family == DebrisKind.Family.BOOK
         || id.getPath().endsWith("_seat") || id.getPath().endsWith("_bed")
         || id.getPath().endsWith("_table_cloth") || id.getPath().endsWith("_banner")
         || id.getPath().endsWith("_carpet") || id.getPath().endsWith("_wool")
         || id.getPath().contains("cardboard");
      var outward = collapse && !moving && profile == DustProfile.DIRT
         ? ImpactCloud.outward(b, events, normal) : FragmentMotion.STILL;
      double dustSpray = scrape ? 0.045 : 0.08 + 0.19 * power;
      double spray = dustSpray * (family == DebrisKind.Family.SNOW ? 1.60
         : family == DebrisKind.Family.FOLIAGE ? 1.58
         : family == DebrisKind.Family.SLIME ? 1.58
         : family == DebrisKind.Family.HONEY ? 1.42
         : clothOrPaper ? 1.85
         : switch (material) {
            case BRITTLE -> 1.25;
            case SOFT_SOIL -> 0.75;
            default -> 1.0;
         });

      if (wire) spray *= 0.38 + scale * 0.34;
      if (mining) spray *= 0.72;

      int waterTint = state.is(Blocks.WET_SPONGE) || state.is(Blocks.WATER_CAULDRON) || family == DebrisKind.Family.WATER || (splash != null && splash.family() == DebrisKind.Family.WATER)
         ? BiomeColors.getAverageWaterColor(level, BlockPos.containing(b.x(), b.y(), b.z())) : 0xffffff;
      var debrisMaterial = hardware ? (id.getPath().equals("wooden_bracket") ? MaterialClass.WOOD : MaterialClass.METAL) : material;
      if (family == DebrisKind.Family.ROCK || family == DebrisKind.Family.BRICKWORK) debrisMaterial = MaterialClass.STONE;
      FragmentPhysics physics = FragmentPhysics.of(family, debrisMaterial, state.getBlock().getExplosionResistance());
      if (!liquid && DistInfo.isSableLoaded()) physics = SableFragmentProperties.read(state, physics);
      if (internal && splash != null && splash.family() == DebrisKind.Family.WATER) {
         waterTint = ImpactSplash.tint(machine.fluid(), waterTint);
      }
      var flow = internal ? new FragmentMotion(machine.fx(), machine.fy(), machine.fz()) : FragmentMotion.STILL;
      var splashBasis = splash == null ? null : new FragmentMotion.Spray(flow.unitOrUp());
      // A reduced budget can leave just one dust sprite and no chip to sample.
      int signal = wire ? state.getValue(BlockStateProperties.POWER) : redstone ? 15 : 0;
      boolean matched = !custom && (state.is(Blocks.BRICKS) || state.is(Blocks.BRICK_SLAB)
         || state.is(Blocks.BRICK_STAIRS) || state.is(Blocks.BRICK_WALL) || state.is(Blocks.SLIME_BLOCK)
         || family == DebrisKind.Family.SCULK || profile == DustProfile.SAND || state.is(Blocks.SAND)
         || state.is(Blocks.RED_SAND) || state.is(Blocks.SUSPICIOUS_SAND));
      int color = !redstone && profile != null && count == effects
         ? dustColor(mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(state)) : 0;
      TextureAtlasSprite palette = matched ? mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(state) : null;
      if (palette != null) color = sampleColor(palette, 16);
      int powderColor = -1;
      if (profile == DustProfile.FINES && (puffs > 0 || grains > 0)) {
         var texture = palette != null ? palette : mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
         if (grains > 0) {
            if (gritTexels == null) gritTexels = new GritTexels();
            gritTexels.reset(texture);
         }
         powderColor = sampleColor(texture, 16, true, grains > 0 ? gritTexels : null);
         if (powderColor == -1) powderColor = 0xbabfc4;
         if (sculk) powderColor = SculkBloom.mist(powderColor);
      }
      for (int i = 0; i < count; i++) {
         // The first dust frame lies on the tangent plane. Only chips get an outward offset.
         boolean plume = i >= count - puffs;
         DebrisKind kind = i >= count - effects || style == Style.VANILLA || (chain && !broken) ? null
            : soulSoil && i == 1 ? DebrisKind.SOUL
            : hardware ? HardwareFragments.piece(id.getPath(), properties, i)
            : natural ? NaturalFragments.burstPiece(id.getPath(), properties, i, count - effects - grains,
               position.getX() + position.getY() + position.getZ())
            : masonry ? MasonryFragments.piece(id.getPath(), properties, i)
            : device == null ? family.piece(id.getPath(), i) : device.piece(i);
         if (kind == DebrisKind.UTIL_CINDER && fire != null && fire.kind() == FireSource.Kind.CANDLE) {
            kind = DebrisKind.UTIL_WAX;
         }
         boolean rotaryPart = broken && (device == null ? RotorMotion.turns(family, kind) : device.turns(kind));
         var launch = ejection != null && DeviceFragments.directed(kind) ? ejection : basis;
         FragmentMotion offset;
         if (mining) offset = FragmentMotion.STILL;
         else if (links && i < count - effects) {
            // Space the surviving samples along the local chain axis, then follow the pose of its body.
            double at = (i + 0.5) / (count - effects) - 0.5;
            var axis = shape.getValue(BlockStateProperties.AXIS);
            offset = b.pose().rotate(new FragmentMotion(axis.choose(at, 0, 0),
               axis.choose(0, at, 0), axis.choose(0, 0, at)));
         }
         else if (cake && broken && kind != null) {
            offset = b.pose().rotate(CakeFragments.offset(kind, bites, !state.is(Blocks.CAKE), random));
         }
         else if (geometry != null && geometry.canSample() && (!plume || partialSolid) && (splash == null || i < count - effects)) {
            boolean contents = fill > 0 && (kind == DebrisKind.UTIL_COMPOST || kind == DebrisKind.UTIL_MEAL);
            offset = b.pose().rotate(contents ? ModelGrid.compostSample(fill, random)
               : extra > 0 && i < count - effects ? FragmentVolume.cubeSample(i, seed, random) : shell.sample(random));
            if (shift != Vec3.ZERO) offset = new FragmentMotion(offset.x() + shift.x, offset.y() + shift.y, offset.z() + shift.z);
         } else if (wire) offset = basis.sample(lineOffset, 0.10, plume ? 0 : 0.04, random);
         else offset = rotaryPart ? rotor.offset(random) : launch.sample(FragmentMotion.STILL, 0.14, plume ? 0 : 0.14, random);
         double x = b.x() + offset.x(), y = b.y() + offset.y(), z = b.z() + offset.z();
         if (i < count - effects) {
            if (i >= count - effects - motes) {
               var v = options.launch(source, basis.sample(source, 0.16 + power * 0.1, 0.11, random), normal);
               mc.particleEngine.add(new SculkMote(level, x, y, z, v, moteSprite, sculkGlow, options, FRAGMENTS));
               sculkMotes++;
               chips++;
               continue;
            }
            var origin = source;
            if (family == DebrisKind.Family.BELT && kind == DebrisKind.RUBBER_STRIP) {
               origin = new FragmentMotion(source.x() + machine.belt().x, source.y() + machine.belt().y, source.z() + machine.belt().z);
            }
            if (i >= count - effects - grains && !(soulSoil && i == 1)) {
               // Retain the original part's motion, but sample one visible texel of the block.
               if (gritTexels.size == 0) continue;
               if (rotaryPart) origin = rotor.inherit(origin, offset);
               var velocity = ImpactPowder.launchGrit(origin, basis, normal, crushed, options, random);
               Chip grain = new Chip(level, state, x, y, z, velocity, acceleration, physics, options);
               grain.singleTexel(gritTexels);
               mc.particleEngine.add(grain);
               lastChip = velocity;
               chips++;
               continue;
            }
            var axis = launch == basis ? normal : new FragmentMotion(dir.x, dir.y, dir.z).unitOrUp();
            double chipSpray = !rotaryPart && kind != null && kind.floats() && !clothOrPaper
               && family != DebrisKind.Family.SNOW && family != DebrisKind.Family.FOLIAGE
               ? spray * 1.55 : spray;
            boolean struck = broken && fast && !mining && !liquid && !wire && !rotaryPart && launch == basis
               && (b.flags() & ImpactBurst.SHEAR) == 0 && WallFilm.of(kind) == null
               && kind != DebrisKind.SOUL && (kind == null || kind.weight > 0);
            boolean ricochet = (collapse || struck) && moving && launch == basis && (i & 1) == 0;
            FragmentMotion velocity = rotaryPart ? rotor.launch(origin, offset, spray, random, options, axis)
               : ricochet
                  ? launch.scatter(origin, chipSpray, random)
                  : struck ? launch.impact(origin, chipSpray, power, random)
                  : launch.sample(origin, chipSpray, random);
            if (!rotaryPart && material == MaterialClass.WOOD && !moving && state.hasProperty(BlockStateProperties.AXIS)) {
               // A terrain log has a known world grain. Do not interpret a rotating plot's local axis as world space.
               double split = random.nextDouble(-spray, spray);
               var grain = state.getValue(BlockStateProperties.AXIS);
               velocity = new FragmentMotion(velocity.x() + grain.choose(split, 0, 0),
                  velocity.y() + grain.choose(0, split, 0), velocity.z() + grain.choose(0, 0, split));
            }
            if (!rotaryPart) velocity = options.launch(origin, velocity, axis);
            if (kind == DebrisKind.SOUL) {
               var sprite = pieces[kind.ordinal()];
               if (broken && souls < 2 && sprite != null) {
                  var flight = SoulFlight.launch(velocity, random.nextDouble() * Math.TAU);
                  mc.particleEngine.add(new Soul(level, x, y, z, sprite, flight, options));
                  lastChip = flight.step(0);
                  souls++;
                  chips++;
                  continue;
               }
               kind = family == DebrisKind.Family.SCULK ? DebrisKind.SCULK_CHIP : null;
            }
            var piecePhysics = WallFilm.of(kind) != null ? FragmentPhysics.LIQUID : physics;
            boolean hot = fire != null && fire.burnsWood() && (kind == DebrisKind.UTIL_CHAR
               || kind == DebrisKind.UTIL_CINDER || kind == DebrisKind.UTIL_SOUL_CINDER);
            Chip chip = hot && FireParticle.charcoal(fire.soul()) != null
               ? new Ember(level, state, x, y, z, velocity, acceleration, piecePhysics, fire.soul(), options)
               : new Chip(level, state, x, y, z, velocity, acceleration, piecePhysics, options);
            // Sample the block before changing the UVs to a fragment silhouette.
            if (i == 0 && !matched && style != Style.VANILLA) {
               if (natural || masonry || hardware || composter || family == DebrisKind.Family.DEFAULT) {
                  color = sampleColor(chip.dustSprite(), 16);
                  biome = mc.getBlockColors().getColor(state, level, position, 0);
               } else if (kind == DebrisKind.LEAF_CHERRY) {
                  if (cherrySprite != chip.dustSprite()) {
                     cherrySprite = chip.dustSprite();
                     cherry.read(cherrySprite.contents().width(), cherrySprite.contents().height(),
                        (x0, y0) -> cherrySprite.getPixelRGBA(0, x0, y0));
                  }
                  color = mc.getBlockColors().getColor(state, level, position, 0);
               } else if (family == DebrisKind.Family.FOLIAGE) {
                  if (lastLeaves != chip.dustSprite()) {
                     lastLeaves = chip.dustSprite();
                     leafColor = sampleColor(lastLeaves, 16);
                  }
                  BlockPos pos = BlockPos.containing(b.x(), b.y(), b.z());
                  color = DebrisKind.foliageColor(leafColor, mc.getBlockColors().getColor(state, level, pos, 0));
               } else if (family == DebrisKind.Family.GLASS || family == DebrisKind.Family.GEM) {
                  if (lastGlass != chip.dustSprite()) {
                     lastGlass = chip.dustSprite();
                     glassColor = sampleColor(lastGlass, 16, true);
                  }
                  int dye = state.getBlock() instanceof BeaconBeamBlock beam ? beam.getColor().getMapColor().col : -1;
                  color = DebrisKind.glassColor(glassColor, dye);
               } else if (family == DebrisKind.Family.WOOD_WINDOW || family == DebrisKind.Family.IRON_WINDOW) {
                  color = frameColor(chip.dustSprite());
               } else if (family == DebrisKind.Family.COPPER) {
                  // The centre of a grate can be transparent at every point on a sparse grid.
                  color = sampleColor(chip.dustSprite(), 16);
               } else if (family == DebrisKind.Family.ENVELOPE_SHAFT) {
                  // Every encased shaft advertises white fabric. Sample the matching envelope from the active pack.
                  String path = id.getPath();
                  var coverId = id.withPath(path.substring(0, path.length() - "_encased_shaft".length()));
                  var cover = BuiltInRegistries.BLOCK.getOptional(coverId).orElse(null);
                  color = dustColor(cover == null ? chip.dustSprite()
                     : mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(cover.defaultBlockState()));
               } else color = dustColor(chip.dustSprite());
            }
            if (kind != null && pieces[kind.ordinal()] != null) {
               boolean pane = (kind == DebrisKind.SHARD || kind == DebrisKind.SLIVER) && family != DebrisKind.Family.GLASS;
               int rgb = kind == DebrisKind.WATER_DROP ? waterTint : pane ? 0xaad1d7 : color;
               if (kind.devicePart && device != null) rgb = device.tint(kind, color);
               if (kind == DebrisKind.HONEY_DROP || kind == DebrisKind.HONEY_BEAD) rgb = WallFilm.HONEY.rgb;
               boolean blossom = kind == DebrisKind.LEAF_CHERRY;
               if (blossom) {
                  int texel = cherry.color(random.nextInt(cherry.size()));
                  rgb = DebrisKind.foliageColor(texel, color);
                  // The diagonal two-pixel mask reads as a small leaf beside the broader petal mask.
                  if (CherryPalette.green(texel) && pieces[DebrisKind.LEAF_BIRCH.ordinal()] != null) {
                     kind = DebrisKind.LEAF_BIRCH;
                  }
               }
               chip.shape(kind, rgb);
               if (blossom) chip.setTint(rgb);
               if (GenericFragments.isGeneric(kind)) chip.setTint(GenericFragments.tint(color, biome));
               if (natural && kind != DebrisKind.WATER_DROP) chip.setTint(NaturalFragments.tint(id.getPath(), properties, kind, color, biome));
               if (hardware) chip.setTint(HardwareFragments.tint(id.getPath(), properties, kind, color));
               if (masonry) chip.setTint(MasonryFragments.tint(id.getPath(), properties, kind, color, biome));
               if (palette != null && (neutral[kind.ordinal()] != null || kind == DebrisKind.SCULK_CHIP)) {
                  chip.matchMaterial(palette, color);
               }
               if (kind.snowflake() || kind == DebrisKind.BLEND_MOTE) chip.setColor(1, 1, 1);
               if (wire) chip.wirePower = signal;
               if (family == DebrisKind.Family.LOG && kind == DebrisKind.TWIG) chip.setTint(color);
               if (device != null && (kind == DebrisKind.FIBRE || kind == DebrisKind.SAIL_CORNER || kind == DebrisKind.CANVAS_STRIP)) {
                  chip.setTint(device.tint(kind, color));
               }
               if (rotaryPart) chip.spin = rotor.roll;
               if ((family == DebrisKind.Family.WINCH || family == DebrisKind.Family.DRUM)
                  && (kind == DebrisKind.STEEL_CHIP || kind == DebrisKind.SHAFT_PIN)) {
                  chip.setColor(0.64F, 0.61F, 0.62F);
               }
               if (broken && (kind == DebrisKind.CORD_END || kind == DebrisKind.RUBBER_STRIP
                  || kind == DebrisKind.SPRING_COIL || kind == DebrisKind.SIM_SMALL_COIL || kind == DebrisKind.SIM_WIDE_COIL)) {
                  chip.delayRelease(origin);
               }
            }
            // Spread only the local impulse over the first four ticks. Inherited linear
            // and angular velocity are immediate, and contact cancels any residual kick.
            if (struck && !ricochet && options.physics() && chip.release == null) chip.delayRelease(origin);
            if (composter) chip.crop(3);
            else if (!hot && volume != FragmentVolume.FULL) chip.crop(volume.pixels());
            mc.particleEngine.add(chip);
            lastChip = chip.release == null ? velocity : new FragmentMotion(
               velocity.x() - chip.release.x(), velocity.y() - chip.release.y(), velocity.z() - chip.release.z());
            chips++;
         } else if (splash != null) {
            var drop = splash.family().piece("", count - i - 1);
            if (pieces[drop.ordinal()] == null) continue;
            var velocity = splashBasis.sample(internal ? source : FragmentMotion.STILL, spray * options.spread() * options.force(), spray * options.force(), random);
            Chip chip = new Chip(level, state, x, internal ? y : splash.y(), z, velocity, acceleration, FragmentPhysics.LIQUID, options);
            chip.shape(drop, drop == DebrisKind.HONEY_DROP || drop == DebrisKind.HONEY_BEAD ? WallFilm.HONEY.rgb : waterTint);
            mc.particleEngine.add(chip);
            chips++;
         } else if (plume) {
            int layer = count - i - 1;
            var size = crushed > 0 ? ImpactPowder.layer(plan.size(), layer)
               : dustLayers.next(profile, plan.size(), layer, puffs, level.getGameTime());
            if (!ImpactDust.ready(profile, size)) size = plan.size();
            boolean high = profile != DustProfile.ROCK && (i & 1) == 0;
            // Keep a slower, dense core behind the faster front. The core retains the source signal.
            if (profile == DustProfile.REDSTONE) high = layer % 4 == 0;
            double cloudSpeed = dustSpray * (gentle ? 0.42 : 0.68);
            if (collapse && !moving && profile == DustProfile.DIRT) cloudSpeed *= 1.65;
            // Keep the main cloud close to the break while the fine rim spreads further.
            double core = crushed > 0 && layer == 0 ? 0.42 : 1;
            var velocity = profile.launch(basis, source, cloudSpeed * core, (redstone ? scale * 0.25 : scale) * core,
               core < 1 || high, random);
            if (outward != FragmentMotion.STILL) {
               var push = outward.scaled((0.6 + 0.45 * power) * random.nextDouble(0.65, 1.15));
               velocity = new FragmentMotion(velocity.x() + push.x(), velocity.y() + push.y(), velocity.z() + push.z());
            }
            mc.particleEngine.add(new ImpactDust(level, profile, matched, x + face.x(), y + face.y(), z + face.z(),
               powderColor == -1 ? color : powderColor, options.launch(source, velocity, normal), acceleration, size, moving ? null : normal,
               redstone ? RedstonePowder.charge(signal, layer) : 0, options));
            dust++;
         } else if (spark) {
            var velocity = options.launch(source, basis.sample(source, spray * 1.4, random), normal);
            mc.particleEngine.add(new Spark(level, state, x, y, z, velocity, acceleration, null, options));
            sparks++;
         }
      }
      bursts++;
   }

   private void emitFire(ImpactBurst b, FragmentMotion source, FireSource fire, int count, double power, BlockVolume geometry) {
      double dx = 0, dz = 0;
      double dy = switch (fire.kind()) {
         case TORCH -> 0.16;
         case WALL -> 0.20;
         case CAKE -> 0.375;
         case BURNER -> 0.30;
         case FURNACE -> -0.20;
         case OPEN -> -0.16;
         default -> 0.0;
      };
      if ((fire.kind() == FireSource.Kind.WALL || fire.kind() == FireSource.Kind.FURNACE)
            && b.state().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
         var facing = b.state().getValue(BlockStateProperties.HORIZONTAL_FACING);
         double offset = fire.kind() == FireSource.Kind.WALL ? -0.27 : 0.43;
         dx = offset * facing.getStepX();
         dz = offset * facing.getStepZ();
      }
      var base = b.pose().rotate(new FragmentMotion(dx, dy, dz));
      double radius = switch (fire.kind()) {
         case OPEN, CAMP, BURNER -> 0.28;
         case FURNACE, ENGINE -> 0.18;
         default -> 0.065;
      };
      var rise = acceleration.scaled(-1).unitOrUp();
      var up = new FragmentMotion.Spray(rise);
      for (int i = 0; i < count; i++) {
         var offset = fire.kind() == FireSource.Kind.CANDLE && geometry != null
            ? b.pose().rotate(geometry.wick(random))
            : fire.kind() == FireSource.Kind.CAKE ? base : up.sample(base, radius, 0.05, random);
         double px = b.x() + offset.x(), py = b.y() + offset.y(), pz = b.z() + offset.z();
         var part = fire.part(i);
         if (part == FireSource.Part.SPARK) {
            if (pieces[DebrisKind.SPARK.ordinal()] == null) continue;
            var velocity = up.sample(source, 0.13 + power * 0.14, 0.17 + power * 0.12, random);
            mc.particleEngine.add(new Spark(level, b.state(), px, py, pz, options.launch(source, velocity, rise), acceleration.scaled(0.44), fire, options));
            sparks++;
         } else {
            boolean ash = part == FireSource.Part.ASH;
            boolean small = fire.small(i);
            if (FireParticle.frames(fire.soul(), ash, small) == null) continue;
            double spread = (0.045 + power * 0.05) * (radius < 0.1 ? 0.6 : 1);
            var velocity = up.sample(source, spread, ash ? 0.06 : small ? 0.075 : 0.095, random);
            mc.particleEngine.add(new FireParticle(level, px, py, pz, options.launch(source, velocity, rise), acceleration, fire.soul(), ash, small, options));
            dust++;
         }
      }
   }

   private boolean submerged(double x, double y, double z) {
      BlockPos pos = BlockPos.containing(x, y, z);
      return level.hasChunkAt(pos) && !level.getFluidState(pos).isEmpty();
   }

   private int dustColor(TextureAtlasSprite sprite) {
      if (lastSprite != sprite) {
         lastSprite = sprite;
         lastColor = sampleColor(sprite, 4);
      }
      return lastColor;
   }

   private static FragmentMotion gravity(ClientLevel level) {
      if (DistInfo.isSableLoaded()) {
         var g = dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData.getGravity(level);
         if (g.isFinite()) return new FragmentMotion(g.x, g.y, g.z).scaled(1.0 / (20 * 20));
      }
      return new FragmentMotion(0, -0.04, 0);
   }

   /** Sculk wisps share the fragment budget but never enter the solid landing or burial path. */
   private static final class Soul extends TextureSheetParticle {
      private final SoulFlight flight;

      Soul(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite,
           SoulFlight flight, ParticleSettings settings) {
         super(level, x, y, z);
         this.flight = flight;
         setSprite(sprite);
         quadSize = DebrisKind.SOUL.halfWidth();
         lifetime = settings.ticks(32 + random.nextInt(13));
         hasPhysics = false;
      }

      @Override public Optional<ParticleGroup> getParticleGroup() { return FRAGMENTS; }
      @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

      @Override public void tick() {
         xo = x;
         yo = y;
         zo = z;
         oRoll = roll;
         if (++age >= lifetime) {
            remove();
            return;
         }
         var v = flight.step(age - 1);
         // Clip the drift at walls and ceilings without a bounce or a second Sable impulse.
         var step = Entity.collideBoundingBox(null, new Vec3(v.x(), v.y(), v.z()), getBoundingBox(), level, List.of());
         setPos(x + step.x, y + step.y, z + step.z);
         roll = (float)Math.sin(flight.phase() + age * 0.19) * 0.16F;
      }

      @Override public void render(VertexConsumer out, Camera camera, float partialTick) {
         setAlpha(SoulFlight.opacity((age + partialTick) / lifetime));
         super.render(out, camera, partialTick);
      }

      @Override protected int getLightColor(float partialTick) {
         int packed = super.getLightColor(partialTick);
         return LightTexture.pack(Math.max(9, LightTexture.block(packed)), LightTexture.sky(packed));
      }
   }

   /** A cooled coal is still a solid fragment, with the same contact and burial rules as other chips. */
   private static final class Ember extends Chip {
      private final boolean blue;
      private final int duration;

      Ember(ClientLevel level, BlockState state, double x, double y, double z, FragmentMotion velocity,
            FragmentMotion acceleration, FragmentPhysics physics, boolean blue, ParticleSettings settings) {
         super(level, state, x, y, z, velocity, acceleration, physics, settings);
         this.blue = blue;
         duration = tuning.ticks(17 + random.nextInt(12));
      }

      @Override void shape(DebrisKind shape, int rgb) {
         super.shape(shape, rgb);
         quadSize = 3 / 32F;
         setSprite(FireParticle.charcoal(blue)[0]);
      }

      @Override public void tick() {
         super.tick();
         var frames = FireParticle.charcoal(blue);
         if (frames != null && age <= duration) setSprite(frames[age * (frames.length - 1) / duration]);
      }

      @Override int glow(float partialTick) {
         return SparkCooling.light(SparkCooling.heat(age + partialTick, duration), 0);
      }
   }

   private static final class Spark extends Chip {
      private static final FragmentPhysics SPARK_PHYSICS = new FragmentPhysics(7800, 0.25, 0.4);
      private final int coolingTicks;
      private final FireSource fire;
      private double previousX, previousY, previousZ;
      private int drawingLight = -1;

      Spark(ClientLevel level, BlockState state, double x, double y, double z,
            FragmentMotion velocity, FragmentMotion acceleration, FireSource fire, ParticleSettings settings) {
         super(level, state, x, y, z, velocity, acceleration, SPARK_PHYSICS, settings);
         this.fire = fire;
         shape(DebrisKind.SPARK, 0xffffff);
         coolingTicks = tuning.ticks((fire == null ? 24 : 13) + random.nextInt(9));
         previousX = x;
         previousY = y;
         previousZ = z;
         cool();
      }

      @Override public void tick() {
         previousX = xo;
         previousY = yo;
         previousZ = zo;
         super.tick();
         cool();
      }

      private void cool() {
         float heat = SparkCooling.heat(age, coolingTicks);
         float hot = heat * heat;
         if (fire != null) {
            if (age >= coolingTicks) remove();
            setAlpha(Math.min(1, 3 * heat));
            if (fire.soul()) setColor(0.12F + 0.18F * hot, 0.28F + 0.72F * hot, 0.4F + 0.6F * heat);
            else setColor(0.5F + 0.5F * Math.min(1, 2 * heat), 0.05F + 0.35F * hot, 0.05F + 0.045F * hot);
            return;
         }
         // Yellow core, orange, dull red, then a cold chip lit only by the world.
         setColor(0.43F + 0.57F * Math.min(1, 2 * heat), 0.21F + 0.65F * hot, 0.13F + 0.29F * hot * hot);
      }

      @Override public int getLightColor(float partialTick) {
         if (drawingLight >= 0) return drawingLight;
         int packed = super.getLightColor(partialTick);
         float heat = SparkCooling.heat(age - 1 + partialTick, coolingTicks);
         return LightTexture.pack(SparkCooling.light(heat, LightTexture.block(packed)), LightTexture.sky(packed));
      }

      @Override public void render(VertexConsumer vertices, Camera camera, float partialTick) {
         Vec3 view = camera.getPosition();
         float heat = SparkCooling.heat(age - 1 + partialTick, coolingTicks);
         if (heat < 0.08F || view.distanceToSqr(x, y, z) > 16 * 16) {
            super.render(vertices, camera, partialTick);
            return;
         }
         double dx = x - xo, dy = y - yo, dz = z - zo;
         double ax = xo - previousX, ay = yo - previousY, az = zo - previousZ;
         double rx = xo - view.x, ry = yo - view.y, rz = zo - view.z;
         // Subtract the camera in doubles before emitting any vertex at a far coordinate.
         float spacing = SparkCooling.spacing(Math.sqrt(Math.max(dx * dx + dy * dy + dz * dz,
            ax * ax + ay * ay + az * az)));
         TextureAtlasSprite core = sprite;
         float radius = quadSize, opacity = alpha;
         drawingLight = getLightColor(partialTick);
         try {
            if (!onGround && spacing > 0 && age > 0) {
               // Follow the two actual clipped segments, including any bend at a bounce.
               for (int i = 3; i >= 1; i--) {
                  float t = partialTick - i * spacing;
                  if (age == 1 && t < 0) continue;
                  setAlpha(opacity * SparkCooling.afterglow(heat, i));
                  renderRotatedQuad(vertices, camera.rotation(), (float)(rx + (t < 0 ? ax : dx) * t),
                     (float)(ry + (t < 0 ? ay : dy) * t), (float)(rz + (t < 0 ? az : dz) * t), partialTick);
               }
            }
            if (sparkGlow != null) {
               setSprite(sparkGlow);
               quadSize = 3 * radius;
               setAlpha(opacity * heat);
               renderRotatedQuad(vertices, camera.rotation(), (float)(rx + dx * partialTick),
                  (float)(ry + dy * partialTick), (float)(rz + dz * partialTick), partialTick);
            }
            setSprite(core);
            quadSize = radius;
            setAlpha(opacity);
            super.render(vertices, camera, partialTick);
         } finally {
            drawingLight = -1;
            setSprite(core);
            quadSize = radius;
            setAlpha(opacity);
         }
      }
   }

   // Filled alongside the dust colour scan, once per block. Glass and cutouts
   // must sample the visible parts of their sprite, including the last row/column.
   private static final class GritTexels {
      final int[] pixels = new int[16 * 16];
      TextureAtlasSprite sprite;
      int size;

      void reset(TextureAtlasSprite texture) {
         sprite = texture;
         size = 0;
      }
   }

   private static class Chip extends TerrainParticle {
      private final FragmentMotion acceleration;
      final ParticleSettings tuning;
      private final int timeout;
      private final FragmentPhysics physics;
      private double airLoss;
      private double restitution;
      private int gelBounces;
      private DebrisKind kind;
      private int wirePower = -1;
      private float spin;
      private FragmentMotion release;
      private WallStreak wall;
      private HoneyAttachment honey;
      private SurfacePose pose;
      private FragmentLanding landing;
      private boolean reverseU;
      private Direction reboundFace;
      private static final Vec3 BELOW = new Vec3(0, -0.012, 0);
      private static final int CROP_PIXELS = 2;
      private float cropWidth = CROP_PIXELS / 16F;
      private float inset, edge = 1;
      private float cropU, cropV;
      private boolean grit;
      private int landed = -1;
      private double landingY;
      private float wetOffset;

      Chip(ClientLevel level, BlockState state, double x, double y, double z,
           FragmentMotion velocity, FragmentMotion acceleration, FragmentPhysics physics, ParticleSettings settings) {
         super(level, x, y, z, 0, 0, 0, state);
         // Particle's constructor perturbs and normalizes its input. Override that random initial velocity.
         setParticleSpeed(velocity.x(), velocity.y(), velocity.z());
         this.acceleration = acceleration;
         this.physics = physics;
         tuning = settings;
         timeout = tuning.ticks(tuning.physics() ? FragmentFlight.TIMEOUT : 12);
         airLoss = physics.airLoss(null);
         restitution = physics.bounce(null);
         // Keep TerrainParticle's block sprite, tint and render layer. Snap both ends
         // of a small crop to the vanilla grid instead of scaling a larger tile.
         cropU = random.nextInt(17 - CROP_PIXELS) / 16F;
         cropV = random.nextInt(17 - CROP_PIXELS) / 16F;
         quadSize = cropWidth / 2;
         lifetime = airborneLife(null);
         setSize(0.08F, 0.08F);
      }

      private int airborneLife(DebrisKind shape) {
         int fade = tuning.physics() ? FragmentFlight.airborneLife(shape) - FragmentFlight.TIMEOUT : 8;
         return timeout + tuning.ticks(fade);
      }

      private void singleTexel(GritTexels palette) {
         grit = true;
         setSprite(palette.sprite);
         int pixel = palette.pixels[random.nextInt(palette.size)];
         int w = sprite.contents().width(), h = sprite.contents().height();
         cropU = (pixel % w) / (float)w;
         cropV = (pixel / w) / (float)h;
         cropWidth = 1F / w;
         edge = 1F / h;
         // A high-resolution pack still gets one world pixel per grain.
         quadSize = 1 / 32F;
         setSize(1 / 16F, 1 / 16F);
      }

      private void setTint(int rgb) {
         setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
      }

      private int filmColor(WallFilm film) {
         if (film == WallFilm.LAVA) return LavaCooling.filmColor(age);
         if (film == WallFilm.WATER) {
            return (Math.round(rCol * 255) << 16) | (Math.round(gCol * 255) << 8) | Math.round(bCol * 255);
         }
         return film.rgb;
      }

      void delayRelease(FragmentMotion source) {
         // Keep the breaking point's velocity intact. Only defer part of the local spray.
         release = new FragmentMotion((xd - source.x()) * 0.5, (yd - source.y()) * 0.5, (zd - source.z()) * 0.5);
         setParticleSpeed(xd - release.x(), yd - release.y(), zd - release.z());
      }

      private void matchMaterial(TextureAtlasSprite palette, int fallback) {
         // Mean RGB of the original 16x16 textures. Use sampled colours for replacement packs.
         var detail = detailed[kind.ordinal()];
         boolean gel = kind == DebrisKind.GEL_CUBE || kind == DebrisKind.GEL_BIT;
         if (detail != null && fallback == (gel ? 0x6fc05b : 0x966153)) {
            setSprite(detail);
            setColor(1, 1, 1);
            return;
         }
         var mask = neutral[kind.ordinal()];
         if (mask != null) setSprite(mask);
         int w = palette.contents().width(), h = palette.contents().height();
         for (int attempt = 0; attempt < 4; attempt++) {
            int abgr = palette.getPixelRGBA(0, random.nextInt(w), random.nextInt(h));
            if ((abgr >>> 24) >= 64) {
               setTint(Integer.reverseBytes(abgr) >>> 8);
               return;
            }
         }
         setTint(fallback);
      }

      void shape(DebrisKind shape, int rgb) {
         kind = shape;
         lifetime = airborneLife(kind);
         // Snow and powder cauldrons share both masks without changing their physics.
         var mask = kind;
         if (kind.snowflake()) mask = random.nextBoolean() ? DebrisKind.FLAKE : DebrisKind.UTIL_SNOW;
         var sprite = pieces[mask.ordinal()];
         setSprite(sprite != null ? sprite : pieces[kind.ordinal()]);
         restitution = physics.bounce(kind);
         airLoss = physics.airLoss(kind);
         quadSize = kind.halfWidth();
         roll = oRoll = kind.snowflake() ? 0 : random.nextFloat() * 6.2831855F;
         spin = (random.nextBoolean() ? 1 : -1) * kind.spin * (0.7F + random.nextFloat() * 0.6F);
         if (kind.devicePart) {
            setTint(rgb);
            return;
         }
         switch (kind) {
            case DIAMOND, DIAMOND_CHIP, EMERALD, EMERALD_CHIP, GOLD_CURL, GOLD_FLAKE, GOLD_NUGGET, GOLD_GRIT,
               ROSE_POINT, ROSE_CHIP, LEVITITE_TIP, PEARL_TIP, GEL_CUBE, GEL_BIT, HONEY_DROP, HONEY_BEAD -> {
               if (kind == DebrisKind.GEL_CUBE || kind == DebrisKind.GEL_BIT) setAlpha(WallFilm.GEL.coverage(kind));
               // Lightly tint coloured sprites so their highlights stay close to white.
               float tint = 0.16F / 255;
               setColor(0.84F + (rgb >> 16 & 255) * tint, 0.84F + (rgb >> 8 & 255) * tint, 0.84F + (rgb & 255) * tint);
               return;
            }
            case CAKE_CRUMB, CAKE_CHUNK, CAKE_CHERRY, CAKE_CREAM, CAKE_BEAD,
               SHAFT_PIN, WOOD_BLADE, WOOD_SLIVER, BLADE_EDGE, BRASS_TIP, GEAR_TOOTH, BUSHING, STEEL_CHIP,
               RUBBER_STRIP, CORD_END, CORD_FIBRE, CHAIN_LINK, SPRING_COIL, BRASS_SWARF,
               DRILL_FLUTE, DRILL_TIP, ANDESITE_RIVET, SAW_TOOTH, SAW_ARC, FAN_VANE,
               CRUSHER_RIM, GRINDSTONE, WHISK, PRESS_DIE, BRASS_FINGER, HINGE_PIN,
               BRASS_BEZEL, PISTON_COLLAR, RACK_TOOTH, PADDLE, FLYWHEEL_RIM, BEARING_RACE,
               MOTOR_PLATE, DIAL_NEEDLE, WHEEL_FLANGE, BURNER_BAR, PIPE_LIP,
               COPPER_SEAM, VALVE_GATE, IMPELLER, TANK_RIVET, HOSE_END, DRAIN_GRATE,
               SPOUT_TIP, BASIN_LIP, WHISTLE_LIP, CHOCOLATE_DROP, STONE_CHIP, SHALE_CHIP,
               NETHERRACK_CHIP, BLACKSTONE_CHIP, COAL_CHUNK, IRON_NODULE, IRON_GRIT, COPPER_NODULE,
               COPPER_GRIT, ZINC_NODULE, ZINC_GRIT, LAPIS_CHIP, REDSTONE_CHIP, QUARTZ_POINT,
               ANCIENT_PLATE, ANCIENT_CHIP,
               WINCH_RIM, CORRUGATION, CARD_FLAP -> {
               // A model's single particle icon may mix the hub, blade, casing and other materials.
               setColor(1, 1, 1);
               return;
            }
            case WATER_DROP -> {
               setTint(rgb);
               setAlpha(WallFilm.WATER.coverage(kind));
               return;
            }
            case LAVA_DROP, LAVA_BEAD -> {
               setTint(LavaCooling.tint(age));
               return;
            }
            case LEAF_FLOWERING -> {
               // Preserve both petal pink and leaf green instead of averaging them into one brown tint.
               setColor(Math.min(1, (rgb >> 16 & 255) / 99F), Math.min(1, (rgb >> 8 & 255) / 111F),
                  Math.min(1, (rgb & 255) / 60F));
               return;
            }
         }
         int tint = switch (kind) {
            case TWIG -> 0x9d7246;
            case PAPER -> 0xffefcf;
            default -> rgb;
         };
         float light = switch (kind) {
            case SPLINTER -> 0.94F;
            case BARK -> 0.82F;
            case SHARD, SLIVER -> 1.03F;
            case CRYSTAL -> 1.20F;
            case VALVE_ARC, SHAVING, SAIL_CORNER, CANVAS_STRIP, ENVELOPE_PATCH, FRAME_JOINT, COPPER_CURL,
               COPPER_CHIP, ALLOY_CHIP, LIFT_CHIP -> 1.22F;
            case LEAF_CHERRY -> 1.0F;
            case LEAF_MANGROVE, LEAF_DARK_OAK, LEAF_BIRCH -> 1.30F;
            // Compensate for the neutral midtones in the other masks.
            default -> kind.leaf ? 1.17F : 1.08F;
         };
         setColor(Math.min(1, (tint >> 16 & 255) * light / 255),
            Math.min(1, (tint >> 8 & 255) * light / 255), Math.min(1, (tint & 255) * light / 255));
      }

      @Override public Optional<ParticleGroup> getParticleGroup() {
         return FRAGMENTS;
      }

      @Override public float getQuadSize(float partialTick) {
         if (landed < 0) return quadSize * FragmentFlight.scale(age - 1 + partialTick, lifetime, timeout);
         if (honey != null || pose != null && pose.flat()) {
            // A horizontal quad would disappear at the first fraction of a pixel
            // below the floor. Close it down over the same 18 ticks as burial.
            float remaining = Math.clamp((lifetime + 1 - age - partialTick) / FragmentFlight.SINK, 0, 1);
            return quadSize * remaining * remaining * (3 - 2 * remaining);
         }
         return WallFilm.of(kind) == WallFilm.GEL ? quadSize * (1 - FragmentFlight.melt(age - landed + partialTick)) : quadSize;
      }

      @Override public ParticleRenderType getRenderType() {
         return kind == null ? super.getRenderType() : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
      }

      // Cut whole texels out of the artwork; never stretch a 6-pixel fragment onto a 2-pixel quad.
      void crop(int pixels) {
         if (kind == null) {
            if (pixels <= 3) {
               cropWidth = 1 / 16F;
               quadSize = cropWidth / 2;
            }
         } else if (pixels < kind.pixels() && WallFilm.of(kind) == null) {
            int start = (kind.pixels() - pixels) / 2;
            // The centre of a curled thread is a hole.
            if (pixels == 2 && (kind == DebrisKind.FIBRE || kind == DebrisKind.SHAVING)) start = 1;
            inset = (float)start / kind.pixels();
            edge = (float)(start + pixels) / kind.pixels();
            quadSize = pixels / 32F;
         }
      }

      private float lowU() { return kind == null ? sprite.getU(cropU + cropWidth) : sprite.getU(inset); }
      private float highU() { return kind == null ? sprite.getU(cropU) : sprite.getU(edge); }
      @Override protected float getU0() { return reverseU ? highU() : lowU(); }
      @Override protected float getU1() { return reverseU ? lowU() : highU(); }
      @Override protected float getV0() { return kind == null ? sprite.getV(cropV) : sprite.getV(inset); }
      @Override protected float getV1() { return kind == null ? sprite.getV(cropV + (grit ? edge : cropWidth)) : sprite.getV(edge); }

      int glow(float partialTick) {
         return wirePower >= 0 ? RedstonePowder.remaining(wirePower, age) : kind.emittedLight(age);
      }

      @Override
      public int getLightColor(float partialTick) {
         // During burial the centre is inside the block but the exposed edge is still in daylight.
         BlockPos pos = honey != null ? honey.lightPos() : BlockPos.containing(x, landed < 0 ? y : landingY + 0.001, z);
         int packed = level.hasChunkAt(pos) ? LevelRenderer.getLightColor(level, pos) : 0;
         if (kind == DebrisKind.LAVA_DROP || kind == DebrisKind.LAVA_BEAD) {
            return LightTexture.pack(Math.max(LavaCooling.light(age), LightTexture.block(packed)), LightTexture.sky(packed));
         }
         if (kind != null && kind.devicePart) {
            int glow = glow(partialTick);
            if (glow > LightTexture.block(packed)) return LightTexture.pack(glow, LightTexture.sky(packed));
         }
         return packed;
      }

      @Override
      public AABB getRenderBoundingBox(float partialTick) {
         AABB box = super.getRenderBoundingBox(partialTick);
         if (pose != null || landed >= 0 && WallFilm.of(kind) != null) return box.inflate(0.30);
         return wall == null ? box : box.expandTowards(0, Math.max(0, wall.top - y), 0);
      }

      @Override
      public void render(VertexConsumer out, Camera camera, float partialTick) {
         if (landing != null) {
            renderLanding(out, camera, partialTick);
            return;
         }
         if (pose != null) {
            Vec3 view = camera.getPosition();
            double lift = getQuadSize(partialTick) * pose.rise();
            double px = x, py = landingY + wetOffset, pz = z;
            if (honey != null) {
               // As a stuck chip shrinks, keep its lowest edge against the shell.
               px = honey.point().x + honey.face().getStepX() * lift;
               py = honey.point().y + honey.face().getStepY() * lift;
               pz = honey.point().z + honey.face().getStepZ() * lift;
            } else if (reboundFace != null) {
               // A non-sticky wall only redirects the particle during contact.
               double offset = lift + wetOffset - getBoundingBox().getXsize() * 0.5;
               px += reboundFace.getStepX() * offset;
               pz += reboundFace.getStepZ() * offset;
               py = y + getBoundingBox().getYsize() * 0.5;
            } else if (!pose.flat()) {
               py = yo + (y - yo) * partialTick + lift + wetOffset;
            }
            float rx = (float)(px - view.x), ry = (float)(py - view.y), rz = (float)(pz - view.z);
            reverseU = pose.fromBehind(rx, ry, rz);
            renderRotatedQuad(out, reverseU ? pose.back() : pose.facing(), rx, ry, rz, partialTick);
            reverseU = false;
            return;
         }
         WallFilm wet = landed < 0 ? null : WallFilm.of(kind);
         if (wet != null) {
            Vec3 view = camera.getPosition();
            float fade = Math.clamp((lifetime + 1 - age - partialTick) / FragmentFlight.SINK, 0, 1);
            boolean small = kind == DebrisKind.WATER_DROP || kind == DebrisKind.HONEY_BEAD
               || kind == DebrisKind.LAVA_BEAD || kind == DebrisKind.CAKE_BEAD || kind == DebrisKind.GEL_BIT;
            float elapsed = age - landed + partialTick;
            if (wet == WallFilm.GEL) {
               float melt = FragmentFlight.melt(elapsed);
               if (melt < 1) super.render(out, camera, partialTick);
               fade *= melt;
               elapsed = melt * 4;
            }
            GroundDrop.render(out, pieces[DebrisKind.SPARK.ordinal()], (float)(x - view.x()),
               (float)(landingY - view.y() + wetOffset), (float)(z - view.z()), elapsed,
               filmColor(wet), fade * wet.coverage(kind), getLightColor(partialTick), small);
            return;
         }
         if (wall == null) {
            if (tuning.physics() && FragmentLanding.applies(kind)) {
               var q = new Quaternionf(camera.rotation()).rotateZ(oRoll + (roll - oRoll) * partialTick);
               double lift = getQuadSize(partialTick) * FragmentLanding.floorHeight(q, kind != null && kind.openLink());
               var eye = camera.getPosition();
               renderRotatedQuad(out, q, (float)(xo + (x - xo) * partialTick - eye.x),
                  (float)(yo + (y - yo) * partialTick + lift - eye.y),
                  (float)(zo + (z - zo) * partialTick - eye.z), partialTick);
               return;
            }
            super.render(out, camera, partialTick);
            return;
         }
         Vec3 view = camera.getPosition();
         // The collision box is 0.08 blocks wide. Draw just outside the struck face.
         float rx = (float)(x - view.x() - wall.nx * (0.037 - wall.offset));
         float rz = (float)(z - view.z() - wall.nz * (0.037 - wall.offset));
         double head = yo + (y - yo) * partialTick;
         float ry = (float)(head - view.y());
         if (kind != DebrisKind.LAVA_CRUST) {
            wall.render(out, pieces[DebrisKind.SPARK.ordinal()], rx, ry, rz, (float)(wall.top - head),
               age - wall.start + partialTick, getLightColor(partialTick), filmColor(wall.film), kind);
         }
         renderRotatedQuad(out, wall.facing, rx + wall.nx * 0.00035F, ry, rz + wall.nz * 0.00035F, partialTick);
      }

      private void shedCrust() {
         // Push away from the face. Gravity and ordinary solid clipping take over this same tick.
         xd = wall.nx * 0.035;
         zd = wall.nz * 0.035;
         yd = 0;
         spin = random.nextBoolean() ? kind.spin : -kind.spin;
         wall = null;
      }

      private boolean slide() {
         if (kind == DebrisKind.LAVA_CRUST) {
            int elapsed = age - wall.solidified;
            if (elapsed >= LavaCooling.WALL_LIFE) {
               remove();
            } else if (wall.supported(Entity.collideBoundingBox(null, wall.step(age, 0), getBoundingBox(), level, List.of()))) {
               setAlpha(LavaCooling.opacity(elapsed));
            } else {
               shedCrust();
               return false;
            }
            return true;
         }
         Vec3 probe = wall.step(age, -acceleration.y());
         if (age - wall.start < wall.film.duration()) {
            Vec3 slide = Entity.collideBoundingBox(null, probe, getBoundingBox(), level, List.of());
            if (wall.supported(slide)) {
               if (wall.film == WallFilm.LAVA && age >= LavaCooling.SOLID) {
                  // Convert in place, without adding a second particle or re-rolling the choice each tick.
                  kind = DebrisKind.LAVA_CRUST;
                  restitution = kind.bounce;
                  airLoss = 1;
                  TextureAtlasSprite crust = pieces[kind.ordinal()];
                  if (crust != null) {
                     setSprite(crust);
                     setColor(1, 1, 1);
                  }
                  if (random.nextBoolean()) {
                     shedCrust();
                     return false;
                  }
                  wall.solidified = age;
                  return true;
               }
               setBoundingBox(getBoundingBox().move(0, slide.y, 0));
               setLocationFromBoundingbox();
               return true;
            }
         }
         // Resume normal flight if the face ends, is removed, or the bead lets go.
         xd = wall.nx * 0.008;
         zd = wall.nz * 0.008;
         yd = probe.y;
         wall = null;
         return false;
      }

      @Override
      public void tick() {
         xo = x;
         yo = y;
         zo = z;
         if (age++ >= lifetime) {
            remove();
            return;
         }
         if (kind == DebrisKind.LAVA_DROP || kind == DebrisKind.LAVA_BEAD) setTint(LavaCooling.tint(age));
         oRoll = roll;
         if (!tuning.physics()) {
            // Simple drift still clips at the first solid wall. No surface response or material simulation.
            var before = getBoundingBox();
            var step = Entity.collideBoundingBox(null, new Vec3(xd, yd, zd), before, level, List.of());
            setBoundingBox(before.move(step));
            setLocationFromBoundingbox();
            xd = step.x == xd ? xd * 0.86 : 0;
            yd = step.y == yd ? yd * 0.86 : 0;
            zd = step.z == zd ? zd * 0.86 : 0;
            roll += spin;
            return;
         }
         if (wall != null && slide()) return;
         if (landing != null && age - landed > FragmentLanding.TICKS) landing = null;
         if (reboundFace != null) {
            reboundFace = null;
            pose = null;
         }
         if (honey != null) {
            if (level.hasChunkAt(honey.anchor()) && level.getBlockState(honey.anchor()).is(Blocks.HONEY_BLOCK)) return;
            // If the surface disappears during shrink, resume at the last visible size.
            quadSize = getQuadSize(0);
            honey = null;
            landing = null;
            pose = null;
            landed = -1;
            onGround = false;
            lifetime = airborneLife(kind);
         }
         if (landed >= 0) {
            // Check support at the original contact even while the graphic is sinking.
            int elapsed = age - landed;
            if (elapsed % 4 == 1 && age < timeout
               && Entity.collideBoundingBox(null, BELOW, getBoundingBox().move(0, landingY - y, 0), level, List.of()).y == BELOW.y) {
               landed = -1;
               landing = null;
               pose = null;
               onGround = false;
               lifetime = airborneLife(kind);
            } else {
               int sinking = age - (lifetime - FragmentFlight.SINK);
               if (sinking > 0 && pose != null && !pose.flat()) {
                  float clearance = 2 * quadSize * pose.rise() + wetOffset;
                  setPos(x, landingY - FragmentFlight.depth(sinking, clearance / 1.5F), z);
               }
               return;
            }
         }
         // Light floating debris (snowflakes, leaves, petals, paper, fabric, fluff, cardboard) falls gently.
         double weight = kind != null && kind.snowflake() ? 0.38
            : kind != null && kind.leaf ? 0.40
            : kind != null && kind.floats() ? 0.46 + kind.weight * 0.45
            : kind != null && (kind.weight == 0 || kind == DebrisKind.SPARK
            || WallFilm.of(kind) != null) ? kind.weight : 1;
         double dx = xd + acceleration.x() * weight;
         double dy = yd + acceleration.y() * weight;
         double dz = zd + acceleration.z() * weight;
         if (release != null) {
            double fraction = FragmentFlight.release(age);
            dx += release.x() * fraction;
            dy += release.y() * fraction;
            dz += release.z() * fraction;
            if (age >= 4) release = null;
         }
         if (kind != null) {
            roll += spin;
            if (kind.floats() && !onGround) {
               double sway = Math.sin(age * 0.38 + roll) * (0.023 - kind.weight * 0.05);
               dx += sway;
               dz += Math.cos(age * 0.31 + roll) * (0.017 - kind.weight * 0.035);
               roll += (float)(sway * 6);
            }
         }
         // Reuse vanilla world clipping without Particle.move's permanent stop or a second Sable motion kick.
         AABB before = getBoundingBox();
         Vec3 step = Entity.collideBoundingBox(null, new Vec3(dx, dy, dz), before, level, List.of());
         onGround = dy < 0 && step.y != dy;
         boolean hit = dx != step.x || dy != step.y || dz != step.z;
         if (hit) release = null;
         double speedSquared = dx * dx + dy * dy + dz * dz;
         double shapeDrag = grit ? ImpactPowder.gritDrag(speedSquared) : FragmentFlight.drag(kind, speedSquared, roll);
         double lossScale = kind != null && kind.floats() ? Math.min(airLoss, 1.05) : Math.min(airLoss, 2.2);
         double air = Math.max(kind != null && kind.floats() ? 0.895 : 0.78, 1 - (1 - shapeDrag) * lossScale);
         spin *= onGround ? 0.5F : 0.99F;
         if (hit && WallFilm.of(kind) == null) {
            collideSolid(before, step, dx, dy, dz, air, weight);
            return;
         }
         setBoundingBox(before.move(step));
         setLocationFromBoundingbox();
         if (!hit) {
            xd = dx * air;
            yd = dy * air;
            zd = dz * air;
            return;
         }
         // Liquids and gel keep their own runoff, bounce and melt sequence.
         if (!onGround && (dx != step.x || dz != step.z) && age < timeout) {
            WallFilm film = WallFilm.of(kind);
            if (film != null) {
               int nx = dx == step.x ? 0 : dx > 0 ? -1 : 1;
               int nz = nx != 0 ? 0 : dz > 0 ? -1 : 1;
               wall = new WallStreak(film, age, y, nx, nz);
               xd = yd = zd = 0;
               roll = oRoll = spin = 0;
               yo = y;
               return;
            }
         }
         double drag = air / 0.98;
         double tangent = physics.tangential();
         double verticalBounce = restitution;
         if (onGround && WallFilm.of(kind) == WallFilm.GEL) {
            verticalBounce = FragmentFlight.gelBounce(gelBounces++);
            if (-dy * verticalBounce <= Math.max(0, -acceleration.y() * weight) * 1.5) verticalBounce = 0;
         }
         xd = FragmentMotion.rebound(dx, step.x, restitution) * (dy != step.y || dz != step.z ? tangent : drag);
         yd = FragmentMotion.rebound(dy, step.y, verticalBounce) * (dx != step.x || dz != step.z ? tangent : drag);
         zd = FragmentMotion.rebound(dz, step.z, restitution) * (dy != step.y || dx != step.x ? tangent : drag);
         if (onGround && yd == 0 && age <= timeout) {
            wetOffset = GroundDrop.plane();
            settle();
         }
      }

      private void renderLanding(VertexConsumer out, Camera camera, float partialTick) {
         // Include the last movement tick, just like SingleQuadParticle. In particular,
         // neither the last fractional spin nor a fast lateral step may be discarded.
         float elapsed = age - landed - 1 + partialTick;
         var rotation = landing.frame;
         if (elapsed < 0) {
            rotation.set(camera.rotation()).rotateZ(oRoll + (roll - oRoll) * partialTick);
         } else landing.advance(elapsed);
         double px = xo + (x - xo) * partialTick;
         double py = yo + (y - yo) * partialTick;
         double pz = zo + (z - zo) * partialTick;
         // The box position is already the foot of the fragment. Only ease the tiny
         // separation between layers, never the distance from the centre to the edge.
         float t = Math.clamp(elapsed + 1, 0, 1);
         float blend = t * t * (3 - 2 * t);
         double lift = getQuadSize(partialTick) * landing.height(rotation);
         if (honey == null) {
            py += lift + blend * wetOffset;
         } else {
            var point = honey.point();
            var face = honey.face();
            py += (1 - blend) * getQuadSize(partialTick) * FragmentLanding.floorHeight(rotation, kind != null && kind.openLink());
            px += blend * (point.x - x);
            py += blend * (point.y - y);
            pz += blend * (point.z - z);
            double distance = (px - point.x) * face.getStepX() + (py - point.y) * face.getStepY() + (pz - point.z) * face.getStepZ();
            double push = Math.max(0, lift - distance);
            px += face.getStepX() * push;
            py += face.getStepY() * push;
            pz += face.getStepZ() * push;
         }
         Vec3 view = camera.getPosition();
         float rx = (float)(px - view.x), ry = (float)(py - view.y), rz = (float)(pz - view.z);
         reverseU = landing.fromBehind(rx, ry, rz);
         if (reverseU) rotation.set(-rotation.z, rotation.w, rotation.x, -rotation.y);
         renderRotatedQuad(out, rotation, rx, ry, rz, partialTick);
         reverseU = false;
      }

      private SurfacePose samplePose(Direction face) {
         if (FragmentLanding.applies(kind)) {
            landing = new FragmentLanding(Minecraft.getInstance().gameRenderer.getMainCamera().rotation(),
               roll, spin, face.getStepX(), face.getStepY(), face.getStepZ(),
               random.nextInt(3), random.nextFloat(), kind != null && kind.openLink());
            return landing.rest;
         }
         return SurfacePose.sample(face.getStepX(), face.getStepY(), face.getStepZ(),
            random.nextInt(3), random.nextFloat(), random.nextFloat());
      }

      private void settle() {
         if (honey == null && WallFilm.of(kind) == null) {
            pose = samplePose(Direction.UP);
            wetOffset = GroundDrop.plane();
            if (landing == null) yo = y;
         }
         landed = age;
         landingY = y;
         // Start the full wait at rest, not at the first bounce or at emission.
         int rest = tuning.groundRestTicks();
         if (WallFilm.of(kind) != null) {
            int film = kind.rest;
            if (kind == DebrisKind.LAVA_DROP || kind == DebrisKind.LAVA_BEAD) {
               film = Math.max(film, LavaCooling.SOLID - age);
            }
            rest = tuning.ticks(film + random.nextInt(10));
         }
         lifetime = age + rest + FragmentFlight.SINK;
         xd = yd = zd = 0;
      }

      private boolean stick(FragmentContact contact, AABB box, Direction face) {
         if (!contact.surface().adheres() || age > timeout) return false;
         pose = samplePose(face);
         honey = HoneyAttachment.on(contact.anchor(), face, box.getCenter());
         setBoundingBox(box);
         setLocationFromBoundingbox();
         spin = 0;
         settle();
         return true;
      }

      private void collideSolid(AABB before, Vec3 step, double dx, double dy, double dz, double air, double weight) {
         // Reconstruct vanilla's clipped faces in order. The Y contact can be on a different
         // material from the one underneath the final position after a fast horizontal move.
         FragmentSurface sx = null, sy = null, sz = null;
         if (dy != step.y) {
            AABB floor = before.move(0, step.y, 0);
            var hit = FragmentContact.at(level, floor, Axis.Y, dy);
            if (stick(hit, floor, dy < 0 ? Direction.UP : Direction.DOWN)) return;
            sy = hit.surface();
         }
         boolean zFirst = Math.abs(dx) < Math.abs(dz);
         if (dx != step.x) {
            AABB side = before.move(step.x, step.y, zFirst ? step.z : 0);
            var hit = FragmentContact.at(level, side, Axis.X, dx);
            if (stick(hit, side, dx < 0 ? Direction.EAST : Direction.WEST)) return;
            sx = hit.surface();
         }
         if (dz != step.z) {
            AABB side = before.move(zFirst ? 0 : step.x, step.y, step.z);
            var hit = FragmentContact.at(level, side, Axis.Z, dz);
            if (stick(hit, side, dz < 0 ? Direction.SOUTH : Direction.NORTH)) return;
            sz = hit.surface();
         }
         setBoundingBox(before.move(step));
         setLocationFromBoundingbox();
         // The rebound cutoff must use the same one-tick acceleration that produced the incoming speed.
         xd = response(dx, acceleration.x() * weight, air, sx, sy, sz);
         yd = response(dy, acceleration.y() * weight, air, sy, sx, sz);
         zd = response(dz, acceleration.z() * weight, air, sz, sx, sy);
         // Continue vanilla clipping every tick while gliding, so a change of floor,
         // a ledge or a wall takes effect without a second motion simulation.
         if (onGround && yd == 0 && age <= timeout && !sy.glides(xd, zd)) {
            // Losing the normal component does not cancel tangential motion. Keep air drag
            // during the short skid, including for a source with zero surface friction.
            xd *= air;
            zd *= air;
            if (!sy.skids(xd, zd)) settle();
         } else if (!onGround && (sx != null || sz != null)) {
            // A hard wall redirects translation, but one tick of contact is not a landing.
            if (FragmentLanding.applies(kind)) {
               spin *= 0.68F;
               return;
            }
            reboundFace = sx != null && (sz == null || Math.abs(dx) >= Math.abs(dz))
               ? (dx > 0 ? Direction.WEST : Direction.EAST)
               : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
            pose = samplePose(reboundFace);
            wetOffset = GroundDrop.plane();
         }
      }

      private double response(double speed, double gravity, double air, FragmentSurface normal,
                              FragmentSurface first, FragmentSurface second) {
         if (normal != null) {
            double rebound = normal.rebound(Math.abs(speed), restitution, Math.abs(gravity));
            speed = -Math.copySign(rebound, speed);
         }
         if (first == null && second == null) return speed * air;
         double grip = physics.friction();
         double retained = first == null ? 1 : first.retention(grip);
         if (second != null) retained = Math.min(retained, second.retention(grip));
         return speed * retained;
      }

      TextureAtlasSprite dustSprite() {
         return sprite;
      }
   }

   /** Window borders carry the frame colour. Avoid averaging it with the clear centre. */
   private static int frameColor(TextureAtlasSprite sprite) {
      int w = sprite.contents().width(), h = sprite.contents().height();
      int r = 0, g = 0, b = 0, n = 0;
      for (int edge = 0; edge < 4; edge++) {
         int length = edge < 2 ? w : h;
         int samples = Math.min(16, length);
         for (int i = 0; i < samples; i++) {
            int offset = (2 * i + 1) * length / (2 * samples);
            int x = edge < 2 ? offset : edge == 2 ? 0 : w - 1;
            int y = edge < 2 ? edge * (h - 1) : offset;
            int pixel = sprite.getPixelRGBA(0, x, y);
            if ((pixel >>> 24) < 64) continue;
            r += pixel & 255;
            g += pixel >> 8 & 255;
            b += pixel >> 16 & 255;
            n++;
         }
      }
      return n == 0 ? sampleColor(sprite, 16) : (r / n << 16) | (g / n << 8) | (b / n);
   }

   /** A bounded grid samples the current pack. Thin, cut-out leaves need finer sampling than solid blocks. */
   private static int sampleColor(TextureAtlasSprite texture, int grid) {
      int rgb = sampleColor(texture, grid, false);
      return rgb == -1 ? 0x999999 : rgb;
   }

   private static int sampleColor(TextureAtlasSprite texture, int grid, boolean translucent) {
      return sampleColor(texture, grid, translucent, null);
   }

   private static int sampleColor(TextureAtlasSprite texture, int grid, boolean translucent, GritTexels grit) {
      int w = texture.contents().width(), h = texture.contents().height();
      int r = 0, g = 0, b = 0, n = 0;
      int steps = 2 * Math.min(grid, Math.min(w, h));
      for (int i = 1; i < steps; i += 2) {
         for (int j = 1; j < steps; j += 2) {
            int x = i * w / steps, y = j * h / steps;
            int abgr = texture.getPixelRGBA(0, x, y);
            int alpha = abgr >>> 24;
            if (grit != null && alpha >= 26) grit.pixels[grit.size++] = y * w + x;
            int weight = translucent ? alpha : alpha < 64 ? 0 : 1;
            r += (abgr & 255) * weight;
            g += (abgr >> 8 & 255) * weight;
            b += (abgr >> 16 & 255) * weight;
            n += weight;
         }
      }
      return n == 0 ? -1 : (r / n << 16) | (g / n << 8) | (b / n);
   }
}
