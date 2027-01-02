package io.github.omegau371.trueimpact.glue;

import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import io.github.omegau371.trueimpact.storage.GlueStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** The client only draws. Both the quote and the transaction run on the level thread. */
@EventBusSubscriber(modid = "true_impact")
public final class GlueTool {
    private static final Direction[] POSITIVE = {Direction.EAST, Direction.UP, Direction.SOUTH};
    private static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Editor> EDITORS = new WeakHashMap<>();
    private static final int QUOTE_AGE = 120;
    private GlueTool() {}

    /** Editing the off-hand tube must not take ownership of a main-hand selection. */
    private static class Held {
        final InteractionHand hand;
        final ItemStack stack;
        final int slot;
        final boolean creative;
        final ResourceLocation dimension;

        Held(ServerPlayer player, InteractionHand hand) {
            this.hand = hand;
            stack = player.getItemInHand(hand);
            slot = player.getInventory().selected;
            creative = player.isCreative();
            dimension = player.level().dimension().location();
        }

        boolean valid(ServerPlayer player) {
            return slot == player.getInventory().selected && stack == player.getItemInHand(hand)
                    && creative == player.isCreative() && dimension.equals(player.level().dimension().location())
                    && usable(player, hand);
        }
    }

    record RuleEdit(GlueRule original, GlueSettings.Range range, long until) {
        boolean accepts(GlueRule live, GlueRule next, GlueSettings.Range current, long now) {
            return now <= until && original.equals(live) && range.equals(current)
                    && (range.contains(next) || original.unlimited() == next.unlimited()
                    && original.joules() == next.joules());
        }
    }

    private record Editor(Held tube, RuleEdit edit) {}

    private static final class Session extends Held {
        BlockPos anchor;
        Direction anchorFace;
        boolean confirmed;
        UUID owner;
        BlockPos target;
        GluePlan quote;
        long quotedAt;
        boolean busy;
        long written = Long.MIN_VALUE;
        GlueView sent;
        long sentAt;
        List<GlueStore.Seam> nearby = List.of();
        long refreshNearby;
        Sweep sweep;

        Session(ServerPlayer player, InteractionHand hand) {
            super(player, hand);
        }

        boolean applying() {
            return sweep != null && sweep.applying;
        }

        void finish(boolean success) {
            confirmed = success && anchor != null;
            anchor = target = null;
            anchorFace = null;
            owner = null;
            quote = null;
            sweep = null;
            sent = null;
            refreshNearby = 0;
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SESSIONS.remove(player);
            EDITORS.remove(player);
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        SESSIONS.clear();
        EDITORS.clear();
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!EDITORS.isEmpty()) editor(player);
        var s = current(player);
        InteractionHand hand;
        if (s != null && s.anchor != null) hand = s.hand;
        else if (usable(player, InteractionHand.MAIN_HAND)) hand = InteractionHand.MAIN_HAND;
        else if (usable(player, InteractionHand.OFF_HAND)) hand = InteractionHand.OFF_HAND;
        else return;
        if (s == null || s.hand != hand) s = session(player, hand);
        if (s == null || s.busy) return;
        if (s.applying()) {
            advance(player, s);
            return;
        }
        if (s.sent != null && player.tickCount % 3 != 0 && (s.sweep == null || s.sweep.finished)) return;
        // Sable's level clip returns the same plot coordinates as a vanilla use-on packet.
        var hit = player.pick(Math.min(player.blockInteractionRange(), 32), 1, false);
        preview(player, hand, hit instanceof BlockHitResult block ? block : null);
    }

    private static boolean usable(ServerPlayer player, InteractionHand hand) {
        int tube = GlueContent.kind(player.getItemInHand(hand));
        return tube >= 0 && GluePlan.allowed(tube, player.isCreative()) && player.isAlive()
                && !player.isSpectator() && player.getAbilities().mayBuild;
    }

