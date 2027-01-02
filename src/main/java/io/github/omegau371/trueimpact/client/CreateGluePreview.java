package io.github.omegau371.trueimpact.client;

import com.mojang.logging.LogUtils;
import io.github.omegau371.trueimpact.glue.GlueView;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Use the installed Super Glue renderer without a required Create or Ponder dependency.
 * Only the client preview uses Create's group search. TI quotes and writes its own seams. */
final class CreateGluePreview {
    private final Object outliner, glue, checker;
    private final Method box, cluster, search, keep, remove, colored, textures, unlit, width;
    private Method glueParticles;
    private final Object selectionKey = new Object(), clusterKey = new Object();
    private BlockPos start, end;
    private Set<?> selected;
    private int cooldown;
    private List<Region> regions = List.of();

    static CreateGluePreview open() {
        if (!ModList.get().isLoaded("create")) return null;
        try {
            return new CreateGluePreview();
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            unavailable(e);
            return null;
        }
    }

    static void unavailable(Throwable error) {
        LogUtils.getLogger().warn("Create glue preview unavailable, using the standalone frame", error);
    }

    private CreateGluePreview() throws ReflectiveOperationException {
        // Resolve optional APIs once, after joining a world. The textures and all
        // geometry belong to the running Create instance, including its Sable hooks.
        var api = Class.forName("net.createmod.catnip.outliner.Outliner");
        var params = Class.forName("net.createmod.catnip.outliner.Outline$OutlineParams");
        var texture = Class.forName("net.createmod.catnip.render.BindableTexture");
        var specials = Class.forName("com.simibubi.create.AllSpecialTextures");
        var helper = Class.forName("com.simibubi.create.content.contraptions.glue.SuperGlueSelectionHelper");
        outliner = api.getMethod("getInstance").invoke(null);
        glue = specials.getField("GLUE").get(null);
        checker = specials.getField("HIGHLIGHT_CHECKERED").get(null);
        box = api.getMethod("showAABB", Object.class, AABB.class);
        cluster = api.getMethod("showCluster", Object.class, Iterable.class);
        keep = api.getMethod("keep", Object.class);
        remove = api.getMethod("remove", Object.class);
        colored = params.getMethod("colored", int.class);
        textures = params.getMethod("withFaceTextures", texture, texture);
        unlit = params.getMethod("disableLineNormals");
        width = params.getMethod("lineWidth", float.class);
        search = helper.getMethod("searchGlueGroup", Level.class, BlockPos.class, BlockPos.class, boolean.class);
        try {
            glueParticles = Class.forName("com.simibubi.create.content.contraptions.glue.SuperGlueItem")
                    .getMethod("spawnParticles", Level.class, BlockPos.class, Direction.class, boolean.class);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Particle support is optional and independent of the selection renderer.
        }
    }

    void firstPoint(Minecraft mc, BlockPos pos, Direction face) {
        if (glueParticles == null) return;
        // Only older servers need the crosshair fallback. The player may already
        // have turned towards the other corner when the acknowledgement arrives.
        if (face == null) {
            if (!(mc.hitResult instanceof BlockHitResult hit)
                    || hit.getType() != HitResult.Type.BLOCK || !pos.equals(hit.getBlockPos())) return;
            face = hit.getDirection();
        }
        try {
            glueParticles.invoke(null, mc.level, pos, face, true);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            glueParticles = null;
            LogUtils.getLogger().warn("Create glue particles unavailable", e);
        }
    }

    private record Region(int kind, Set<BlockPos> cells, AABB bounds) {
        static Region of(GlueContour.Group group) {
            var cells = new HashSet<BlockPos>();
            AABB bounds = null;
            for (var cell : group.cells()) {
                var pos = new BlockPos(cell.x(), cell.y(), cell.z());
                cells.add(pos);
                bounds = bounds == null ? new AABB(pos) : bounds.minmax(new AABB(pos));
            }
            // A window or L-shaped group must keep its opening when highlighted.
            boolean solid = bounds.getXsize() * bounds.getYsize() * bounds.getZsize() == cells.size();
            return new Region(group.kind(), cells, solid ? bounds : null);
        }
    }

    void saved(List<GlueContour.Group> groups) {
        regions = groups.stream().map(Region::of).toList();
    }

    private void style(Object outline, int color, Object face, Object highlight, float size)
            throws ReflectiveOperationException {
        colored.invoke(outline, color);
        textures.invoke(outline, face, highlight);
        unlit.invoke(outline);
        width.invoke(outline, size);
    }

    private static int dim(int rgb) {
        return ((rgb & 0xfcfcfc) >> 2) * 3;
    }

    void tick(Minecraft mc, GlueView view, BlockPos hit, int[] colors) throws ReflectiveOperationException {
        if (view.anchor() == null) {
            if ("applied".equals(view.status()) && selected != null && view.tube() != 0) {
                style(cluster.invoke(outliner, clusterKey, selected), colors[view.tube()], glue, checker, 1f / 24);
                cooldown = 40;
            }
            start = end = null;
            selected = null;
            if (cooldown > 0) {
                keep.invoke(outliner, clusterKey);
                cooldown--;
            }
            boolean hovered = false;
            for (var region : regions) {
                boolean focus = !hovered && cooldown == 0 && hit != null && region.cells.contains(hit);
                hovered |= focus;
                Object outline = region.bounds != null ? box.invoke(outliner, region, region.bounds)
                        : cluster.invoke(outliner, region, region.cells);
                int rgb = colors[region.kind];
                style(outline, focus ? rgb : dim(rgb), focus ? glue : null, focus ? glue : null,
                        focus ? 1f / 16 : 1f / 64);
            }
            return;
        }

        cooldown = 0;
        if (hit == null) {
            end = null;
            selected = null;
            return;
        }
        if (GlueView.batched(view.anchor(), hit)) {
            // Never run an unbounded client flood fill for an oversized creative selection.
            selected = null;
            end = null;
            var bounds = new AABB(view.anchor()).minmax(new AABB(hit));
            style(box.invoke(outliner, selectionKey, bounds), colors[view.tube()], glue, glue, 1f / 16);
            return;
        }
        if (!view.anchor().equals(start) || !hit.equals(end)) {
            start = view.anchor();
            end = hit;
            selected = (Set<?>) search.invoke(null, mc.level, start, end, true);
            return;
        }
        if (selected == null) return;
        boolean warning = !selected.contains(hit) || "short".equals(view.status()) || "denied".equals(view.status());
        int rgb = colors[view.tube()];
        var bounds = new AABB(Vec3.atLowerCornerOf(start), Vec3.atLowerCornerOf(end)).expandTowards(1, 1, 1);
        style(box.invoke(outliner, selectionKey, bounds), warning ? colors[0] : rgb, glue, glue, 1f / 16);
        style(cluster.invoke(outliner, clusterKey, selected), dim(rgb), null, null, 1f / 64);
    }

    void clear() {
        try {
            remove.invoke(outliner, selectionKey);
            remove.invoke(outliner, clusterKey);
            for (var region : regions) remove.invoke(outliner, region);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Unrefreshed entries expire in Catnip even if a world has already closed.
        }
        regions = List.of();
        start = end = null;
        selected = null;
        cooldown = 0;
    }
}
