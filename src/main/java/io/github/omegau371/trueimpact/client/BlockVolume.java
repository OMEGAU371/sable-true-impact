package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Local geometry is shared by the particle budget and all solid spawn positions.
 * Read the baked state on the render thread, never the replacement block at the impact. */
final class BlockVolume {
   private static final BlockVolume CUBE = new BlockVolume("cube", FragmentVolume.FULL, null, null, null);
   private static final BlockVolume UNKNOWN = new BlockVolume("unknown", FragmentVolume.FULL, null, null, null);
   private static final IdentityHashMap<BlockState, BlockVolume> CACHE = new IdentityHashMap<>();
   private static final ModelGrid GRID = new ModelGrid();
   private static final Direction[] SIDES = Direction.values();
   private final String origin;
   private final FragmentVolume volume;
   private final short[] solid;
   private final FragmentMotion[] surface;
   private final AABB[] boxes;
   private final double boxVolume;

   private BlockVolume(String origin, FragmentVolume volume, short[] solid, FragmentMotion[] surface, AABB[] boxes) {
      this.origin = origin;
      this.volume = volume;
      this.solid = solid;
      this.surface = surface;
      this.boxes = boxes;
      double total = 0;
      if (boxes != null) for (var b : boxes) total += b.getXsize() * b.getYsize() * b.getZsize();
      this.boxVolume = total;
   }

   static void reload() { CACHE.clear(); }
   double fraction() { return volume.fraction(); }
   FragmentVolume volume() { return volume; }
   String origin() { return origin; }

   static BlockVolume of(BlockState state) {
      var cached = CACHE.get(state);
      if (cached != null) return cached;
      BlockVolume result = null;
      try {
         result = bake(state);
      } catch (RuntimeException | LinkageError incompatible) {
         // Some mod renderers need live model data which is no longer available after removal.
      }
      if (result == null) result = outline(state);
      if (CACHE.size() >= 2048) CACHE.clear();
      CACHE.put(state, result);
      return result;
   }

   FragmentMotion sample(RandomGenerator random) {
      if (solid != null) return ModelGrid.sample(solid, random);
      if (surface != null) return surface[random.nextInt(surface.length)];
      if (boxes != null) {
         double choice = random.nextDouble() * boxVolume;
         for (int i = 0; i < boxes.length; i++) {
            var b = boxes[i];
            choice -= b.getXsize() * b.getYsize() * b.getZsize();
            if (choice < 0 || i == boxes.length - 1) {
               return new FragmentMotion(b.minX + random.nextDouble() * b.getXsize() - 0.5,
                  b.minY + random.nextDouble() * b.getYsize() - 0.5, b.minZ + random.nextDouble() * b.getZsize() - 0.5);
            }
         }
      }
      if (this == UNKNOWN) return FragmentMotion.STILL;
      return new FragmentMotion(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5);
   }

   // Start a candle wisp at the top of an occupied wax column, even in a cluster.
   FragmentMotion wick(RandomGenerator random) {
      if (solid == null) return new FragmentMotion(0, -0.125, 0);
      int pixel = solid[random.nextInt(solid.length)];
      int top = pixel;
      for (short c : solid) if ((c & 0xf0f) == (pixel & 0xf0f) && c > top) top = c;
      return new FragmentMotion(((top & 15) - 7.5) / 16, (((top >> 4) & 15) - 7.0) / 16, ((top >> 8) - 7.5) / 16);
   }

   // Cubes sample their entire interior. Unknown models still use the contact fallback.
   boolean canSample() { return this != UNKNOWN; }
   boolean isCube() { return this == CUBE; }

