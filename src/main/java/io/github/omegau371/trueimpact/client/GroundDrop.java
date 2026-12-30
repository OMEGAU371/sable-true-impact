package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** A landed bead spreads into a few horizontal texel rows. No extra particles or persistent decals. */
final class GroundDrop {
   private static final float PIXEL = 1 / 16F;

   // Assign once per landing so overlapping wet patches keep a stable draw order at rest.
   private static int nextPlane;

   private GroundDrop() {}

   static float plane() {
      // Keep more distinct depths than a full 72-drop burst, within the same thin film.
      // An odd stride visits every plane and separates consecutive droplets by several layers.
      return 0.003F + ((nextPlane += 37) & 127) * 0.000074F;
   }

   static void render(VertexConsumer out, TextureAtlasSprite white, float x, float y, float z, float time,
                      int rgb, float alpha, int light, boolean small) {
      if (white == null || alpha <= 0) return;
      float u = (white.getU0() + white.getU1()) * 0.5F;
      float v = (white.getV0() + white.getV1()) * 0.5F;
      float spread = Math.clamp(time / 4, 0, 1);
      spread = 1 - (1 - spread) * (1 - spread);
      float half = PIXEL * ((small ? 0.5F : 1.0F) + spread);
      float across = PIXEL * (small ? 0.5F : 1.0F);
      // Narrow bright rim on the far side, and a darker lobe on the near side.
      row(out, x - half, x + half, y, z - across, z + across, u, v, rgb, 0.9F, alpha, light);
      if (spread > 0) {
         row(out, x - half + PIXEL, x + half, y, z - across - PIXEL * spread, z - across,
            u, v, rgb, 1.2F, alpha * 0.86F, light);
         if (!small) row(out, x - half, x + half - PIXEL * 2, y, z + across, z + across + PIXEL * spread,
            u, v, rgb, 0.72F, alpha, light);
      }
   }

   private static void row(VertexConsumer out, float left, float right, float y, float back, float front,
                           float u, float v, int rgb, float shade, float alpha, int light) {
      float r = Math.min(1, (rgb >> 16 & 255) * shade / 255);
      float g = Math.min(1, (rgb >> 8 & 255) * shade / 255);
      float b = Math.min(1, (rgb & 255) * shade / 255);
      out.addVertex(left, y, front).setUv(u, v).setColor(r, g, b, alpha).setLight(light);
      out.addVertex(right, y, front).setUv(u, v).setColor(r, g, b, alpha).setLight(light);
      out.addVertex(right, y, back).setUv(u, v).setColor(r, g, b, alpha).setLight(light);
      out.addVertex(left, y, back).setUv(u, v).setColor(r, g, b, alpha).setLight(light);
   }
}
