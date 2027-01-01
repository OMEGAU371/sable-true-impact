package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.omegau371.trueimpact.glue.GlueContent;
import io.github.omegau371.trueimpact.glue.GlueView;
import io.github.omegau371.trueimpact.platform.DistInfo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;

@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class GlueOverlay {
    private static final int[] COLORS = {0xff8577, 0x89ccff, 0xffae62, 0xff6fe0};
    private static final String[] NAMES = {"empty_glue_tube", "construction_glue",
            "advanced_construction_glue", "creative_construction_glue"};
    private static GlueView view;
    private static List<Patch> patches = List.of();
    private static int expires;
    private GlueOverlay() {}

    public static void accept(GlueView snapshot) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        view = snapshot;
        expires = 50;
        var shapes = new ArrayList<Patch>(view.marks().size());
        for (var mark : view.marks()) addPatches(level, mark, shapes);
        patches = shapes;
    }

    // Cache the occupied part of each interface when a snapshot arrives. A slab or a fence
    // should not show a hovering full-cube outline. No shape queries on the render thread's hot path.
    private record Patch(GlueView.Mark mark, double x, double y, double z, float width, float depth) {}

    private static void addPatches(ClientLevel level, GlueView.Mark mark, List<Patch> shapes) {
        var a = mark.pos();
        var b = a.relative(mark.face());
        var first = level.getBlockState(a).getCollisionShape(level, a);
        var second = level.getBlockState(b).getCollisionShape(level, b);
        if (first == Shapes.block() && second == Shapes.block()) {
            shapes.add(new Patch(mark, 0, 0, 0, 1, 1));
            return;
        }
        var common = Shapes.joinUnoptimized(first.getFaceShape(mark.face()),
                second.getFaceShape(mark.face().getOpposite()), BooleanOp.AND);
        if (common.isEmpty()) return;
        // Bound unusual multipart mod models to one outline if their partition is too complex.
        var boxes = common.toAabbs();
        for (AABB box : boxes.size() > 8 ? List.of(common.bounds()) : boxes) {
            var center = box.getCenter().subtract(.5, .5, .5);
            var axis = mark.face().getAxis();
            float width = (float) (axis == Direction.Axis.X ? box.getZsize() : box.getXsize());
            float depth = (float) (axis == Direction.Axis.Y ? box.getZsize() : box.getYsize());
            shapes.add(new Patch(mark, center.x, center.y, center.z, width, depth));
        }
    }

    private static void clear() {
        view = null;
        patches = List.of();
    }

    @SubscribeEvent
    static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (view == null) return;
        var mc = Minecraft.getInstance();
        if (--expires <= 0 || mc.level == null || mc.player == null
                || !mc.level.dimension().location().equals(view.dimension())
                || (GlueContent.kind(mc.player.getMainHandItem()) != view.tube()
                && GlueContent.kind(mc.player.getOffhandItem()) != view.tube())) clear();
    }

    @SubscribeEvent
    static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (view == null || mc.player == null || mc.options.hideGui || mc.screen != null) return;
        var stack = mc.player.getMainHandItem();
        if (GlueContent.kind(stack) != view.tube()) stack = mc.player.getOffhandItem();
        if (GlueContent.kind(stack) != view.tube()) return;
        var graphics = event.getGuiGraphics();
        int x = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2 + 14;
        var remaining = mc.player.isCreative() ? "∞" : (stack.getMaxDamage() - stack.getDamageValue()) + "/" + stack.getMaxDamage();
        var first = stack.getHoverName().copy().append("  " + remaining);
        if (view.aimed() > 0 && view.aimed() != view.tube()) {
            first.append("  ·  ").append(Component.translatable("item.true_impact." + NAMES[view.aimed()])
                    .withColor(COLORS[view.aimed()]));
        }
        graphics.drawCenteredString(mc.font, first, x, y, COLORS[view.tube()]);
        if (view.anchor() == null && (view.aimed() < 0 || view.aimed() == view.tube())) return;
        var mode = view.tube() == 0 ? "clear" : view.aimed() > 0 || view.replace() ? "replace" : "fill";
        var label = Component.translatable("hud.true_impact.glue." + mode);
        var text = switch (view.status()) {
            case "large", "denied" -> Component.translatable("message.true_impact.glue." + view.status());
            case "idle" -> Component.translatable("hud.true_impact.glue.cancel");
            default -> Component.translatable("hud.true_impact.glue.counts", label,
                    view.added(), view.replaced(), view.skipped(), view.cost());
        };
        graphics.drawCenteredString(mc.font, text, x, y + 11, view.status().equals("short") ? COLORS[0] : 0xffffff);
    }

    @SubscribeEvent
    static void world(RenderLevelStageEvent event) {
        if (view == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.options.hideGui || (view.marks().isEmpty() && view.anchor() == null)) return;
        var pose = event.getPoseStack();
        var source = mc.renderBuffers().bufferSource();
        var lines = source.getBuffer(RenderType.lines());
        var camera = event.getCamera().getPosition();
        if (view.anchor() != null) {
            pose.pushPose();
            place(mc.level, pose, camera, view.anchor());
            LevelRenderer.renderLineBox(pose, lines, -.506, -.506, -.506, .506, .506, .506, .8f, 1, .85f, .8f);
            pose.popPose();
        }
        for (var patch : patches) {
            var mark = patch.mark();
            pose.pushPose();
            place(mc.level, pose, camera, mark.pos());
            pose.translate(patch.x(), patch.y(), patch.z());
            pose.mulPose(mark.face().getRotation());
            pose.translate(0, .5, 0);
            if (patch.width() != 1 || patch.depth() != 1) pose.scale(patch.width(), 1, patch.depth());
            draw(pose, lines, mark);
            pose.popPose();
        }
        source.endBatch(RenderType.lines());
    }

    private static void place(ClientLevel level, PoseStack pose, Vec3 camera, BlockPos pos) {
        if (DistInfo.isSableLoaded() && Moving.place(level, pose, camera, pos)) return;
        pose.translate(pos.getX() + .5 - camera.x, pos.getY() + .5 - camera.y, pos.getZ() + .5 - camera.z);
    }

    private static final class Moving {
        static boolean place(ClientLevel level, PoseStack pose, Vec3 camera, BlockPos pos) {
            if (!(dev.ryanhcode.sable.Sable.HELPER.getContaining(level, pos)
                    instanceof dev.ryanhcode.sable.sublevel.ClientSubLevel body)) return false;
            var render = body.renderPose();
            var world = render.transformPosition(Vec3.atCenterOf(pos)).subtract(camera);
            pose.translate(world.x, world.y, world.z);
            pose.mulPose(new Quaternionf(render.orientation()));
            return true;
        }
    }

    /** A seam is a ring on the interface. Two strokes for bronze, a small padlock for creative. */
    private static void draw(PoseStack pose, VertexConsumer lines, GlueView.Mark mark) {
        int color = COLORS[mark.kind()] | (mark.pending() ? 0xff000000 : 0xda000000);
        float edge = mark.pending() ? .514f : .505f;
        if (mark.pending()) pose.translate(0, .058f, 0);
        for (int i = 0; i < 4; i++) {
            var m = pose.last();
            if (mark.kind() == 2) {
                line(m, lines, -edge, -.025f, edge, -.025f, edge, color);
                line(m, lines, -edge, .025f, edge, .025f, edge, color);
            } else if (mark.kind() == 3) {
                boolean vertical = mark.face().getAxis().isHorizontal() && i % 2 == 1;
                float gap = vertical ? .10f : .08f;
                line(m, lines, -edge, 0, -gap, 0, edge, color);
                line(m, lines, gap, 0, edge, 0, edge, color);
                pose.pushPose();
                if (vertical) pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(i == 1 ? -90 : 90));
                lock(pose.last(), lines, edge, color);
                pose.popPose();
            } else {
                line(m, lines, -edge, 0, edge, 0, edge, color);
            }
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90));
        }
    }

    private static void lock(PoseStack.Pose m, VertexConsumer lines, float z, int color) {
        line(m, lines, -.08f, -.10f, .08f, -.10f, z, color);
        line(m, lines, -.08f, -.10f, -.08f, .02f, z, color);
        line(m, lines, .08f, -.10f, .08f, .02f, z, color);
        line(m, lines, -.08f, .02f, .08f, .02f, z, color);
        line(m, lines, -.045f, .02f, -.045f, .10f, z, color);
        line(m, lines, .045f, .02f, .045f, .10f, z, color);
        line(m, lines, -.045f, .10f, .045f, .10f, z, color);
        line(m, lines, 0, -.022f, 0, -.060f, z, color);
    }

    private static void line(PoseStack.Pose pose, VertexConsumer out, float x, float y, float x2, float y2,
                             float z, int color) {
        float dx = Math.signum(x2 - x), dy = Math.signum(y2 - y);
        out.addVertex(pose, x, y, z).setColor(color).setNormal(pose, dx, dy, 0);
        out.addVertex(pose, x2, y2, z).setColor(color).setNormal(pose, dx, dy, 0);
    }
}