   private static BlockVolume bake(BlockState state) {
      var renderer = Minecraft.getInstance().getBlockRenderer();
      var model = renderer.getBlockModel(state);
      if (model.isCustomRenderer() || model == renderer.getBlockModelShaper().getModelManager().getMissingModel()) return null;
      List<BakedQuad> quads = new ArrayList<>(12);
      var random = RandomSource.create(42);
      // Include cull faces, including neighbours' hidden faces. Reset the seed for each side
      // so a weighted or multipart model never mixes variants within one mesh.
      for (int i = 0; i <= SIDES.length; i++) {
         random.setSeed(42);
         var faces = model.getQuads(state, i == SIDES.length ? null : SIDES[i], random, ModelData.EMPTY, null);
         if (quads.size() + faces.size() > 256) return null;
         quads.addAll(faces);
      }
      if (quads.isEmpty()) return null;
      var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
      // Solid end caps can otherwise close the entire space between the bars.
      boolean shell = id.getNamespace().equals("minecraft")
            && (id.getPath().endsWith("copper_grate") || id.getPath().equals("iron_bars"))
         || id.getNamespace().equals("create") && id.getPath().equals("encased_fluid_pipe");
      int panelAxis = -1;
      if (!shell && quads.size() == 6) {
         int faces = 0;
         for (var q : quads) {
            var direction = q.getDirection();
            if (!boundary(direction.getAxis().ordinal(), direction.getAxisDirection().getStep(),
                  vertex(q, 0), vertex(q, 1), vertex(q, 3))) break;
            faces |= 1 << direction.ordinal();
         }
         if (faces == 63) return CUBE;
         if (state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof DoorBlock) {
            // Only the two broad faces decide which parts of a pierced door panel are solid.
            // Including edge faces would fill all its windows with wood.
            panelAxis = thinAxis(quads);
         }
      }
      GRID.reset();
      for (var quad : quads) {
         var sprite = quad.getSprite();
         if (sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())) return null;
         var a = vertex(quad, 0);
         var b = vertex(quad, 1);
         var d = vertex(quad, 3);
         var dir = quad.getDirection();
         int axis = dir.getAxis().ordinal(), sign = dir.getAxisDirection().getStep();
         if (panelAxis >= 0 && panelAxis != axis) continue;
         GRID.face(axis, sign, a, b, d, (s, t) -> visible(quad, a, b, d, s, t), shell);
      }
      var cells = shell ? GRID.cells() : GRID.solid();
      if (state.is(net.minecraft.world.level.block.Blocks.COMPOSTER)) {
         int fill = state.getValue(net.minecraft.world.level.block.ComposterBlock.LEVEL);
         if (fill > 0) {
            GRID.fillComposter(fill);
            cells = GRID.cells();
         }
      }
      if (cells.length == ModelGrid.CELLS) return CUBE;
      if (cells.length == 0) return surface(quads);
      return new BlockVolume("mesh", FragmentVolume.voxels(cells.length), cells, null, null);
   }

   private static int thinAxis(List<BakedQuad> faces) {
      double[] min = {16, 16, 16}, max = {0, 0, 0};
      for (var face : faces) {
         int axis = face.getDirection().getAxis().ordinal();
         double depth = vertex(face, 0)[axis];
         min[axis] = Math.min(min[axis], depth);
         max[axis] = Math.max(max[axis], depth);
      }
      for (int i = 0; i < 3; i++) if (max[i] - min[i] > 0 && max[i] - min[i] < 8) return i;
      return -1;
   }

   private static boolean boundary(int axis, int sign, double[] a, double[] b, double[] d) {
      double plane = sign > 0 ? 16 : 0;
      if (Math.abs(a[axis] - plane) + Math.abs(b[axis] - plane) + Math.abs(d[axis] - plane) > 1e-4) return false;
      for (int j = 0; j < 3; j++) {
         if (axis == j) continue;
         if (Math.abs(Math.abs(b[j] - d[j]) - 16) > 1e-4 || Math.abs(a[j] - b[j]) + Math.abs(a[j] - d[j]) > 16.0001) return false;
      }
      return true;
   }

   private static double[] vertex(BakedQuad quad, int index) {
      int[] data = quad.getVertices();
      int i = index * (data.length / 4);
      return new double[]{16 * Float.intBitsToFloat(data[i]), 16 * Float.intBitsToFloat(data[i + 1]),
         16 * Float.intBitsToFloat(data[i + 2]), Float.intBitsToFloat(data[i + 4]), Float.intBitsToFloat(data[i + 5])};
   }

   private static double interpolate(double[] a, double[] b, double[] d, int i, double s, double t) {
      return a[i] + (b[i] - a[i]) * s + (d[i] - a[i]) * t;
   }

   private static boolean visible(BakedQuad quad, double[] a, double[] b, double[] d, double s, double t) {
      var sprite = quad.getSprite();
      int w = sprite.contents().width(), h = sprite.contents().height();
      double u = (interpolate(a, b, d, 3, s, t) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
      double v = (interpolate(a, b, d, 4, s, t) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
      int x = Math.clamp((int)(u * w), 0, w - 1), y = Math.clamp((int)(v * h), 0, h - 1);
      return (sprite.getPixelRGBA(0, x, y) >>> 24) > 0;
   }

   // Crossed flowers, paper-thin bars and other open meshes have no enclosed volume.
   // Use visible texels on the faces with a one-pixel thickness for the budget.
   private static BlockVolume surface(List<BakedQuad> quads) {
      List<FragmentMotion> points = new ArrayList<>();
      for (var face : quads) {
         var a = vertex(face, 0);
         var b = vertex(face, 1);
         var d = vertex(face, 3);
         int nu = length(a, b), nv = length(a, d);
         for (int i = 0; i < nu && points.size() < 2048; i++) for (int j = 0; j < nv; j++) {
            double s = (i + 0.5) / nu, t = (j + 0.5) / nv;
            if (!visible(face, a, b, d, s, t)) continue;
            points.add(new FragmentMotion(interpolate(a, b, d, 0, s, t) / 16 - 0.5,
               interpolate(a, b, d, 1, s, t) / 16 - 0.5, interpolate(a, b, d, 2, s, t) / 16 - 0.5));
            if (points.size() >= 2048) break;
         }
         if (points.size() >= 2048) break;
      }
      if (points.isEmpty()) return null;
      return new BlockVolume("surface", FragmentVolume.voxels(Math.max(1, points.size() / 2)),
         null, points.toArray(FragmentMotion[]::new), null);
   }

   private static int length(double[] a, double[] b) {
      double x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
      return Math.clamp((int)Math.round(Math.sqrt(x * x + y * y + z * z)), 1, 24);
   }

   private static BlockVolume outline(BlockState state) {
      try {
         // Create draws its shaft in a kinetic renderer. Its selection box is six pixels
         // wide, but the rotating core has a four-pixel square cross section.
         var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
         if (id.getNamespace().equals("create") && id.getPath().equals("shaft") && state.hasProperty(BlockStateProperties.AXIS)) {
            var axis = state.getValue(BlockStateProperties.AXIS);
            var core = switch (axis) {
               case X -> new AABB(0, .375, .375, 1, .625, .625);
               case Y -> new AABB(.375, 0, .375, .625, 1, .625);
               case Z -> new AABB(.375, .375, 0, .625, .625, 1);
            };
            return new BlockVolume("shaft", FragmentVolume.voxels(256), null, null, new AABB[]{core});
         }
         var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
         if (shape.isEmpty()) shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
         if (shape.isEmpty()) return UNKNOWN;
         if (shape == Shapes.block()) return new BlockVolume("outline", FragmentVolume.FULL, null, null, null);
         var boxes = shape.toAabbs().toArray(AABB[]::new);
         double volume = 0;
         for (var b : boxes) volume += b.getXsize() * b.getYsize() * b.getZsize();
         return new BlockVolume("outline", FragmentVolume.ofFraction(volume), null, null, boxes);
      } catch (RuntimeException | LinkageError needsWorld) {
         return UNKNOWN;
      }
   }
}