    private static Session current(ServerPlayer player) {
        var s = SESSIONS.get(player);
        if (s != null && !s.valid(player)) {
            SESSIONS.remove(player);
            if (s.applying()) feedback(player, "stopped", s.sweep.written);
            return null;
        }
        return s;
    }

    private static Session session(ServerPlayer player, InteractionHand hand) {
        var s = current(player);
        if (s != null && s.hand != hand && (s.busy || s.anchor != null
                || s.written == player.serverLevel().getGameTime())) return null;
        if (s == null || s.hand != hand) {
            s = new Session(player, hand);
            SESSIONS.put(player, s);
        }
        return s;
    }

    public static void cancel(ServerPlayer player) {
        var s = current(player);
        if (s != null) cancel(player, s.hand);
    }

    public static void cancel(ServerPlayer player, InteractionHand hand) {
        var s = current(player);
        if (s == null || s.hand != hand || s.busy) return;
        SESSIONS.remove(player);
        if (s.applying() && s.sweep.written > 0) feedback(player, "stopped", s.sweep.written);
    }

    private static Editor editor(ServerPlayer player) {
        var editor = EDITORS.get(player);
        if (editor != null && (!editor.tube.valid(player)
                || player.serverLevel().getGameTime() > editor.edit.until())) {
            EDITORS.remove(player);
            return null;
        }
        return editor;
    }

    static void edit(ServerPlayer player, GlueSettings edit) {
        var hand = edit.hand();
        var active = editor(player);
        var stack = player.getItemInHand(hand);
        if (!player.isCreative() || !usable(player, hand) || GlueContent.kind(stack) != 3
                || player.getInventory().selected != edit.slot()) {
            if (edit.action() == GlueSettings.BEGIN || edit.action() == GlueSettings.SAVE) feedback(player, "denied");
            return;
        }
        if (edit.action() == GlueSettings.CANCEL_BOX) {
            cancel(player, hand);
            return;
        }
        if (active != null && active.tube.hand != hand) return;
        if (edit.action() == GlueSettings.CANCEL_EDIT) {
            EDITORS.remove(player);
            return;
        }
        if (edit.action() != GlueSettings.BEGIN && edit.action() != GlueSettings.SAVE) return;
        // A save consumes its matching begin exactly once, including failed validation.
        EDITORS.remove(player);
        var s = current(player);
        if (s != null && (s.busy || s.applying())) {
            feedback(player, "applying");
            return;
        }
        if (!GlueRule.valid(edit.unlimited(), edit.joules(), edit.mask())) return;
        var rule = new GlueRule(edit.unlimited(), edit.joules(), edit.mask());
        var range = GlueSettings.range();
        var live = GlueSettings.read(stack);
        long now = player.serverLevel().getGameTime();
        if (edit.min() != range.min() || edit.max() != range.max()) {
            feedback(player, "stale");
            return;
        }
        if (edit.action() == GlueSettings.BEGIN) {
            if (rule.equals(live)) EDITORS.put(player, new Editor(new Held(player, hand),
                    new RuleEdit(live, range, now + 20 * 300)));
            else feedback(player, "stale");
            return;
        }
        if (active == null || !active.edit.accepts(live, rule, range, now)) {
            feedback(player, "stale");
            return;
        }
        GlueSettings.store(stack, rule);
        player.inventoryMenu.broadcastChanges();
        if (s != null && s.hand == hand && !rule.equals(live)) {
            s.quote = null;
            s.sweep = null;
            s.sent = null;
        }
    }

    private static String feedback(ServerPlayer player, String status, Object... args) {
        // Plan.status() also returns "empty" for a valid selection with nothing to change.
        if (!status.equals("empty"))
            player.displayClientMessage(Component.translatable("message.true_impact.glue." + status, args), true);
        return status;
    }

    private static UUID owner(ServerLevel level, BlockPos pos) {
        return DistInfo.isSableLoaded() ? SableOwner.get(level, pos) : null;
    }

