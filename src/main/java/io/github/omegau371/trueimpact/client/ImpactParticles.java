package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.network.ImpactBurst;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import io.github.omegau371.trueimpact.platform.DistInfo;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Consumes visible world-space contacts on the client thread only. Never spawns entities. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class ImpactParticles {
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
      if (b.valid()) batch.spawn(b);
      else skipped++;
   }

   public static void emitBatch(List<ImpactBurst> events) {
      ImpactParticles batch = null;
      for (var b : events) {
         if (!b.valid()) continue;
         if (batch == null) {
            batch = beginBatch();
            if (batch == null) return;
         }
         batch.spawn(b);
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

   private void spawn(ImpactBurst b) {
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
      int count = budget.take(level.getGameTime(), System.nanoTime(), limit, mc.getFps(),
         distance, requested, broken || b.energy() >= 500, scrape);
      if (count == 0) {
         skipped++;
         return;
      }

      MaterialClass material = MaterialThresholdProfile.classify(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
      boolean metal = material == MaterialClass.METAL || state.is(Blocks.NETHERITE_BLOCK);
      boolean spark = metal && (scrape || (b.flags() & ImpactBurst.SHEAR) != 0 || broken || power > 0.5);
      boolean powder = material != MaterialClass.BRITTLE && !metal && !scrape;
      int effects = spark ? Math.max(1, count / 3) : powder ? count / (material == MaterialClass.SOFT_SOIL ? 2 : 4) : 0;
      var source = FragmentMotion.inherit(moving, b.vx(), b.vy(), b.vz());
      var basis = new FragmentMotion.Spray(new FragmentMotion(b.nx(), b.ny(), b.nz()).unitOrUp());
      if (acceleration == null) acceleration = gravity(level);
      double spray = (scrape ? 0.045 : 0.08 + 0.19 * power) * switch (material) {
         case BRITTLE -> 1.25;
         case SOFT_SOIL -> 0.75;
         default -> 1.0;
      };

      // Spawn the first chips before the plume. Vanilla dust grows and settles over subsequent ticks.
      int color = 0;
      for (int i = 0; i < count; i++) {
         FragmentMotion offset = basis.sample(FragmentMotion.STILL, 0.14, random);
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
            mc.particleEngine.add(chip);
            lastChip = velocity;
            chips++;
            if (i == 0 && effects > 0 && powder) color = dustColor(chip);
         } else {
            Particle effect = mc.particleEngine.createParticle(spark ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.DUST_PLUME,
               x, y, z, 0, 0, 0);
            if (effect == null) continue;
            var velocity = basis.sample(source, spray * (spark ? 1.4 : 0.55), random);
            effect.setParticleSpeed(velocity.x(), velocity.y() + (spark ? 0 : 0.05), velocity.z());
            if (spark) {
               effect.setColor(1, random.nextFloat(0.55F, 0.9F), 0.18F);
               effect.setLifetime(random.nextInt(3, 6));
               sparks++;
            } else {
               effect.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F);
               effect.setLifetime(random.nextInt(9, 17));
               dust++;
            }
         }
      }
      bursts++;
   }

   private int dustColor(Chip chip) {
      var sprite = chip.dustSprite();
      if (lastSprite != sprite) {
         lastSprite = sprite;
         lastColor = chip.dustColor();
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

   private static final class Chip extends TerrainParticle {
      private final FragmentMotion acceleration;
      private final double restitution;
      private boolean settled;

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
         if (material == MaterialClass.BRITTLE) quadSize *= 0.7F;
         lifetime = 12 + random.nextInt(10);
         setSize(0.08F, 0.08F);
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
         if (settled) return;
         double dx = xd + acceleration.x(), dy = yd + acceleration.y(), dz = zd + acceleration.z();
         // Reuse vanilla world clipping without Particle.move's permanent stop or a second Sable motion kick.
         Vec3 step = Entity.collideBoundingBox(null, new Vec3(dx, dy, dz), getBoundingBox(), level, List.of());
         setBoundingBox(getBoundingBox().move(step));
         setLocationFromBoundingbox();
         onGround = dy < 0 && step.y != dy;
         double friction = onGround ? 0.55 : 1.0;
         xd = FragmentMotion.rebound(dx, step.x, restitution) * friction;
         yd = FragmentMotion.rebound(dy, step.y, restitution);
         zd = FragmentMotion.rebound(dz, step.z, restitution) * friction;
         settled = onGround && yd == 0 && xd * xd + zd * zd < 0.0001;
      }

      TextureAtlasSprite dustSprite() {
         return sprite;
      }

      /** Sample a 4 x 4 grid from the actual particle sprite, including resource-pack overrides. */
      int dustColor() {
         TextureAtlasSprite texture = sprite;
         int w = texture.contents().width(), h = texture.contents().height();
         int r = 0, g = 0, b = 0, n = 0;
         for (int i = 1; i < 8; i += 2) {
            for (int j = 1; j < 8; j += 2) {
               int abgr = texture.getPixelRGBA(0, i * w / 8, j * h / 8);
               if ((abgr >>> 24) < 64) continue;
               r += abgr & 255;
               g += abgr >> 8 & 255;
               b += abgr >> 16 & 255;
               n++;
            }
         }
         return n == 0 ? 0x999999 : (r / n << 16) | (g / n << 8) | (b / n);
      }
   }
}
