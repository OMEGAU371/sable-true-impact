package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.Vec2;
import net.neoforged.fml.ModList;

/** Embed the installed Create value board. Never forward a release or close to it:
 * those actions would send a block-entity settings packet for a handheld item. */
final class CreateGlueDial {
    private final Screen board;
    private final Method closest, value;
    private final Vec2[] positions;

    static CreateGlueDial open(Minecraft mc, Component title, int last, int initial,
                               Function<Integer, Component> label) {
        if (!ModList.get().isLoaded("create")) return null;
        try {
            return new CreateGlueDial(mc, title, last, initial, label);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            unavailable(e);
            return null;
        }
    }

    static void unavailable(Throwable e) {
        LogUtils.getLogger().warn("Create value board unavailable, using standalone glue dial", e);
    }

    private CreateGlueDial(Minecraft mc, Component title, int last, int initial,
                           Function<Integer, Component> label) throws ReflectiveOperationException {
        String prefix = "com.simibubi.create.foundation.blockEntity.behaviour.ValueSettings";
        var view = Class.forName(prefix + "Screen");
        var model = Class.forName(prefix + "Board");
        var setting = Class.forName(prefix + "Behaviour$ValueSettings");
        var formatter = Class.forName(prefix + "Formatter");
        value = setting.getMethod("value");
        closest = view.getMethod("getClosestCoordinate", int.class, int.class);
        var coordinate = view.getMethod("getCoordinateOfValue", int.class, int.class);
        var format = formatter.getConstructor(Function.class).newInstance(
                (Function<Object, MutableComponent>) item -> label.apply(read(item)).copy());
        int width = mc.getWindow().getGuiScaledWidth();
        int interval = 5;
        // Leave room for the label and cursor even at maximum GUI scale.
        while (interval < last && (last + 1) * (last > 128 ? 1 : 2) + 4 * (last / interval + 1) > width - 60)
            interval += 5;
        var data = model.getConstructor(Component.class, int.class, int.class, List.class, formatter)
                .newInstance(title, last, interval, List.of(Component.literal("J")), format);
        var start = setting.getConstructor(int.class, int.class).newInstance(0, initial);
        board = (Screen) view.getConstructor(BlockPos.class, model, setting, Consumer.class, int.class)
                .newInstance(BlockPos.ZERO, data, start, (Consumer<Object>) ignored -> {}, 0);
        board.init(mc, width, mc.getWindow().getGuiScaledHeight());
        positions = new Vec2[last + 1];
        for (int i = 0; i <= last; i++) positions[i] = (Vec2) coordinate.invoke(board, 0, i);
    }

    private int read(Object item) {
        try {
            return (int) value.invoke(item);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    int at(int mx, int my) throws ReflectiveOperationException {
        return read(closest.invoke(board, mx, my));
    }

    void tick() { board.tick(); }
    Vec2 position(int index) { return positions[index]; }

    void draw(GuiGraphics g, int index, float partial) {
        Vec2 p = position(index);
        g.flush();
        float[] color = RenderSystem.getShaderColor().clone();
        try {
            RenderSystem.setShaderColor(.88f, .59f, 2.5f, 1);
            board.render(g, Math.round(p.x), Math.round(p.y), partial);
            g.flush();
        } finally {
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
        }
    }
}
