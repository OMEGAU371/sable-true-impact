package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import io.github.omegau371.trueimpact.network.DiagramSnapshot;
import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.stress.SupportStress;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Optional Simulated 1.3.3 client adapter. The diagram owns both cameras and all widget poses. */
public final class DiagramBridge {
    public interface Attached {}
    record Target(int entityId, UUID body) {}

    private static Access access;
    private static boolean disabled;
    private static Screen current;
    private static DiagramSnapshot incomplete;
    private static Layer main, note;
    private static int hover = -1, noteHover = -1;

    private DiagramBridge() {}

    private static void unavailable(Throwable failure) {
        if (!disabled) LogUtils.getLogger().warn("Static load overlay unavailable. Keeping the original diagram.", failure);
        disabled = true;
        clear();
    }

    private record Access(Field diagram, Field body, Field note) {
        static Access check(Class<?> type) throws ReflectiveOperationException {
            // require=0 lets another build keep its screen. Also verify the precise
            // injection signature before offering any UI or starting a request.
            var render = type.getDeclaredMethod("renderArrows", GuiGraphics.class, int.class, int.class, int.class,
                    int.class, Quaternionfc.class, Vector3dc.class, Matrix4fc.class, int.class, int.class);
            var diagram = type.getDeclaredField("diagram");
            var note = type.getDeclaredField("note");
            if (render.getReturnType() != void.class || !diagram.trySetAccessible() || !note.trySetAccessible())
                throw new IllegalAccessException("Unsupported diagram screen");
            return new Access(diagram, type.getField("subLevel"), note);
        }
    }

    static Target target(Screen screen) {
        if (disabled || !(screen instanceof Attached) || !DistInfo.isDiagramLoaded()) return null;
        try {
            if (access == null) access = Access.check(screen.getClass());
            var entity = (Entity)access.diagram.get(screen);
            return entity == null || entity.isRemoved() ? null : Plot.target(entity, access.body.get(screen));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            unavailable(e);
            return null;
        }
    }

    static boolean incomplete(DiagramSnapshot data) {
        return data != null && data == incomplete;
    }

    static boolean noteOpen(Screen screen) {
        if (!disabled && access != null && screen instanceof Attached) {
            try {
                return access.note.get(screen) instanceof AbstractWidget widget && widget.active;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                unavailable(e);
            }
        }
        return false;
    }

    static void clear() {
        current = null;
        incomplete = null;
        main = note = null;
        hover = noteHover = -1;
    }

    static int hovered(Screen screen) {
        return current == screen && main != null && main.data == DiagramPage.snapshot(screen) ? hover : -1;
    }

