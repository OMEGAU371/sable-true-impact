package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** Six tiled faces and a continuous rim. Geometry cost is independent of selection size. */
final class GlueFrame {
    private static final ResourceLocation TILE =
            ResourceLocation.fromNamespaceAndPath("true_impact", "textures/misc/glue_selection.png");
    private static final float PAD = 1f / 96;
    // Centre of the opaque fastening dot at (0,0) in the 16px tile.
    private static final float SOLID = .5f / 16;

    private GlueFrame() {}

    static void draw(PoseStack pose, MultiBufferSource.BufferSource source, BlockPos origin,
                     GlueMotion.Box box, int rgb, boolean active) {
        var type = RenderType.entityTranslucentEmissive(TILE, false);
        var out = source.getBuffer(type);
        // Subtract plot coordinates in double precision before feeding the vertex buffer.
        pose.translate(-.5, -.5, -.5);
        float x0 = (float) (box.x0() - origin.getX()) - PAD;
        float y0 = (float) (box.y0() - origin.getY()) - PAD;
        float z0 = (float) (box.z0() - origin.getZ()) - PAD;
        float x1 = (float) (box.x1() - origin.getX()) + PAD;
        float y1 = (float) (box.y1() - origin.getY()) + PAD;
        float z1 = (float) (box.z1() - origin.getZ()) + PAD;
        for (int side = 0; side < 2; side++) {
            face(pose.last(), out, x0, y0, x1, y1, side == 0 ? z0 : z1, rgb, active);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(90));
            face(pose.last(), out, -z1, y0, -z0, y1, side == 0 ? x0 : x1, rgb, active);
            pose.popPose();
            pose.pushPose();
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            face(pose.last(), out, x0, -z1, x1, -z0, side == 0 ? y0 : y1, rgb, active);
            pose.popPose();
        }
        source.endBatch(type);
    }

    private static void face(PoseStack.Pose m, VertexConsumer out, float l, float b, float r, float t,
                             float z, int rgb, boolean active) {
        float w = active ? 1f / 16 : 1f / 40;
        int rim = rgb | (active ? 0xff000000 : 0xb0000000);
        if (active) quad(m, out, l + w, b + w, r - w, t - w, z, rgb | 0xaf000000, true);
        quad(m, out, l, b, r, b + w, z, rim, false);
        quad(m, out, l, t - w, r, t, z, rim, false);
        quad(m, out, l, b + w, l + w, t - w, z, rim, false);
        quad(m, out, r - w, b + w, r, t - w, z, rim, false);
    }

    private static void quad(PoseStack.Pose m, VertexConsumer out, float l, float b, float r, float t,
                             float z, int color, boolean tiled) {
        // Local UVs stay pinned to the block grid as an edge slides over it.
        float u0 = tiled ? l : SOLID, u1 = tiled ? r : SOLID;
        float v0 = tiled ? -b : SOLID, v1 = tiled ? -t : SOLID;
        vertex(m, out, l, b, z, u0, v0, color);
        vertex(m, out, r, b, z, u1, v0, color);
        vertex(m, out, r, t, z, u1, v1, color);
        vertex(m, out, l, t, z, u0, v1, color);
    }

    private static void vertex(PoseStack.Pose m, VertexConsumer out, float x, float y, float z,
                               float u, float v, int color) {
        out.addVertex(m, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 0, 1);
    }
}
