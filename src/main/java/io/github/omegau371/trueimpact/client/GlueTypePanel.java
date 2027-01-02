package io.github.omegau371.trueimpact.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static io.github.omegau371.trueimpact.client.CreativeGlueScreen.tr;

/** All controls use native texel dimensions. Only the hover rim extends beyond the hit box. */
final class GlueTypePanel {
    private record Image(ResourceLocation file, int w, int h) {
        Image(String name, int w, int h) {
            this(ResourceLocation.fromNamespaceAndPath("true_impact",
                    "textures/gui/creative_glue/" + name + ".png"), w, h);
        }
        void draw(GuiGraphics g, int x, int y) {
            g.blit(file, x, y, 0f, 0f, w, h, w, h);
        }

        // Keep corners and the two-texel check pattern at 1:1. The 20px hover
        // sprite includes a one-texel rim beyond the 18px hit box.
        void button(GuiGraphics g, int x, int y, int width) {
            int rim = (h - 18) / 2;
            x -= rim;
            y -= rim;
            int target = width + 2 * rim;
            if (target == w) {
                draw(g, x, y);
                return;
            }
            int edge = 3 + rim;
            for (int row = 0; row < 3; row++) {
                int v = row == 0 ? 0 : row == 1 ? edge : h - edge;
                int height = row == 1 ? h - 2 * edge : edge;
                g.blit(file, x, y + v, 0f, v, edge, height, w, h);
                g.blit(file, x + edge, y + v, (float) edge, v, target - 2 * edge, height, w, h);
                g.blit(file, x + target - edge, y + v, (float) (w - edge), v, edge, height, w, h);
            }
        }
    }
    private static final ResourceLocation SCHEDULE =
            ResourceLocation.fromNamespaceAndPath("create", "textures/gui/schedule.png");
    private static final String[] TYPES = {"direct","shear","shock","weight","detach"};
    private static final Image[] ICONS = {
            new Image("direct", 15, 15), new Image("shear", 16, 14), new Image("shock", 16, 14),
            new Image("weight", 14, 14), new Image("detach", 14, 14)};
    private static final Image OFF = new Image("check", 18, 18), ON = new Image("check_active", 18, 18);
    private static final Image NORMAL = new Image("button", 62, 18), HOVER = new Image("button_hover", 64, 20),
            DOWN = new Image("button_down", 62, 18), INFINITY = new Image("infinity", 15, 9);
    private static final int INK = 0xff281831, LILAC = 0xffdbb6f7;
    private static final int PANEL_WIDTH = 226;
    private static final Image CONFIRM = new Image("confirm", 10, 10);
    private final CreativeGlueScreen screen;
    private final List<AbstractButton> controls = new ArrayList<>();
    private final int x, y;
    private Action confirm;
    private final boolean nativePanel;

    GlueTypePanel(CreativeGlueScreen screen) {
        this.screen = screen;
        x = (screen.width - PANEL_WIDTH) / 2;
        y = screen.height / 2 - 110;
        nativePanel = Minecraft.getInstance().getResourceManager().getResource(SCHEDULE).isPresent();
    }

    void init() {
        for (int i = 0; i < TYPES.length; i++) controls.add(new Row(i));
        controls.add(new Action(57, tr("reset"), screen::reset, false));
        controls.add(new Action(126, Component.translatable("gui.cancel"), screen::onClose, false));
        confirm = new Action(201, Component.translatable("gui.done"), screen::save, true);
        controls.add(confirm);
        controls.forEach(screen::add);
    }

    private void frame(GuiGraphics g) {
        if (!nativePanel) {
            g.fill(x, y, x + PANEL_WIDTH, y + 220, 0xff170e21);
            g.fill(x + 1, y + 1, x + 225, y + 14, 0xffbe92e1);
            g.fill(x + 2, y + 15, x + 224, y + 190, 0xff30223d);
            g.fill(x + 1, y + 191, x + 225, y + 219, 0xffc8b6d6);
            return;
        }
        // Read the active resource pack directly. Only tint the three sections while drawing.
        try {
            g.setColor(.96f, .74f, 1.136f, 1);
            g.blit(SCHEDULE, x, y, 13, 0, PANEL_WIDTH, 15);
            g.setColor(.83f, .60f, 1.10f, 1);
            g.blit(SCHEDULE, x, y + 15, 13, 15, PANEL_WIDTH, 175);
            g.setColor(1.01f, .92f, 1.08f, 1);
            g.blit(SCHEDULE, x, y + 190, 13, 190, PANEL_WIDTH, 30);
            // Continue the blank footer across the schedule's item well.
            g.blit(SCHEDULE, x + 7, y + 195, 13 + 32, 195, 20, 20);
            // Extend the two straight bevels across the notch left by the schedule arrow.
            int edge = PANEL_WIDTH - 3;
            g.blit(SCHEDULE, x + edge, y + 197, 3, 8, 13 + edge, 196, 3, 1, 256, 256);
            g.blit(SCHEDULE, x + edge, y + 205, 3, 8, 13 + edge, 213, 3, 1, 256, 256);
        } finally {
            g.setColor(1, 1, 1, 1);
        }
    }