    private static final class SableOwner {
        static UUID get(ServerLevel level, BlockPos pos) {
            var body = DamageBodies.containing(level, pos);
            return body == null ? null : DamageBodies.id(body);
        }
    }

    private static boolean editable(ServerPlayer player, BlockPos pos, ItemStack stack) {
        var level = player.serverLevel();
        if (!GlueContact.loaded(level, pos)) return false;
        var world = BlockPos.containing(GlueContact.worldCenter(level, pos));
        return level.mayInteract(player, world) && player.mayUseItemAt(pos, Direction.UP, stack);
    }

    private static boolean reachable(ServerPlayer player, BlockHitResult hit, ItemStack stack) {
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return false;
        var pos = hit.getBlockPos();
        var level = player.serverLevel();
        double reach = Math.min(32, player.blockInteractionRange()) + 1.85; // vanilla tolerance plus centre offset
        return hit.getLocation().distanceToSqr(Vec3.atCenterOf(pos)) <= 1.01
                && editable(player, pos, stack) && !level.getBlockState(pos).isAir()
                && player.getEyePosition().distanceToSqr(GlueContact.worldCenter(level, pos)) <= reach * reach;
    }

    /** The same edge can be hit from either block. Always return its positive-axis key. */
    private static GluePlan.Face aimed(ServerLevel level, BlockHitResult hit) {
        if (!GlueStore.any(level)) return null;
        var pos = hit.getBlockPos();
        var local = hit.getLocation().subtract(Vec3.atCenterOf(pos));
        double closest = 3.0 / 16;
        GluePlan.Face best = null;
        for (var dir : Direction.values()) {
            if (dir.getAxis() == hit.getDirection().getAxis()) continue;
            double distance = Math.abs(0.5 - local.dot(Vec3.atLowerCornerOf(dir.getNormal())));
            if (distance > closest || !GlueContact.touches(level, pos, dir)) continue;
            int old = GlueStore.get(level, pos, dir);
            if (old == 0) continue;
            boolean positive = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            best = face(level, positive ? pos : pos.relative(dir), positive ? dir : dir.getOpposite(), old);
            closest = distance;
        }
        return best;
    }

    private static GluePlan.Face face(ServerLevel level, BlockPos pos, Direction dir, int old) {
        return new GluePlan.Face(pos.asLong(), dir.get3DDataValue(), old, Block.getId(level.getBlockState(pos)),
                Block.getId(level.getBlockState(pos.relative(dir))), old == 3 ? GlueStore.rule(level, pos, dir) : GlueRule.DEFAULT);
    }

    private static GluePlan plan(ServerPlayer player, Session s, boolean replace, List<GluePlan.Face> contacts) {
        return new GluePlan(GlueContent.kind(s.stack), player.isCreative(), replace,
                s.stack.getMaxDamage() - s.stack.getDamageValue(), contacts,
                GlueContent.kind(s.stack) == 3 ? GlueSettings.read(s.stack) : GlueRule.DEFAULT);
    }

    private static boolean replace(ServerPlayer player, Session s) {
        int kind = GlueContent.kind(s.stack);
        return kind == 0 || kind == 3 || player.isShiftKeyDown();
    }

    private static boolean collect(ServerPlayer player, Session s, BlockPos pos, BlockPos max,
                                   List<GluePlan.Face> contacts) {
        var level = player.serverLevel();
        if (!GlueContact.loaded(level, pos) || !Objects.equals(s.owner, owner(level, pos))) return false;
        if (level.getBlockState(pos).isAir()) return true;
        if (!editable(player, pos, s.stack)) return false;
        for (var face : POSITIVE) {
            if (pos.get(face.getAxis()) == max.get(face.getAxis()) || !GlueContact.touches(level, pos, face)) continue;
            var other = pos.relative(face);
            if (!Objects.equals(s.owner, owner(level, other)) || !editable(player, other, s.stack)) return false;
            contacts.add(face(level, pos, face, GlueStore.get(level, pos, face)));
        }
        return true;
    }

