package io.github.omegau371.trueimpact.glue;

import io.github.omegau371.trueimpact.platform.DistInfo;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import io.github.omegau371.trueimpact.storage.GlueStore;
import java.util.ArrayList;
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
    private static final int QUOTE_AGE = 120;
    private GlueTool() {}

    private static final class Session {
        final InteractionHand hand;
        final ItemStack stack;
        final ResourceLocation dimension;
        BlockPos anchor;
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

        Session(ServerPlayer player, InteractionHand hand) {
            this.hand = hand;
            stack = player.getItemInHand(hand);
            dimension = player.level().dimension().location();
        }

        boolean matches(ServerPlayer player, InteractionHand test) {
            return hand == test && stack == player.getItemInHand(test)
                    && dimension.equals(player.level().dimension().location());
        }

        void clear() {
            anchor = target = null;
            owner = null;
            quote = null;
            refreshNearby = 0;
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SESSIONS.remove(player);
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        SESSIONS.clear();
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        InteractionHand hand;
        if (usable(player, InteractionHand.MAIN_HAND)) hand = InteractionHand.MAIN_HAND;
        else if (usable(player, InteractionHand.OFF_HAND)) hand = InteractionHand.OFF_HAND;
        else {
            SESSIONS.remove(player);
            return;
        }
        var s = session(player, hand);
        if (s.sent != null && player.tickCount % 3 != 0) return;
        // Sable's level clip returns the same plot coordinates as a vanilla use-on packet.
        var hit = player.pick(Math.min(player.blockInteractionRange(), 32), 1, false);
        preview(player, hand, hit instanceof BlockHitResult block ? block : null);
    }

    private static boolean usable(ServerPlayer player, InteractionHand hand) {
        int tube = GlueContent.kind(player.getItemInHand(hand));
        return tube >= 0 && GluePlan.allowed(tube, player.isCreative()) && player.isAlive()
                && !player.isSpectator() && player.getAbilities().mayBuild;
    }

    private static Session session(ServerPlayer player, InteractionHand hand) {
        var s = SESSIONS.get(player);
        if (s == null || !s.matches(player, hand)) {
            s = new Session(player, hand);
            SESSIONS.put(player, s);
        }
        return s;
    }

    public static void cancel(ServerPlayer player) {
        var old = SESSIONS.remove(player);
        if (old != null && old.anchor != null) feedback(player, "cancelled");
    }

    private static String feedback(ServerPlayer player, String status, Object... args) {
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
                Block.getId(level.getBlockState(pos.relative(dir))));
    }

    private static GluePlan plan(ServerPlayer player, Session s, boolean replace, List<GluePlan.Face> contacts) {
        return new GluePlan(GlueContent.kind(s.stack), player.isCreative(), replace,
                s.stack.getMaxDamage() - s.stack.getDamageValue(), contacts);
    }

    /** Visit each internal positive face once. Never use a bounding box iterator until its size is checked. */
    private static String quote(ServerPlayer player, Session s, BlockPos end) {
        var level = player.serverLevel();
        var start = s.anchor;
        s.target = end;
        s.quote = null;
        if (!GluePlan.fits(Math.abs((long) start.getX() - end.getX()) + 1,
                Math.abs((long) start.getY() - end.getY()) + 1, Math.abs((long) start.getZ() - end.getZ()) + 1)) return "large";
        if (!Objects.equals(s.owner, owner(level, start)) || !Objects.equals(s.owner, owner(level, end))
                || !editable(player, start, s.stack) || level.getBlockState(start).isAir()) return "denied";
        var max = BlockPos.max(start, end);
        var contacts = new ArrayList<GluePlan.Face>();
        for (var pos : BlockPos.betweenClosed(start, end)) {
            if (!GlueContact.loaded(level, pos) || !Objects.equals(s.owner, owner(level, pos))) return "denied";
            if (level.getBlockState(pos).isAir()) continue;
            if (!editable(player, pos, s.stack)) return "denied";
            for (var face : POSITIVE) {
                if (pos.get(face.getAxis()) == max.get(face.getAxis()) || !GlueContact.touches(level, pos, face)) continue;
                contacts.add(face(level, pos, face, GlueStore.get(level, pos, face)));
            }
        }
        s.quote = plan(player, s, player.isShiftKeyDown() || GlueContent.kind(s.stack) == 0, contacts);
        s.quotedAt = level.getGameTime();
        return s.quote.status();
    }

    public static String preview(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        if (!usable(player, hand)) return "denied";
        var s = session(player, hand);
        if (s.busy) return "busy";
        var level = player.serverLevel();
        long now = level.getGameTime();
        var status = "idle";
        boolean replace = GlueContent.kind(s.stack) == 0 || player.isShiftKeyDown();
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
        if (now >= s.refreshNearby) {
            s.nearby = GlueStore.any(level) ? GlueStore.nearby(level, player.getEyePosition(), 12, GlueView.NEARBY) : List.of();
            s.refreshNearby = now + 9;
        }
        var marks = new ArrayList<GlueView.Mark>();
        for (var seam : s.nearby) marks.add(new GlueView.Mark(seam.pos(), seam.face(), seam.kind(), false));
        var totals = new GluePlan.Counts(0, 0, 0, 0);
        if (shown != null) {
            totals = shown.counts();
            for (var face : shown.contacts()) {
                if (shown.changes(face)) marks.add(new GlueView.Mark(BlockPos.of(face.pos()),
                        Direction.from3DDataValue(face.direction()), shown.tube(), true));
            }
        }
        var view = new GlueView(s.dimension, GlueContent.kind(s.stack), s.anchor, replace,
                aim == null ? -1 : aim.previous(), status, totals.added(), totals.replaced(), totals.skipped(), totals.cost(), marks);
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
        if (s.busy || s.written == level.getGameTime()) return "busy";
        if (!reachable(player, hit, s.stack)) return feedback(player, "denied");
        s.busy = true;
        try {
            var pos = hit.getBlockPos();
            if (s.anchor == null) {
                var edge = aimed(level, hit);
                if (edge == null) {
                    s.anchor = pos.immutable();
                    s.owner = owner(level, pos);
                    return feedback(player, "started");
                }
                var first = BlockPos.of(edge.pos());
                var second = first.relative(Direction.from3DDataValue(edge.direction()));
                if (!editable(player, first, s.stack) || !editable(player, second, s.stack)
                        || edge.previous() == 3 && !player.isCreative()) return feedback(player, "denied");
                return apply(player, s, plan(player, s, true, List.of(edge)));
            }
            var previous = s.quote;
            boolean sameTarget = pos.equals(s.target) && level.getGameTime() - s.quotedAt <= QUOTE_AGE;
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
        var totals = plan.counts();
        var level = player.serverLevel();
        var done = new ArrayList<GluePlan.Face>(totals.changes());
        boolean committed = false;
        try {
            for (var face : plan.contacts()) {
                if (!plan.changes(face)) continue;
                if (!GlueStore.set(level, BlockPos.of(face.pos()), Direction.from3DDataValue(face.direction()), plan.tube()))
                    return feedback(player, "changed");
                done.add(face);
            }
            if (totals.cost() > 0) {
                // One point per changed seam, even with Unbreaking or a custom damage component.
                if (totals.cost() == plan.remaining()) player.setItemInHand(s.hand, GlueContent.emptyTube());
                else s.stack.setDamageValue(s.stack.getDamageValue() + totals.cost());
            }
            committed = true;
        } finally {
            if (!committed) {
                for (var face : done) GlueStore.set(level, BlockPos.of(face.pos()),
                        Direction.from3DDataValue(face.direction()), face.previous());
            }
        }
        s.written = level.getGameTime();
        s.clear();
        return feedback(player, "applied", totals.changes(), totals.cost());
    }
}