    private void separator(GuiGraphics g, int top) {
        g.fill(x + 13, y + top, x + 213, y + top + 1, 0xff1e0f2d);
        g.fill(x + 13, y + top + 1, x + 213, y + top + 2, 0xff634280);
    }

    void render(GuiGraphics g, int mx, int my, float partial) {
        frame(g);
        var font = Minecraft.getInstance().font;
        var title = screen.getTitle();
        g.drawString(font, title, x + PANEL_WIDTH / 2 - font.width(title) / 2, y + 4, INK, false);
        var summary = screen.summary();
        int right = x + 213 - font.width(summary);
        var caption = tr("impulses");
        int gap = right - (x + 13 + font.width(caption));
        if (gap > 5) g.drawString(font, caption, x + 13, y + 25, LILAC);
        if (screen.showInfinity() && (gap > 25 || gap <= 5)) INFINITY.draw(g, right - 19, y + 24);
        g.drawString(font, summary, right, y + 25, screen.mask == 0 ? 0xffffa197 : 0xfffff5ff);
        g.drawString(font, tr("independent"), x + 13, y + 122, LILAC);
        separator(g, 36);
        separator(g, 133);
        String count = Integer.bitCount(screen.mask) + "/" + TYPES.length;
        g.drawString(font, count, x + 28 - font.width(count) / 2, y + 201, INK, false);
        confirm.active = screen.mask != 0;
        for (var control : controls) control.render(g, mx, my, partial);
    }

    private final class Row extends AbstractButton {
        private final int i, bit;
        Row(int index) {
            super(GlueTypePanel.this.x + 9, GlueTypePanel.this.y + 40 + 24 * index + (index >= 3 ? 25 : 0),
                    208, 22, tr(TYPES[index]));
            i = index;
            bit = 1 << i;
            setTooltip(Tooltip.create(tr(TYPES[i] + ".tooltip")));
            setTooltipDelay(Duration.ofMillis(400));
        }
        @Override public void onPress() {
            screen.mask ^= bit;
            confirm.active = screen.mask != 0;
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            boolean enabled = (screen.mask & bit) != 0, hot = isHoveredOrFocused();
            if (hot) g.fill(getX(), getY(), getRight(), getBottom(), 0x407e55a8);
            var icon = ICONS[i];
            try {
                if (!enabled) g.setColor(.65f, .58f, .72f, 1);
                icon.draw(g, getX() + 4 + (16 - icon.w) / 2, getY() + (22 - icon.h) / 2);
            } finally {
                g.setColor(1, 1, 1, 1);
            }
            (enabled ? ON : OFF).draw(g, getRight() - 21, getY() + 2);
            var font = Minecraft.getInstance().font;
            int color = hot ? 0xffffffff : enabled ? 0xfff9f4ff : 0xffb4a8bf;
            if (font.width(getMessage()) <= getWidth() - 55)
                g.drawString(font, getMessage(), getX() + 28, getY() + 7, color);
            else renderScrollingString(g, font, getMessage(), getX() + 28, getY(),
                    getRight() - 27, getBottom(), color);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        @Override protected net.minecraft.network.chat.MutableComponent createNarrationMessage() {
            return getMessage().copy().append(" ").append(Component.translatable((screen.mask & bit) != 0 ? "options.on" : "options.off"));
        }
    }

    private final class Action extends AbstractButton {
        private final Runnable run;
        private final boolean apply;
        private boolean pressed;
        Action(int offset, Component label, Runnable run, boolean apply) {
            super(GlueTypePanel.this.x + offset, GlueTypePanel.this.y + 196, apply ? 18 : 62, 18, label);
            this.run = run;
            this.apply = apply;
            if (apply) setTooltip(Tooltip.create(label));
        }
        @Override public void onPress() { run.run(); }
        @Override public void onClick(double mx, double my) { pressed = true; }
        @Override public void onRelease(double mx, double my) {
            boolean commit = pressed && active && isMouseOver(mx, my);
            pressed = false;
            if (commit) onPress();
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            boolean hot = active && isHoveredOrFocused();
            int l = getX(), t = getY();
            var art = !hot ? NORMAL : pressed ? DOWN : HOVER;
            int shift = pressed && hot ? 1 : 0;
            if (apply) {
                try {
                    if (!active) g.setColor(.52f, .50f, .55f, 1);
                    art.button(g, l, t, getWidth());
                    CONFIRM.draw(g, l + (getWidth() - CONFIRM.w) / 2, t + (getHeight() - CONFIRM.h) / 2 + shift);
                } finally {
                    g.setColor(1, 1, 1, 1);
                }
                return;
            }
            art.button(g, l, t, getWidth());
            var font = Minecraft.getInstance().font;
            g.drawString(font, getMessage(), l + 31 - font.width(getMessage()) / 2,
                    t + 5 + shift, INK, false);
        }
    }
}