    /** Visit each internal positive face once. Never use a bounding box iterator until its size is checked. */
    private static String quote(ServerPlayer player, Session s, BlockPos end) {
        var level = player.serverLevel();
        var start = s.anchor;
        s.target = end;
        s.quote = null;
        s.sweep = null;
        if (!GlueView.fits(GlueContent.kind(s.stack), start, end)) return "large";
        if (!Objects.equals(s.owner, owner(level, start)) || !Objects.equals(s.owner, owner(level, end))
                || !editable(player, start, s.stack) || level.getBlockState(start).isAir()) return "denied";
        var max = BlockPos.max(start, end);
        var contacts = new ArrayList<GluePlan.Face>();
        for (var pos : BlockPos.betweenClosed(start, end)) {
            if (!collect(player, s, pos, max, contacts)) return "denied";
        }
        s.quote = plan(player, s, replace(player, s), contacts);
        s.quotedAt = level.getGameTime();
        return s.quote.status();
    }

    /** Large creative boxes are streamed twice. Keep just a fixed-size receipt per batch
     * and recheck both endpoints, permissions, coatings and the rule before each write. */
    private static final class Sweep {
        final List<byte[]> receipts = new ArrayList<>();
        final BlockPos min, max;
        final GlueRule rule;
        BlockPos cursor;
        int added, replaced, skipped, batch, written;
        boolean finished, applying;
        long scannedAt = Long.MIN_VALUE;

        Sweep(BlockPos start, BlockPos end, GlueRule rule) {
            min = BlockPos.min(start, end);
            max = BlockPos.max(start, end);
            cursor = min;
            this.rule = rule;
        }

        GluePlan next(ServerPlayer player, Session s) {
            var contacts = new ArrayList<GluePlan.Face>();
            for (int i = 0; i < 512 && cursor != null; i++) {
                if (!collect(player, s, cursor, max, contacts)) return null;
                if (cursor.getX() < max.getX()) cursor = cursor.east();
                else if (cursor.getZ() < max.getZ()) cursor = new BlockPos(min.getX(), cursor.getY(), cursor.getZ() + 1);
                else if (cursor.getY() < max.getY()) cursor = new BlockPos(min.getX(), cursor.getY() + 1, min.getZ());
                else cursor = null;
            }
            return plan(player, s, true, contacts);
        }
    }

    private static boolean validBox(ServerPlayer player, Session s, BlockPos end) {
        var level = player.serverLevel();
        return player.isCreative() && editable(player, s.anchor, s.stack) && editable(player, end, s.stack)
                && Objects.equals(s.owner, owner(level, s.anchor)) && Objects.equals(s.owner, owner(level, end))
                && !level.getBlockState(s.anchor).isAir() && !level.getBlockState(end).isAir();
    }

    private static String scan(ServerPlayer player, Session s, BlockPos end) {
        var level = player.serverLevel();
        if (!validBox(player, s, end)) return "denied";
        var rule = GlueSettings.read(s.stack);
        if (s.sweep == null || !end.equals(s.target) || !s.sweep.rule.equals(rule)
                || s.sweep.finished && level.getGameTime() - s.quotedAt > QUOTE_AGE) {
            s.target = end.immutable();
            s.quote = null;
            s.sweep = new Sweep(s.anchor, end, rule);
        }
        var sweep = s.sweep;
        if (!sweep.finished) {
            if (sweep.scannedAt == level.getGameTime()) return "scanning";
            sweep.scannedAt = level.getGameTime();
            var part = sweep.next(player, s);
            if (part == null) {
                s.sweep = null;
                return "denied";
            }
            var counts = part.counts();
            sweep.receipts.add(part.receipt());
            sweep.added += counts.added();
            sweep.replaced += counts.replaced();
            sweep.skipped += counts.skipped();
            if (sweep.cursor != null) return "scanning";
            sweep.finished = true;
            s.quotedAt = level.getGameTime();
        }
        return sweep.added + sweep.replaced > 0 ? "ready" : "empty";
    }

