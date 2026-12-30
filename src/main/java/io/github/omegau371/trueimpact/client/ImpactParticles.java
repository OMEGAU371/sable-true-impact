package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleGroup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

/** Consumes visible world-space contacts on the client thread only. Never spawns entities. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class ImpactParticles {
   private static TextureAtlasSprite sparkGlow;
   private static final TextureAtlasSprite[] pieces = new TextureAtlasSprite[DebrisKind.values().length];

   @SubscribeEvent
   static void reloadPieces(TextureAtlasStitchedEvent event) {
      TextureAtlas atlas = event.getAtlas();
      if (!TextureAtlas.LOCATION_PARTICLES.equals(atlas.location())) return;
      var glow = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("true_impact", "impact/spark_glow"));
      sparkGlow = glow.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : glow;
      for (var kind : DebrisKind.values()) {
         var sprite = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("true_impact", kind.texture));
         pieces[kind.ordinal()] = sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : sprite;
      }
   }

   private static WeakReference<ClientLevel> owner = new WeakReference<>(null);
   private static ImpactParticleBudget budget = new ImpactParticleBudget();
   private static long bursts, chips, dust, sparks, skipped;
   private static FragmentMotion lastChip = FragmentMotion.STILL;

   // Instance fields live only for one synchronous packet, including the sprite reference.
   private final Minecraft mc;
   private final ClientLevel level;
   private final Vec3 camera;
   private final int limit;
   private final ThreadLocalRandom random = ThreadLocalRandom.current();
   private FragmentMotion acceleration;
   private TextureAtlasSprite lastSprite;
   private int lastColor;
   private TextureAtlasSprite lastLeaves;
   private int leafColor;
   private int rockSlots, souls;
   private TextureAtlasSprite lastGlass;
   private int glassColor;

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
      // Leave a visible patch of the ground even when a breaking metal plate arrives first.
      int first = -1;
      for (int i = 0; i < events.size(); i++) {
         var b = events.get(i);
         if (b.valid() && b.terrainBreak()) {
            first = i;
            batch.spawn(b, events);
            break;
         }
      }
      for (int i = 0; i < events.size(); i++) {
         var b = events.get(i);
         if (i != first && b.valid()) batch.spawn(b, events);
      }
   }

   private static ImpactParticles beginBatch() {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level == null) return null;
      if (owner.get() != level) {
         owner = new WeakReference<>(level);
         budget = new ImpactParticleBudget();
         bursts = chips = dust = sparks = skipped = 0;
         lastChip = FragmentMotion.STILL;
      }
      return new ImpactParticles(mc, level);
   }

   private void spawn(ImpactBurst b, List<ImpactBurst> events) {
      BlockState state = b.state();
      if (state.is(Blocks.MOVING_PISTON) || !state.shouldSpawnTerrainParticles()) {
         skipped++;
         return;
      }
      boolean broken = (b.flags() & ImpactBurst.BREAK) != 0;
      boolean scrape = !broken && (b.flags() & ImpactBurst.SCRAPE) != 0;
      boolean moving = (b.flags() & ImpactBurst.MOVING) != 0;
      double distance = camera.distanceToSqr(b.x(), b.y(), b.z());
      double power = Math.min(1.0, Math.sqrt(b.energy() / 1800.0));
      int requested = scrape ? 2 : (broken ? 6 : 2) + (int)(power * 6);
      double scale = ImpactCloud.scale(b, events);
      // Spread a broad impact across the contact patch instead of spending everything on four cells.
      if (scale > 0.25) requested = Math.min(Math.max(4, limit / events.size()), requested);
      int count = budget.take(level.getGameTime(), System.nanoTime(), limit, mc.getFps(),
         distance, requested, broken || b.energy() >= 500, scrape);
      if (count == 0) {
         skipped++;
         return;
      }

      ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
      MaterialClass material = MaterialThresholdProfile.classify(id.toString());
      boolean metal = material == MaterialClass.METAL || state.is(Blocks.NETHERITE_BLOCK);
      var family = DebrisKind.Family.identify(id.getNamespace(), id.getPath());
      if (family == DebrisKind.Family.DEFAULT) {
         if (metal) family = DebrisKind.Family.METAL;
         else if (material == MaterialClass.WOOD) family = DebrisKind.Family.BOARD;
      }
      // Gold and some gems share the metal damage threshold but do not emit hot sparks.
      boolean spark = family == DebrisKind.Family.METAL && (scrape || (b.flags() & ImpactBurst.SHEAR) != 0 || broken || power > 0.5);
      var source = FragmentMotion.inherit(moving, b.vx(), b.vy(), b.vz());
      var normal = new FragmentMotion(b.nx(), b.ny(), b.nz()).unitOrUp();
      var basis = new FragmentMotion.Spray(normal);
      DustProfile profile = metal ? null : ImpactDust.profile(state);
      if (profile == null && broken && family.shedsRockDust(material == MaterialClass.STONE, id.getPath())) {
         profile = DustProfile.ROCK;
      }
      DustProfile.Size size = profile == null ? null : profile.size(b.energy(), scale);
      FragmentMotion face = FragmentMotion.STILL;
      if (profile != null) {
         // Terrain feedback uses the block centre. Moving and scrape contacts are already in world space.
         if (!moving && !scrape) {
            face = DustProfile.toSurface(b.x(), b.y(), b.z(), normal);
            if (face.y() == 0.5 && (state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH))) {
               face = face.scaled(0.875);
            }
         }
         if (!state.getFluidState().isEmpty() || submerged(b.x(), b.y(), b.z())
            || (face != FragmentMotion.STILL && submerged(b.x() + face.x(), b.y() + face.y(), b.z() + face.z()))) {
            profile = null;
         } else if (!ImpactDust.ready(profile, size)) profile = null;
      }
      spark &= pieces[DebrisKind.SPARK.ordinal()] != null;
      int effects = spark ? Math.max(1, count / 3) : profile != null ? profile.amount(count, scale, rockSlots) : 0;
      if (profile == DustProfile.ROCK) rockSlots += count;
      if (acceleration == null) acceleration = gravity(level);
      double spray = (scrape ? 0.045 : 0.08 + 0.19 * power) * switch (material) {
         case BRITTLE -> 1.25;
         case SOFT_SOIL -> 0.75;
         default -> 1.0;
      };

      // A reduced budget can leave just one dust sprite and no chip to sample.
      int color = profile != null && count == effects
         ? dustColor(mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(state)) : 0;
      for (int i = 0; i < count; i++) {
         // The first dust frame lies on the tangent plane. Only chips get an outward offset.
         boolean plume = profile != null && i >= count - effects;
         FragmentMotion offset = basis.sample(FragmentMotion.STILL, 0.14, plume ? 0 : 0.14, random);
         double x = b.x() + offset.x(), y = b.y() + offset.y(), z = b.z() + offset.z();
         if (i < count - effects) {
            FragmentMotion velocity = basis.sample(source, spray, random);
            if (material == MaterialClass.WOOD && !moving && state.hasProperty(BlockStateProperties.AXIS)) {
               // A terrain log has a known world grain. Do not interpret a rotating plot's local axis as world space.
               double split = random.nextDouble(-spray, spray);
               var axis = state.getValue(BlockStateProperties.AXIS);
               velocity = new FragmentMotion(velocity.x() + axis.choose(split, 0, 0),
                  velocity.y() + axis.choose(0, split, 0), velocity.z() + axis.choose(0, 0, split));
            }
            Chip chip = new Chip(level, state, x, y, z, velocity, acceleration, material);
            // Sample the block before changing the UVs to a fragment silhouette.
            if (i == 0 && (family != DebrisKind.Family.DEFAULT || profile != null)) {
               if (family == DebrisKind.Family.FOLIAGE) {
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
               } else if (family == DebrisKind.Family.ENVELOPE_SHAFT) {
                  // Every encased shaft advertises white fabric. Sample the matching envelope from the active pack.
                  String path = id.getPath();
                  var coverId = id.withPath(path.substring(0, path.length() - "_encased_shaft".length()));
                  var cover = BuiltInRegistries.BLOCK.getOptional(coverId).orElse(null);
                  color = dustColor(cover == null ? chip.dustSprite()
                     : mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(cover.defaultBlockState()));
               } else color = dustColor(chip.dustSprite());
            }
            DebrisKind kind = family.piece(id.getPath(), i);
            if (kind == DebrisKind.SOUL) {
               if (!broken || souls >= 2) kind = null;
               else souls++;
            }
            if (kind != null && pieces[kind.ordinal()] != null) chip.shape(kind, color);
            mc.particleEngine.add(chip);
            lastChip = velocity;
            chips++;
         } else if (profile != null) {
            boolean high = profile != DustProfile.ROCK && (i & 1) == 0;
            var velocity = profile.launch(basis, source, spray, scale, high, random);
            mc.particleEngine.add(new ImpactDust(level, profile, x + face.x(), y + face.y(), z + face.z(),
               color, velocity, acceleration, size, moving ? null : normal));
            dust++;
         } else if (spark) {
            var velocity = basis.sample(source, spray * 1.4, random);
            mc.particleEngine.add(new Spark(level, state, x, y, z, velocity, acceleration));
            sparks++;
         }
      }
      bursts++;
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

   private static final class Spark extends Chip {
      private final int coolingTicks;
      private double previousX, previousY, previousZ;
      private int drawingLight = -1;

      Spark(ClientLevel level, BlockState state, double x, double y, double z,
            FragmentMotion velocity, FragmentMotion acceleration) {
         super(level, state, x, y, z, velocity, acceleration, MaterialClass.METAL);
         shape(DebrisKind.SPARK, 0xffffff);
         coolingTicks = 24 + random.nextInt(9);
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

   private static class Chip extends TerrainParticle {
      private final FragmentMotion acceleration;
      private double restitution;
      private DebrisKind kind;
      private float spin;
      // Bound new emissions during long falls. Minecraft releases each slot when the particle dies.
      private static final Optional<ParticleGroup> FRAGMENTS = Optional.of(new ParticleGroup(2048));
      private static final Vec3 BELOW = new Vec3(0, -0.012, 0);
      private static final int CROP_PIXELS = 2;
      private static final float CROP_WIDTH = CROP_PIXELS / 16F;
      private final float cropU, cropV;
      private int landed = -1;
      private double landingY;

      Chip(ClientLevel level, BlockState state, double x, double y, double z,
           FragmentMotion velocity, FragmentMotion acceleration, MaterialClass material) {
         super(level, x, y, z, 0, 0, 0, state);
         // Particle's constructor perturbs and normalizes its input. Override that random initial velocity.
         setParticleSpeed(velocity.x(), velocity.y(), velocity.z());
         this.acceleration = acceleration;
         restitution = switch (material) {
            case SOFT_SOIL -> 0.06;
            case WOOD -> 0.28;
            case METAL -> 0.42;
            default -> 0.20;
         };
         // Keep TerrainParticle's block sprite, tint and render layer. Snap both ends
         // of a small crop to the vanilla grid instead of scaling a larger tile.
         cropU = random.nextInt(17 - CROP_PIXELS) / 16F;
         cropV = random.nextInt(17 - CROP_PIXELS) / 16F;
         quadSize = CROP_WIDTH / 2;
         lifetime = FragmentFlight.MAX_AGE;
         setSize(0.08F, 0.08F);
      }

      void shape(DebrisKind shape, int rgb) {
         kind = shape;
         setSprite(pieces[kind.ordinal()]);
         restitution = kind.bounce;
         quadSize = kind.halfWidth();
         roll = oRoll = kind == DebrisKind.SOUL ? 0 : random.nextFloat() * 6.2831855F;
         spin = (random.nextBoolean() ? 1 : -1) * kind.spin * (0.7F + random.nextFloat() * 0.6F);
         switch (kind) {
            case DIAMOND, DIAMOND_CHIP, EMERALD, EMERALD_CHIP, GOLD_CURL, GOLD_FLAKE, GOLD_NUGGET, GOLD_GRIT -> {
               // Lightly tint coloured sprites so their highlights stay close to white.
               float tint = 0.16F / 255;
               setColor(0.84F + (rgb >> 16 & 255) * tint, 0.84F + (rgb >> 8 & 255) * tint, 0.84F + (rgb & 255) * tint);
               return;
            }
            case SHAFT_PIN -> {
               // The pin has its own steel palette, independent of the fabric dye.
               setColor(1, 1, 1);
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
            case SOUL -> 0xffffff;
            default -> rgb;
         };
         float light = switch (kind) {
            case SPLINTER -> 1.28F;
            case BARK -> 0.82F;
            case SOUL -> 1.0F;
            case SHARD, SLIVER -> 1.03F;
            case CRYSTAL -> 1.20F;
            case SHAVING, SAIL_CORNER, CANVAS_STRIP, ENVELOPE_PATCH -> 1.22F;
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
         return landed >= 0 ? quadSize : quadSize * FragmentFlight.scale(age - 1 + partialTick);
      }

      @Override public ParticleRenderType getRenderType() {
         return kind == null ? super.getRenderType() : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
      }

      // TerrainParticle normally draws a random crop of the block. Detailed sprites need their full UV range.
      @Override protected float getU0() { return kind == null ? sprite.getU(cropU + CROP_WIDTH) : sprite.getU0(); }
      @Override protected float getU1() { return kind == null ? sprite.getU(cropU) : sprite.getU1(); }
      @Override protected float getV0() { return kind == null ? sprite.getV(cropV) : sprite.getV0(); }
      @Override protected float getV1() { return kind == null ? sprite.getV(cropV + CROP_WIDTH) : sprite.getV1(); }

      @Override
      public int getLightColor(float partialTick) {
         // During burial the centre is inside the block but the exposed edge is still in daylight.
         BlockPos pos = BlockPos.containing(x, landed < 0 ? y : landingY + 0.001, z);
         int packed = level.hasChunkAt(pos) ? LevelRenderer.getLightColor(level, pos) : 0;
         if (kind != DebrisKind.SOUL) return packed;
         return LightTexture.pack(Math.max(9, LightTexture.block(packed)), LightTexture.sky(packed));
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
         oRoll = roll;
         if (landed >= 0) {
            // Check support at the original contact even while the graphic is sinking.
            int elapsed = age - landed;
            if (elapsed % 4 == 1 && age < FragmentFlight.TIMEOUT
               && Entity.collideBoundingBox(null, BELOW, getBoundingBox().move(0, landingY - y, 0), level, List.of()).y == BELOW.y) {
               landed = -1;
               onGround = false;
               lifetime = FragmentFlight.MAX_AGE;
            } else {
               int sinking = age - (lifetime - FragmentFlight.SINK);
               if (sinking > 0) setPos(x, landingY - FragmentFlight.depth(sinking, quadSize), z);
               return;
            }
         }
         double weight = kind == null ? 1 : kind.weight;
         double dx = xd + acceleration.x() * weight;
         double dy = yd + acceleration.y() * weight;
         double dz = zd + acceleration.z() * weight;
         if (kind != null) {
            if (kind == DebrisKind.SOUL) {
               // A short curl after the inherited impulse. The wisp still falls and collides.
               if (age <= 24) dy += 0.021 * (1 - age / 25.0);
               roll = (float)Math.sin(age * 0.20 + spin * 130) * 0.18F;
            } else roll += spin;
            if (kind.floats()) {
               double sway = Math.sin(age * 0.38 + roll) * (0.023 - kind.weight * 0.05);
               dx += sway;
               dz += Math.cos(age * 0.31 + roll) * (0.017 - kind.weight * 0.035);
               roll += (float)(sway * 6);
            }
         }
         // Reuse vanilla world clipping without Particle.move's permanent stop or a second Sable motion kick.
         Vec3 step = Entity.collideBoundingBox(null, new Vec3(dx, dy, dz), getBoundingBox(), level, List.of());
         setBoundingBox(getBoundingBox().move(step));
         setLocationFromBoundingbox();
         onGround = dy < 0 && step.y != dy;
         double drag = kind == null ? 1.0 : kind.drag / 0.98;
         double friction = onGround ? 0.55 : drag;
         spin *= onGround ? 0.5F : 0.99F;
         xd = FragmentMotion.rebound(dx, step.x, restitution) * friction;
         yd = FragmentMotion.rebound(dy, step.y, restitution) * drag;
         zd = FragmentMotion.rebound(dz, step.z, restitution) * friction;
         // A wall or a bounce is not a landing. Do not interrupt an ongoing airborne shrink.
         if (onGround && yd == 0 && age <= FragmentFlight.TIMEOUT) {
            landed = age;
            landingY = y;
            int rest = kind == null ? FragmentFlight.REST : kind.rest;
            int delay = random.nextInt(10);
            lifetime = age + rest + delay + FragmentFlight.SINK;
            xd = yd = zd = 0;
         }
      }

      TextureAtlasSprite dustSprite() {
         return sprite;
      }
   }

   /** A bounded grid samples the current pack. Thin, cut-out leaves need finer sampling than solid blocks. */
   private static int sampleColor(TextureAtlasSprite texture, int grid) {
      int rgb = sampleColor(texture, grid, false);
      return rgb == -1 ? 0x999999 : rgb;
   }

   private static int sampleColor(TextureAtlasSprite texture, int grid, boolean translucent) {
      int w = texture.contents().width(), h = texture.contents().height();
      int r = 0, g = 0, b = 0, n = 0;
      int steps = 2 * Math.min(grid, Math.min(w, h));
      for (int i = 1; i < steps; i += 2) {
         for (int j = 1; j < steps; j += 2) {
            int abgr = texture.getPixelRGBA(0, i * w / steps, j * h / steps);
            int alpha = abgr >>> 24;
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
