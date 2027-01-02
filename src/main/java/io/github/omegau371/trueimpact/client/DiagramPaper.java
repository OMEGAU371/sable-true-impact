package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.network.DiagramSnapshot;
import io.github.omegau371.trueimpact.network.DiagramSnapshot.Face;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

/** Keep the 256 x 192 plot and the sliding note usable, including at the minimum GUI width. */
record DiagramPaper(int x, int y, int width, int height) {
    private static final int INK = 0xff433c34, FADED = 0xff706657, RULE = 0xffccbd9f;
    private static final int ALERT = 0xffab3025, TEAL = 0xff146863, PAPER = 0xfffbf4df;

    static DiagramPaper layout(Screen screen) {
        int edge = screen.width / 2 + 128, top = screen.height / 2 - 96;
        boolean note = DiagramBridge.noteOpen(screen);
        int margin = screen.width - edge;
        if (margin < 78 || note && top + 116 + 156 > screen.height - 3)
            return new DiagramPaper(screen.width / 2 - 112, screen.height - 51, 224, 48);
        int w = Math.clamp(margin - 16, 110, 126);
        return new DiagramPaper(Math.min(edge + 12, screen.width - w - 4),
                note ? top + 116 : top + (margin < w + 16 ? 33 : 10), w, 156);
    }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    static Component tr(String key, Object... args) {
        return Component.translatable("screen.true_impact.diagram." + key, args);
    }

    private static String label(String key) { return tr(key).getString(); }

    private static String stress(String key) {
        return Component.translatable("true_impact.stress." + key).getString();
    }

    static void tab(GuiGraphics g, int x, int y, boolean open, boolean hot) {
        int edge = hot || open ? TEAL : 0xff897b64;
        g.fill(x + 2, y + 2, x + 24, y + 28, 0x59000000);
        g.fill(x, y + 2, x + 24, y + 24, edge);
        g.fill(x + 2, y, x + 24, y + 26, edge);
        g.fill(x + 1, y + 3, x + 24, y + 23, PAPER);
        g.fill(x + 3, y + 1, x + 24, y + 25, PAPER);
        if (open || hot) g.fill(x + 1, y + 3, x + 4, y + 23, TEAL);
        g.fill(x + 6, y + 19, x + 20, y + 20, INK);
        g.fill(x + 7, y + 14, x + 10, y + 18, TEAL);
        g.fill(x + 11, y + 10, x + 14, y + 18, 0xffcf8625);
        g.fill(x + 15, y + 6, x + 18, y + 18, ALERT);
    }

    private static String pos(BlockPos p) {
        return "(" + p.getX() + "," + p.getY() + "," + p.getZ() + ")";
    }

    private static String percent(double ratio) {
        if (ratio > 1 && ratio < 1.0005) return ">100%";
        return number(ratio * 100) + "%";
    }

    private static String number(double n) {
        if (!Double.isFinite(n)) return "∞";
        if (n >= 1e5) return String.format(Locale.ROOT, "%.2g", n);
        long v = Math.round(n * 10);
        return v / 10 + "." + v % 10;
    }

    private static String failure(DiagramSnapshot data) {
        if (data.peak() == null) return label("no_load");
        String key = data.protectedPeak() ? "protected" : data.critical() < 0 ? "ground"
                : data.damageAllowed() && data.ratio() > 1 ? "first" : "peak";
        return label(key) + " " + pos(data.peak());
    }

    private static String material(Block block, Enum<?> group, int room) {
        String full = block.getName().getString();
        return Minecraft.getInstance().font.width(full) <= room ? full
                : label("material." + group.name().toLowerCase(Locale.ROOT));
    }

    private static String mode(Face face) {
        return stress(face.mode().name().toLowerCase(Locale.ROOT));
    }

    private static String energy(Face face) {
        return number(face.demandJ()) + " / " + number(face.capacityJ()) + " J";
    }

    private static void text(GuiGraphics g, String value, int x, int y, int w, int color) {
        var font = Minecraft.getInstance().font;
        int pixels = font.width(value);
        if (pixels <= w) {
            g.drawString(font, value, x, y, color, false);
        } else {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            float scale = (float) w / pixels;
            g.pose().scale(scale, scale, 1);
            g.drawString(font, value, 0, 0, color, false);
            g.pose().popPose();
        }
    }

    private static void row(GuiGraphics g, int x, int y, int width, String a, String b, int ink) {
        int right = Math.min(width / 2, Minecraft.getInstance().font.width(b));
        text(g, a, x, y, width - right - 4, INK);
        text(g, b, x + width - right, y, right, ink);
    }

    private static void scale(GuiGraphics g, int x, int y, int w, double ratio) {
        int mid = x + w * 2 / 5, warn = x + w * 16 / 25, limit = x + w * 4 / 5;
        g.fill(x, y, mid, y + 5, DiagramPage.color(0) | 0xff000000);
        g.fill(mid, y, warn, y + 5, DiagramPage.color(.5) | 0xff000000);
        g.fill(warn, y, limit, y + 5, DiagramPage.color(.8) | 0xff000000);
        g.fill(limit, y, x + w, y + 5, DiagramPage.color(2) | 0xff000000);
        for (int i = limit; i < x + w - 4; i += 5)
            for (int j = 0; j < 5; j++) g.fill(i + j, y + 4 - j, i + j + 1, y + 5 - j, 0xfff99772);
        int pin = x + (int) Math.round(Math.min(1, ratio / 1.25) * (w - 1));
        g.fill(pin - 2, y - 3, pin + 3, y - 2, INK);
        g.fill(pin - 1, y - 2, pin + 2, y - 1, INK);
        g.fill(pin, y - 1, pin + 1, y + 6, INK);
        text(g, "0", x, y + 8, 10, FADED);
        text(g, "50", mid - 5, y + 8, 14, FADED);
        text(g, "80", warn - 6, y + 8, 14, FADED);
        text(g, "100%", limit - 5, y + 8, 25, FADED);
    }