    private static void advance(ServerPlayer player, Session s) {
        var sweep = s.sweep;
        var part = validBox(player, s, s.target) && GlueSettings.range().contains(sweep.rule)
                && sweep.rule.equals(GlueSettings.read(s.stack)) ? sweep.next(player, s) : null;
        if (part == null || !Arrays.equals(sweep.receipts.get(sweep.batch++), part.receipt())
                || !write(player, s, part)) {
            feedback(player, "stopped", sweep.written);
            s.finish(false);
            return;
        }
        sweep.written += part.counts().changes();
        if (sweep.cursor == null) s.finish(true);
    }

    public static String preview(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        if (!usable(player, hand)) return "denied";
        var s = session(player, hand);
        if (s == null || s.busy || s.applying()) return "busy";
        var level = player.serverLevel();
        long now = level.getGameTime();
        var status = "idle";
        boolean replace = replace(player, s);
        GluePlan.Face aim = null;
        GluePlan shown = null;
        if (reachable(player, hit, s.stack)) {
            var pos = hit.getBlockPos();
            if (s.anchor == null) {
                aim = aimed(level, hit);
                if (aim != null) {
                    status = aim.previous() == 3 && !player.isCreative() ? "denied" : "single";
                    shown = plan(player, s, true, List.of(aim));
                }
            } else if (GlueView.fits(GlueContent.kind(s.stack), s.anchor, pos) && GlueView.batched(s.anchor, pos)) {
                status = scan(player, s, pos);
            } else {
                // A neighbour may change shape without moving the cursor. Confirmation always recomputes.
                var old = s.quote;
                if (old != null && pos.equals(s.target) && old.replace() == replace && now - s.quotedAt < 15) {
                    status = old.status();
                } else {
                    status = quote(player, s, pos);
                    if (!Objects.equals(old, s.quote)) s.sent = null;
                }
                shown = s.quote;
            }
        }
        if (status.equals("scanning") && s.sent != null && s.sent.status().equals(status) && now - s.sentAt < 10) return status;
        if (s.anchor == null && now >= s.refreshNearby) {
            s.nearby = GlueStore.any(level) ? GlueStore.nearby(level, player.getEyePosition(), 12, GlueView.NEARBY) : List.of();
            s.refreshNearby = now + 9;
        }
        var marks = new ArrayList<GlueView.Mark>();
        if (s.anchor == null) for (var seam : s.nearby)
            marks.add(new GlueView.Mark(seam.pos(), seam.face(), seam.kind(), false));
        var totals = new GluePlan.Counts(0, 0, 0, 0);
        if (s.sweep != null && s.sweep.finished && status.equals("ready"))
            totals = new GluePlan.Counts(s.sweep.added, s.sweep.replaced, s.sweep.skipped, 0);
        if (shown != null) {
            totals = shown.counts();
            if (s.anchor == null) for (var face : shown.contacts()) {
                if (shown.changes(face)) marks.add(new GlueView.Mark(BlockPos.of(face.pos()),
                        Direction.from3DDataValue(face.direction()), shown.tube(), true));
            }
        }
        // Only an accepted box triggers Create's short confirmation outline. The
        // nearby seams alone cannot distinguish repainting from cancelling.
        var view = new GlueView(s.dimension, GlueContent.kind(s.stack), s.anchor, replace,
                aim == null ? GlueView.encodeFace(s.anchorFace) : aim.previous(),
                s.confirmed ? "applied" : status, totals.added(), totals.replaced(), totals.skipped(), totals.cost(), marks);
        s.confirmed = false;
        if (!view.equals(s.sent) || now - s.sentAt >= 30) {
            s.sent = view;
            s.sentAt = now;
            if (player.connection != null && NetworkRegistry.hasChannel(player.connection, GlueView.TYPE.id())) {
                PacketDistributor.sendToPlayer(player, view);
            }
        }
        return status;
    }

