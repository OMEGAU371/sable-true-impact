package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.glue.GlueSettings;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Hold to adjust the energy limit, or explicitly confirm the damage types. */
final class CreativeGlueScreen extends Screen {
    private final CreativeGlueInput.Hold hold;
    private final GlueDial dial;
    private GlueTypePanel panel;
    private CreateGlueDial board;
    private int index, left, right;
    private boolean focused, closed, reset;
    int mask;

    static Component tr(String key, Object... args) {
        return Component.translatable("screen.true_impact.glue." + key, args);
    }

    CreativeGlueScreen(CreativeGlueInput.Hold hold) {
        super(tr(hold.advanced() ? "types" : "energy"));
        this.hold = hold;
        dial = new GlueDial(hold.range().min(), hold.range().max());
        mask = hold.rule().mask();
        index = -1;
        if (!hold.rule().unlimited()) {
            index = 0;
            for (int i = 1; i < dial.ticks.size(); i++) {
                if (Math.abs(dial.ticks.get(i).joules() - hold.rule().joules())
                        < Math.abs(dial.ticks.get(index).joules() - hold.rule().joules())) index = i;
            }
        }
    }

    @Override protected void init() {
        focused = minecraft.isWindowActive();
        if (hold.advanced()) {
            panel = new GlueTypePanel(this);
            panel.init();
            return;
        }
        int span = Math.min(196, width / 2 - 48);
        left = width / 2 - span + 32;
        right = width / 2 + span - 6;
        if (enabled()) board = CreateGlueDial.open(minecraft, title, dial.ticks.size(), index + 1,
                i -> label(i - 1));
        if (board == null) pointCursor();
    }

    void add(AbstractWidget widget) { addWidget(widget); }
    void reset() {
        reset = true;
        index = -1;
        mask = GlueRule.ALL;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        if (!hold.valid(minecraft) || focused && !minecraft.isWindowActive()) {
            onClose();
            return;
        }
        if (minecraft.isWindowActive()) focused = true;
        if (board != null) board.tick();
    }

    private boolean enabled() { return (mask & GlueRule.IMPULSES) != 0; }

    private long joules(int i) {
        if (hold.advanced() && !reset) return hold.rule().joules();
        return i < 0 ? 0 : dial.ticks.get(i).joules();
    }

    void save() {
        if (closed || mask == 0) return;
        if (hold.valid(minecraft) && (!focused || minecraft.isWindowActive()) && (hold.advanced() || enabled())) {
            hold.send(GlueSettings.SAVE, new GlueRule(index < 0, joules(index), mask));
            closed = true;
        }
        onClose();
    }

    @Override public void removed() {
        if (!closed && minecraft.getConnection() != null && minecraft.player != null
                && minecraft.player.getItemInHand(hold.hand()) == hold.stack()) {
            hold.send(GlueSettings.CANCEL_EDIT, hold.rule());
        }
        closed = true;
    }

    private int x(GlueDial.Tick tick) { return left + (int) Math.round(tick.position() * (right - left)); }
    private int cursor() { return index < 0 ? left - 46 : x(dial.ticks.get(index)); }

    private void pointCursor() {
        if (!focused) return;
        var window = minecraft.getWindow();
        var pos = board == null ? null : board.position(index + 1);
        GLFW.glfwSetCursorPos(window.getWindow(),
                (pos == null ? cursor() : pos.x) * (double) window.getScreenWidth() / width,
                (pos == null ? height / 2 : pos.y) * (double) window.getScreenHeight() / height);
    }

    @Override public void mouseMoved(double x, double y) {
        if (hold.advanced() || !enabled()) return;
        if (board != null) {
            try {
                index = board.at((int) x, (int) y) - 1;
                return;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                CreateGlueDial.unavailable(e);
                board = null;
            }
        }
        index = x < left - 23 ? -1 : dial.closest((x - left) / (right - left), hasShiftDown());
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (hold.advanced() || !enabled() || vertical == 0) return false;
        index = dial.next(index, vertical > 0 ? -1 : 1, hasShiftDown());
        pointCursor();
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (!hold.advanced() && minecraft.options.keyUse.matchesMouse(button)) {
            save();
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (!hold.advanced() && enabled() && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            index = dial.next(index, key == GLFW.GLFW_KEY_LEFT ? -1 : 1, hasShiftDown());
            pointCursor();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean keyReleased(int key, int scan, int mods) {
        if (!hold.advanced() && minecraft.options.keyUse.matches(key, scan)) {
            save();
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, hold.advanced() ? 0x730e0817 : 0x400c0517);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (board != null) {
            try {
                board.draw(g, index + 1, partial);
                return;
            } catch (LinkageError | RuntimeException e) {
                CreateGlueDial.unavailable(e);
                board = null;
            }
        }
        renderBackground(g, mx, my, partial);
        if (panel != null) panel.render(g, mx, my, partial);
        else strip(g);
    }

    boolean showInfinity() { return enabled() && index < 0; }

    Component summary() {
        if (mask == 0) return tr("empty");
        return enabled() ? label(index) : tr("off");
    }

    private Component label(int i) {
        if (i < 0) return tr(mask == GlueRule.ALL ? "full" : "unlimited");
        return Component.literal(String.format(Locale.ROOT, "%,d J", joules(i)));
    }

    // No hard dependency on Create. The same scale and packet work on a standalone client.
    private void strip(GuiGraphics g) {
        int cy = height / 2, cx = width / 2, start = left - 28, stop = right + 28;
        g.drawCenteredString(font, title, cx, cy - 24, 0xffffedff);
        g.fill(start - 1, cy - 10, stop + 1, cy + 10, 0xff241331);
        g.fill(start, cy - 9, stop, cy + 9, 0xffce8deb);
        g.fill(start + 2, cy - 7, stop - 2, cy + 7, 0xff201128);
        if (enabled()) for (var tick : dial.ticks) {
            int w = tick.major() ? 2 : 0, h = tick.major() ? 5 : 3;
            g.fill(x(tick) - w, cy - h, x(tick) + w + 1, cy + h, 0xff684076);
            if (w != 0) g.fill(x(tick) - 1, cy - 4, x(tick) + 2, cy + 4, 0xff352043);
        }
        g.fill(left - 57, cy - 10, left - 35, cy + 10, 0xff241331);
        g.fill(left - 56, cy - 9, left - 36, cy + 9, index < 0 ? 0xffe2afff : 0xff815994);
        g.drawString(font, "∞", left - 46 - font.width("∞") / 2, cy - 4, 0xff241331, false);
        var text = summary();
        if (index >= 0 && enabled()) {
            int half = font.width(text) / 2 + 6;
            int center = Math.clamp(cursor(), start + half + 2, stop - half - 2);
            g.fill(center - half, cy - 8, center + half, cy + 8, 0xffdfadfa);
            g.fill(cursor() - 1, cy - 10, cursor() + 2, cy - 8, 0xffffedff);
            g.drawString(font, text, center - font.width(text) / 2, cy - 4, 0xff241331, false);
        } else g.drawCenteredString(font, text, cx, cy - 4, 0xffffedff);
        g.drawCenteredString(font, enabled() ? tr("release", minecraft.options.keyUse.getTranslatedKeyMessage())
                : tr("enable"), cx, cy + 17, 0xffffedff);
    }
}