    void draw(GuiGraphics g, int mx, int my, String status, DiagramSnapshot data, DiagramSnapshot prior, int index) {
        boolean valid = data != null && data.status().equals(status);
        int bottom = y + (valid ? height : data == null ? 35 : 48);
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        try {
            g.fill(x + 2, y + 3, x + width + 2, bottom + 3, 0x60000000);
            g.fill(x, y + 1, x + width, bottom - 1, 0xff8c7c64);
            g.fill(x + 1, y, x + width - 1, bottom, 0xff8c7c64);
            g.fill(x + 1, y + 1, x + width - 1, bottom - 1, PAPER);
            g.fill(x + 3, y + 2, x + width - 3, y + 3, 0xfffffdf6);
            g.fill(x + 1, bottom - 4, x + width - 1, bottom - 1, RULE);
            if (!valid) {
                unavailable(g, data, status);
                return;
            }
            Face face = index < 0 ? null : data.faces().get(index);
            double ratio = face == null ? data.ratio() : face.ratio();
            int ink = ratio > 1 ? ALERT : ratio >= .8 ? 0xff9e5215 : TEAL;
            String peak = failure(data);
            if (index != data.critical()) peak += " " + percent(data.ratio());
            int left = x + 7, w = height == 48 ? 96 : width - 14;
            row(g, left, y + 7, w, label("load"), percent(ratio), ink);
            scale(g, left, y + 22, w, ratio);
            if (height == 48) {
                text(g, peak, left + 106, y + 7, 103, data.ratio() > 1 ? ALERT : INK);
                text(g, face != null ? mode(face) + "  " + label("glue." + face.glue()) : label("ground"),
                        left + 106, y + 20, 103, INK);
                text(g, footer(data), left + 106, y + 32, 103, FADED);
            } else {
                g.fill(left, y + 42, left + w, y + 43, RULE);
                text(g, peak, left, y + 47, w, data.ratio() > 1 ? ALERT : INK);
                if (face != null) {
                    row(g, left, y + 61, w, mode(face), label("glue." + face.glue()), FADED);
                    String a = pos(face.low()), b = pos(face.high());
                    var font = Minecraft.getInstance().font;
                    row(g, left, y + 74, w, material(face.lowBlock(), face.lowMaterial(), w - font.width(a) - 4), a, FADED);
                    row(g, left, y + 86, w, material(face.highBlock(), face.highMaterial(), w - font.width(b) - 4), b, FADED);
                    text(g, energy(face), left, y + 99, w, INK);
                } else {
                    text(g, label(data.peak() == null ? "no_load" : "ground_hint"), left, y + 65, w, FADED);
                }
                g.fill(left, y + 111, left + w, y + 112, RULE);
                if (prior != null && face != null) {
                    double before = prior.faces().get(index).ratio();
                    row(g, left, y + 116, w, "T " + prior.tick(), percent(before), FADED);
                }
                row(g, left, y + 128, w, "T " + data.tick(), percent(ratio), ink);
                text(g, footer(data), left, y + 140, w, FADED);
            }
            if (contains(mx, my)) tooltip(g, mx, my, data, prior, index);
        } finally {
            g.pose().popPose();
        }
    }

    private static String footer(DiagramSnapshot data) {
        if (data.unsupported() > 0) return tr("excluded", data.unsupported()).getString();
        return tr(data.damageAllowed() ? "summary" : "preview", data.faces().size(), data.supports()).getString();
    }

    private void unavailable(GuiGraphics g, DiagramSnapshot data, String status) {
        String why = switch (status) {
            case "waiting", "stale", "denied" -> label(status);
            default -> stress(status);
        };
        text(g, label("load"), x + 7, y + 7, width - 14, FADED);
        text(g, why, x + 7, y + 19, width - 14, INK);
        if (data != null) text(g, tr("old", data.tick(), percent(data.ratio())).getString(),
                x + 7, y + 32, width - 14, FADED);
    }

    private static void tooltip(GuiGraphics g, int mx, int my, DiagramSnapshot data, DiagramSnapshot prior, int index) {
        var lines = new ArrayList<Component>();
        lines.add(tr("how"));
        lines.add(Component.literal(failure(data) + "  " + percent(data.ratio())));
        if (index >= 0) {
            Face face = data.faces().get(index);
            lines.add(face.lowBlock().getName().copy().append(" " + pos(face.low())));
            lines.add(face.highBlock().getName().copy().append(" " + pos(face.high())));
            lines.add(Component.literal(mode(face) + "  " + energy(face)));
            if (prior != null) lines.add(Component.literal("T " + prior.tick() + "  "
                    + percent(prior.faces().get(index).ratio()) + " → T " + data.tick() + "  " + percent(face.ratio())));
        }
        lines.add(tr(data.damageAllowed() ? "estimate" : "disabled"));
        lines.add(tr("reset"));
        g.renderComponentTooltip(Minecraft.getInstance().font, lines, mx, my);
    }
}