    public static String click(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        if (!usable(player, hand)) return feedback(player, "denied");
        var s = session(player, hand);
        var level = player.serverLevel();
        if (s == null || s.busy || s.written == level.getGameTime() || s.applying()) return "busy";
        if (GlueContent.kind(s.stack) == 3 && !GlueSettings.range().contains(GlueSettings.read(s.stack)))
            return feedback(player, "stale");
        if (!reachable(player, hit, s.stack)) return feedback(player, "denied");
        EDITORS.remove(player);
        s.busy = true;
        try {
            var pos = hit.getBlockPos();
            if (s.anchor == null) {
                var edge = aimed(level, hit);
                if (edge == null) {
                    s.anchor = pos.immutable();
                    s.anchorFace = hit.getDirection();
                    s.confirmed = false;
                    s.owner = owner(level, pos);
                    return GlueContent.kind(s.stack) == 3 ? "creative_start" : "started";
                }
                var first = BlockPos.of(edge.pos());
                var second = first.relative(Direction.from3DDataValue(edge.direction()));
                if (!editable(player, first, s.stack) || !editable(player, second, s.stack)
                        || edge.previous() == 3 && !player.isCreative()) return feedback(player, "denied");
                return apply(player, s, plan(player, s, true, List.of(edge)));
            }
            var previous = s.quote;
            boolean sameTarget = pos.equals(s.target) && level.getGameTime() - s.quotedAt <= QUOTE_AGE;
            if (GlueView.fits(GlueContent.kind(s.stack), s.anchor, pos) && GlueView.batched(s.anchor, pos)) {
                // Only preview may advance a scan. A click cannot finish the last batch
                // and accept a quote that the player has never seen.
                var sweep = s.sweep;
                if (!validBox(player, s, pos)) return feedback(player, "denied");
                if (sweep == null || !pos.equals(s.target) || !sweep.finished) return feedback(player, "scanning");
                if (!sameTarget || !sweep.rule.equals(GlueSettings.read(s.stack))) return feedback(player, "changed");
                if (sweep.added == 0 && sweep.replaced == 0) return "empty";
                if (s.sent == null || !s.sent.status().equals("ready")) return feedback(player, "changed");
                sweep.applying = true;
                sweep.cursor = sweep.min;
                return "applying";
            }
            var status = quote(player, s, pos);
            if (!status.equals("ready")) return feedback(player, status);
            if (!sameTarget || !s.quote.equals(previous)) return feedback(player, "changed");
            return apply(player, s, s.quote);
        } finally {
            s.busy = false;
            s.sent = null;
        }
    }

    private static String apply(ServerPlayer player, Session s, GluePlan plan) {
        var status = plan.status();
        if (!status.equals("ready")) return feedback(player, status);
        if (!write(player, s, plan)) return feedback(player, "changed");
        s.finish(true);
        return "applied";
    }

    private static boolean write(ServerPlayer player, Session s, GluePlan plan) {
        var totals = plan.counts();
        var level = player.serverLevel();
        var done = new ArrayList<GluePlan.Face>(totals.changes());
        boolean committed = false;
        try {
            for (var face : plan.contacts()) {
                if (!plan.changes(face)) continue;
                if (!GlueStore.set(level, BlockPos.of(face.pos()), Direction.from3DDataValue(face.direction()), plan.tube(), plan.rule()))
                    return false;
                done.add(face);
            }
            if (totals.cost() > 0) {
                // A single confirmed application spends one charge, independent of its area.
                if (totals.cost() == plan.remaining()) player.setItemInHand(s.hand, GlueContent.emptyTube());
                else s.stack.setDamageValue(s.stack.getDamageValue() + totals.cost());
            }
            committed = true;
        } finally {
            if (!committed) {
                for (var face : done) GlueStore.set(level, BlockPos.of(face.pos()),
                        Direction.from3DDataValue(face.direction()), face.previous(), face.previousRule());
            }
        }
        s.written = level.getGameTime();
        return true;
    }
}
