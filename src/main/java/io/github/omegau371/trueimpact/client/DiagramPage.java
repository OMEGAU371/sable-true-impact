package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.network.DiagramRequest;
import io.github.omegau371.trueimpact.network.DiagramSnapshot;
import io.github.omegau371.trueimpact.platform.DistInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** A tab on the existing screen. No GUI replacement and no changes to Simulated's saved config. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class DiagramPage {
    private static DiagramPage page;
    private static int nextSequence;
    private final Screen screen;
    private final DiagramBridge.Target target;
    private final ResourceLocation dimension;
    private final DiagramPoll poll;
    private DiagramSnapshot latest, previous;
    private int age, pinned = -1, pressed = -1;
    private double startX, startY;

    private DiagramPage(Screen screen, DiagramBridge.Target target, ResourceLocation dimension) {
        this.screen = screen;
        this.target = target;
        this.dimension = dimension;
        poll = new DiagramPoll(target.entityId(), target.body());
    }

    @SubscribeEvent
    static void init(ScreenEvent.Init.Post event) {
        var mc = Minecraft.getInstance();
        var screen = event.getScreen();
        if (mc.level == null || mc.getConnection() == null || !DistInfo.isDiagramLoaded()) return;
        var target = DiagramBridge.target(screen);
        if (target == null || !NetworkRegistry.hasChannel(mc.getConnection(), DiagramRequest.TYPE.id())
                || !NetworkRegistry.hasChannel(mc.getConnection(), DiagramSnapshot.TYPE.id())) return;
        event.addListener(new Tab(screen, target));
    }

    private static final class Tab extends AbstractButton {
        private final Screen screen;
        private final DiagramBridge.Target target;

        Tab(Screen screen, DiagramBridge.Target target) {
            super(screen.width / 2 - 151, screen.height / 2 + 41, 24, 26, DiagramPaper.tr("title"));
            this.screen = screen;
            this.target = target;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override public void onPress() {
            if (DiagramPage.active(screen)) {
                close();
                return;
            }
            var mc = Minecraft.getInstance();
            if (mc.screen != screen || mc.level == null || !target.equals(DiagramBridge.target(screen))) return;
            page = new DiagramPage(screen, target, mc.level.dimension().location());
            page.request();
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            DiagramPaper.tab(g, getX(), getY(), DiagramPage.active(screen), isHoveredOrFocused());
        }
    }

    private static void close() {
        page = null;
        DiagramBridge.clear();
    }

    @SubscribeEvent
    static void closing(ScreenEvent.Closing event) {
        if (active(event.getScreen())) close();
    }

    private void request() {
        poll.sent(age, ++nextSequence);
        PacketDistributor.sendToServer(new DiagramRequest(target.entityId(), target.body(), nextSequence, dimension));
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (page == null) return;
        var mc = Minecraft.getInstance();
        if (mc.screen != page.screen || mc.getConnection() == null || mc.level == null || mc.player == null
                || !mc.player.isAlive() || !page.dimension.equals(mc.level.dimension().location())
                || !page.target.equals(DiagramBridge.target(mc.screen))) {
            close();
            return;
        }
        if (page.poll.due(++page.age)) page.request();
    }

    public static void accept(DiagramSnapshot data) {
        var p = page;
        if (p == null || p.screen != Minecraft.getInstance().screen || !p.poll.receive(p.age, data.diagramId(),
                data.body(), data.sequence(), data.tick(), data.status())) return;
        if (!data.valid()) {
            if (data.status().equals("denied") || data.status().equals("missing")
                    || data.geometry() != 0 && p.latest != null && p.latest.geometry() != data.geometry()) {
                p.latest = p.previous = null;
                p.pinned = -1;
            }
            p.pressed = -1;
            DiagramBridge.clear();
            return;
        }
        p.previous = p.latest != null && data.geometry() == p.latest.geometry() ? p.latest : null;
        if (p.previous == null) {
            p.pinned = p.pressed = -1;
            DiagramBridge.clear();
        } else if (p.pinned >= 0 && !aligned(p.previous, data, p.pinned)) {
            p.pinned = -1;
        }
        p.latest = data;
    }

    private static boolean aligned(DiagramSnapshot older, DiagramSnapshot newer, int index) {
        return index < older.faces().size() && index < newer.faces().size()
                && older.faces().get(index).sameSeam(newer.faces().get(index));
    }

    public static boolean active(Screen screen) { return page != null && page.screen == screen; }

    public static String status(Screen screen) {
        return active(screen) ? page.poll.status(page.age) : "closed";
    }

    public static DiagramSnapshot snapshot(Screen screen) {
        return active(screen) && page.latest != null && page.latest.status().equals(status(screen)) ? page.latest : null;
    }

    public static int selected(Screen screen) {
        var data = snapshot(screen);
        return data == null ? -1 : page.pinned >= 0 ? page.pinned : data.critical();
    }

    public static int color(double ratio) {
        return ratio > 1 ? 0xc83e32 : ratio >= .8 ? 0xcf7524 : ratio >= .5 ? 0xd9ad36 : 0x258786;
    }

    @SubscribeEvent
    static void render(ScreenEvent.Render.Post event) {
        var screen = event.getScreen();
        if (!active(screen)) return;
        int hover = DiagramBridge.hovered(screen);
        var data = snapshot(screen);
        int index = data != null && hover >= 0 && hover < data.faces().size() ? hover : selected(screen);
        var older = page.previous;
        if (older != null && index >= 0 && (!aligned(older, data, index)
                || older.faces().get(index).mode() != data.faces().get(index).mode())) older = null;
        String state = DiagramBridge.incomplete(data) ? "incomplete" : status(screen);
        DiagramPaper.layout(screen).draw(event.getGuiGraphics(), event.getMouseX(), event.getMouseY(),
                state, page.latest, older, index);
    }

    @SubscribeEvent
    static void press(ScreenEvent.MouseButtonPressed.Pre event) {
        var screen = event.getScreen();
        if (!active(screen) || event.getButton() != 0) return;
        page.pressed = -1;
        double x = event.getMouseX(), y = event.getMouseY();
        if (snapshot(screen) != null && DiagramPaper.layout(screen).contains(x, y)) {
            page.pinned = -1;
            event.setCanceled(true);
        } else if (snapshot(screen) != null) {
            page.startX = x;
            page.startY = y;
            page.pressed = DiagramBridge.hovered(screen);
        }
    }

    // Do not consume model drags. Simulated uses them to create or update a magnified note.
    @SubscribeEvent
    static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        if (!active(event.getScreen()) || event.getButton() != 0) return;
        int hit = page.pressed;
        page.pressed = -1;
        if (hit >= 0 && snapshot(event.getScreen()) != null && hit < page.latest.faces().size()
                && hit == DiagramBridge.hovered(event.getScreen())
                && Math.hypot(event.getMouseX() - page.startX, event.getMouseY() - page.startY) < 3)
            page.pinned = hit;
    }
}