    public static boolean draw(Screen screen, GuiGraphics g, int mouseX, int mouseY, int x, int y,
                               Quaternionfc orientation, Vector3dc camera, Matrix4fc projection, int w, int h) {
        if (disabled || access == null || !DiagramPage.active(screen)) return false;
        var data = DiagramPage.snapshot(screen);
        if (current != screen || data == null) clear();
        // A plot that is still streaming in must not trigger another scan every frame.
        if (data == null || data == incomplete) return true;
        incomplete = null;
        current = screen;
        try {
            boolean small = w == 88 && h == 88;
            if (!small && (w != 256 || h != 192)) return false;
            var layer = small ? note : main;
            if (layer == null || !layer.matches(data, orientation, camera, projection)) {
                var view = Plot.project(access.body.get(screen), data, orientation, camera, projection, w, h);
                if (view == null) {
                    clear();
                    current = screen;
                    incomplete = data;
                    return true;
                }
                layer = new Layer(view, data, new Quaternionf(orientation), new Vector3d(camera),
                        new Matrix4f(projection), strokes(view, data, w, h));
            } else if (layer.data != data) {
                // Keep the raster and batched strokes when a poll only changed the timestamp.
                layer = new Layer(layer.view, data, layer.orientation, layer.camera, layer.projection, layer.strokes);
            }
            if (small) note = layer;
            else main = layer;
            int mx = mouseX - x, my = mouseY - y;
            int hit = layer.view.pick(mx, my);
            // The note renders first, then the opaque sheet slides over its left edge.
            if (small) noteHover = hit;
            else {
                hover = mx >= 0 && mx < w && my >= 0 && my < h ? hit : noteHover;
                noteHover = -1;
            }
            int selected = DiagramPage.selected(screen);
            g.enableScissor(x, y, x + w, y + h);
            try {
                layer.render(g, hit, selected);
            } finally {
                g.disableScissor();
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            unavailable(e);
            return false;
        }
    }

    /** All direct Sable calls are behind a successfully attached diagram. */
    private static final class Plot {
        static Target target(Entity entity, Object value) {
            if (!(value instanceof ClientSubLevel body) || body.isRemoved() || body.getUniqueId() == null) return null;
            return new Target(entity.getId(), body.getUniqueId());
        }

        static DiagramProjection project(Object value, DiagramSnapshot data, Quaternionfc orientation, Vector3dc camera,
                                         Matrix4fc projection, int width, int height) {
            if (!(value instanceof ClientSubLevel body) || body.isRemoved() || !data.body().equals(body.getUniqueId()))
                return null;
            var plot = body.getPlot();
            var center = plot.getCenterBlock();
            var bounds = plot.getBoundingBox();
            int dx = bounds.maxX() - bounds.minX() + 1, dy = bounds.maxY() - bounds.minY() + 1;
            int dz = bounds.maxZ() - bounds.minZ() + 1;
            if (dx < 1 || dy < 1 || dz < 1 || dx > 256 || dy > 256 || dz > 256 || dx*dy*dz > SupportStress.MAX_CELLS)
                return null;
            var view = new DiagramProjection(width, height, orientation, camera, projection,
                    center.getX(), center.getY(), center.getZ());
            var ids = new HashMap<BlockPos, Integer>();
            var p = new BlockPos.MutableBlockPos();
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                var chunk = plot.getChunk(plot.toLocal(new ChunkPos(x >> 4, z >> 4)));
                if (chunk == null) return null;
                for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
                    var state = chunk.getBlockState(p.set(x, y, z));
                    if (state.isAir()) continue;
                    var shape = state.getCollisionShape(body.getLevel(), p);
                    if (shape.isEmpty()) continue;
                    int id = ids.size() + 1;
                    int lx = x - center.getX(), ly = y - center.getY(), lz = z - center.getZ();
                    ids.put(new BlockPos(lx, ly, lz), id);
                    shape.forAllBoxes((a,b,c,d,e,f) -> view.box(id, lx+a, ly+b, lz+c, lx+d, ly+e, lz+f));
                }
            }
            if (ids.size() != data.blocks()) return null;
            double[] ratios = new double[data.faces().size()];
            for (int i = 0; i < ratios.length; i++) {
                var face = data.faces().get(i);
                var low = ids.get(face.low());
                var high = ids.get(face.high());
                if (low == null || high == null) return null;
                ratios[i] = face.ratio();
                view.link(low, high, i);
            }
            view.resolve(ratios);
            return view;
        }
    }

    private record Stroke(int x, int y, int end, int face, int color) {}

    private static List<Stroke> strokes(DiagramProjection view, DiagramSnapshot data, int width, int height) {
        var list = new ArrayList<Stroke>();
        for (int y = 0; y < height; y++) for (int x = 0; x < width;) {
            int id = view.seam(x, y);
            if (id < 0) { x++; continue; }
            double ratio = data.faces().get(id).ratio();
            int end = x + 1;
            if (ratio <= 1) while (end < width && view.seam(end, y) == id) end++;
            int color = ratio > 1 && ((x+y) & 3) == 0 ? 0xffffebbc : 0xe6000000 | DiagramPage.color(ratio);
            list.add(new Stroke(x, y, end, id, color));
            x = end;
        }
        return list;
    }

    private record Layer(DiagramProjection view, DiagramSnapshot data, Quaternionf orientation, Vector3d camera,
                         Matrix4f projection, List<Stroke> strokes) {
        boolean matches(DiagramSnapshot snapshot, Quaternionfc rotation, Vector3dc pos, Matrix4fc proj) {
            return orientation.equals(rotation) && camera.equals(pos) && projection.equals(proj)
                    && (data == snapshot || data.geometry() == snapshot.geometry() && data.faces().equals(snapshot.faces()));
        }

        void render(GuiGraphics g, int hovered, int selected) {
            var sink = g.bufferSource().getBuffer(RenderType.gui());
            var pose = g.pose().last().pose();
            for (var line : strokes) {
                int color = line.face == hovered ? 0xfffff6cd : line.color;
                quad(sink, pose, line.x, line.y, line.end, line.y + 1, color);
            }
            // A hollow locator is distinct from measured seam pixels. Even an internal
            // critical joint can be located without painting it over the outer surface.
            int index = selected >= 0 && selected < data.faces().size() ? selected : data.critical();
            var face = index < 0 ? null : data.faces().get(index);
            var low = face == null ? data.peak() : face.low();
            if (low == null) return;
            int axis = face == null ? -1 : face.axis();
            var pos = view.position(low.getX() + (axis == 0 ? 1 : .5), low.getY() + (axis == 1 ? 1 : .5),
                    low.getZ() + (axis == 2 ? 1 : .5));
            int x = (int)Math.round(pos.x), y = (int)Math.round(pos.y);
            int tint = 0xff000000 | DiagramPage.color(face == null ? data.ratio() : face.ratio());
            for (int radius = 6; radius >= 4; radius--) {
                int color = radius == 6 ? 0xff392934 : radius == 5 ? 0xfffff4d4 : tint;
                for (int d = -radius; d <= radius; d++) {
                    int edge = radius - Math.abs(d);
                    quad(sink, pose, x - edge, y + d, x - edge + 1, y + d + 1, color);
                    if (edge > 0) quad(sink, pose, x + edge, y + d, x + edge + 1, y + d + 1, color);
                }
            }
        }

        private static void quad(VertexConsumer sink, Matrix4f pose, int x, int y, int x1, int y1, int color) {
            sink.addVertex(pose, x1, y1, 0).setColor(color);
            sink.addVertex(pose, x1, y, 0).setColor(color);
            sink.addVertex(pose, x, y, 0).setColor(color);
            sink.addVertex(pose, x, y1, 0).setColor(color);
        }
    }
}
