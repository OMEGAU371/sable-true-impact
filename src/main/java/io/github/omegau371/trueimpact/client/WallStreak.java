package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** One camera-independent streak per attached drop. The original particle owns its entire lifetime. */
final class WallStreak {
   // Distinct sub-pixel depth planes prevent coplanar quads from fighting where drops overlap.
   private static int nextPlane;
   final float offset = (nextPlane++ & 31) * 0.0007F;
   final WallFilm film;
   final int start;
   int solidified;
   final double top;
   final int nx, nz;
   final Quaternionf facing;

   WallStreak(WallFilm film, int start, double top, int nx, int nz) {
      this.film = film;
      this.start = start;
      this.top = top;
      this.nx = nx;
      this.nz = nz;
      facing = new Quaternionf().rotationY((float)Math.atan2(nx, nz));
   }

   Vec3 step(int age, double down) {
      // Probe into the wall while sliding. A removed support or an edge releases the drop.
      return new Vec3(-nx * 0.012, -film.speed(age - start, down), -nz * 0.012);
   }

   boolean supported(Vec3 actual) {
      return actual.x * nx + actual.z * nz > -1.0e-6;
   }

   void render(VertexConsumer out, TextureAtlasSprite white, float x, float y, float z, float length,
               float ticks, int light, int rgb, DebrisKind kind) {
      if (white == null || length <= 0.001F) return;
      float opacity = film.opacity(ticks) * film.coverage(kind);
      float half = 1 / 32F;
      float u = (white.getU0() + white.getU1()) * 0.5F;
      float v = (white.getV0() + white.getV1()) * 0.5F;
      // Match the normal of the struck face. Keep the trace one texel wide and fade its upper end.
      float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, b = (rgb & 255) / 255F;
      out.addVertex(x + nz * half, y, z - nx * half).setUv(u, v).setColor(r, g, b, opacity).setLight(light);
      out.addVertex(x + nz * half, y + length, z - nx * half).setUv(u, v).setColor(r, g, b, opacity * 0.4F).setLight(light);
      out.addVertex(x - nz * half, y + length, z + nx * half).setUv(u, v).setColor(r, g, b, opacity * 0.4F).setLight(light);
      out.addVertex(x - nz * half, y, z + nx * half).setUv(u, v).setColor(r, g, b, opacity).setLight(light);
   }
}
