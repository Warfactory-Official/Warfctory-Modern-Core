package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.common.data.item.GTItemAbilities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.span.Segments;
import com.norwood.wfcore.span.SpanEnds;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Right-click two pylon nodes (look-aimed) with a {@link Wire} item: consumes {@code ceil(distance)} of it. */
public final class PylonWiring {

    private static final long PENDING_TICKS = 1200;
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    record Pending(ResourceKey<Level> dimension, BlockPos core, int node, Item wire, long expires) {}

    /** Span under the look ray, as held by its owner end; {@code distance} along the ray. */
    public record Aim(BlockPos holder, Span span, Vec3 point, double distance) {}

    /** Pick tolerance beyond drawn wire radius. */
    private static final double AIM_SLACK = 0.15;

    private PylonWiring() {}

    @Nullable
    public static Wire wire(ItemStack stack) {
        return Wire.of(stack);
    }

    static ItemInteractionResult use(ItemStack stack, Level level, BlockPos core, Player player) {
        Wire wire = wire(stack);
        boolean arrester = stack.is(WFItems.SURGE_ARRESTER.get());
        boolean cutter = wire == null && !arrester && cutter(stack);
        if (wire == null && !cutter && !arrester) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(level.getBlockEntity(core) instanceof PylonBlockEntity pylon)) return ItemInteractionResult.FAIL;
        if (stack.is(WFItems.SURGE_ARRESTER.get())) {
            fitArrester(pylon, stack, player);
            return ItemInteractionResult.SUCCESS;
        }
        int node = wire instanceof ShieldWire ? pylon.kind().nodes()
                : pylon.aimedNode(player.getEyePosition(), player.getLookAngle(), cutter);
        if (cutter) cutNode(pylon, node, player);
        else string(pylon, node, wire, player);
        return ItemInteractionResult.SUCCESS;
    }

    private static void fitArrester(PylonBlockEntity pylon, ItemStack stack, Player player) {
        if (pylon.arrester() > 0) {
            tell(player, Component.translatable("wfcore.powerline.arrester_present", pylon.arrester()));
            return;
        }
        pylon.fitArrester();
        if (!player.isCreative()) stack.shrink(1);
        tell(player, Component.translatable("wfcore.powerline.arrester_fitted", pylon.arrester()));
    }

    static void cutNode(PylonBlockEntity pylon, int node, Player player) {
        pylon.suppressDrops = player.isCreative();
        int cut = pylon.disconnectNode(node);
        pylon.suppressDrops = false;
        tell(player, Component.translatable("wfcore.powerline.cut", cut, node + 1));
    }

    /** Server: live stringing start of {@code player} in {@code level}, or null. */
    @Nullable
    static Pending pending(Player player, Level level) {
        Pending p = PENDING.get(player.getUUID());
        return p == null || p.expires < level.getGameTime() || p.dimension != level.dimension() ? null : p;
    }

    /** Start, cancel (same pylon) or finish a span at {@code node}. */
    static void string(PylonBlockEntity pylon, int node, Wire wire, Player player) {
        string0(pylon, node, wire, player);
        if (player instanceof ServerPlayer sp) {
            Level level = pylon.getLevel();
            Pending p = pending(player, level);
            PacketDistributor.sendToPlayer(sp, p == null ? PendingWire.NONE : new PendingWire(true, p.core, p.node,
                    BuiltInRegistries.ITEM.getKey(p.wire), (int) (p.expires - level.getGameTime())));
        }
    }

    private static void string0(PylonBlockEntity pylon, int node, Wire wire, Player player) {
        Level level = pylon.getLevel();
        BlockPos core = pylon.getBlockPos();
        long now = level.getGameTime();
        Pending start = PENDING.remove(player.getUUID());
        if (start == null || start.expires < now || start.dimension != level.dimension()) {
            PENDING.put(player.getUUID(), new Pending(level.dimension(), core, node, wire.item(), now + PENDING_TICKS));
            tell(player, Component.translatable("wfcore.powerline.start", wire.label(), node + 1));
        } else if (start.core.equals(core)) {
            tell(player, Component.translatable("wfcore.powerline.cancel"));
        } else if (start.wire != wire.item()) {
            PENDING.put(player.getUUID(), start);
            tell(player, Component.translatable("wfcore.powerline.wire_mismatch"));
        } else {
            SpanEnds.lease(level, core);
            SpanEnds.lease(level, start.core);
            PylonBlockEntity from = PylonBlockEntity.loaded(level, start.core);
            if (from == null) tell(player, Component.translatable("wfcore.powerline.start_gone"));
            else if (!connect(from, start.node, pylon, node, wire, player)) PENDING.put(player.getUUID(), start);
        }
    }

    private static boolean connect(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, Wire wire,
                                   Player player) {
        Component refusal = validate(a, na, b, nb, wire);
        if (refusal != null) {
            tell(player, refusal);
            return false;
        }
        int length = length(a, na, b, nb);
        Item item = wire.item();
        if (!player.getAbilities().instabuild) {
            if (count(player.getInventory(), item) < length) {
                tell(player, Component.translatable("wfcore.powerline.need", length, new ItemStack(item).getHoverName()));
                return false;
            }
            consume(player.getInventory(), item, length);
        }

        link(a, na, b, nb, wire, length);
        tell(player, Component.translatable("wfcore.powerline.connected", length, na + 1, nb + 1));
        return true;
    }

    public static int length(PylonBlockEntity a, int na, PylonBlockEntity b, int nb) {
        return Math.max(1, (int) Math.ceil(a.mount(na).distanceTo(b.mount(nb))));
    }

    /** Why {@code wire} cannot join {@code a:na} to {@code b:nb}; null if it can. */
    @Nullable
    public static Component validate(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, Wire wire) {
        if (a.span(na, b.getBlockPos(), nb) != null) return Component.translatable("wfcore.powerline.already");
        boolean shield = wire instanceof ShieldWire;
        if (shield != (na == a.kind().nodes()) || shield != (nb == b.kind().nodes())) {
            return Component.translatable("wfcore.powerline.shield_node");
        }
        for (PylonBlockEntity end : new PylonBlockEntity[] { a, b }) {
            int node = end == a ? na : nb;
            Wire run = end.nodeWire(node);
            if (run != null && !run.equals(wire)) {
                return Component.translatable("wfcore.powerline.node_wire", node + 1, run.label());
            }
            if (end.portMix(node, wire)) return Component.translatable("wfcore.powerline.port_mix", node + 1);
        }
        Level level = a.getLevel();
        Span candidate = span(a, na, b, nb, wire, length(a, na, b, nb));
        SpanClearance.Obstruction hit = SpanClearance.first(level, candidate, a.getBlockPos());
        if (hit == null) return null;
        BlockPos p = hit.pos();
        return Component.translatable(hit.unloaded() ? "wfcore.powerline.unloaded" : "wfcore.powerline.obstructed",
                p.getX(), p.getY(), p.getZ());
    }

    static Span span(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, Wire wire, int length) {
        BlockPos pa = a.getBlockPos(), pb = b.getBlockPos();
        Vec3 ma = a.mount(na).subtract(Vec3.atLowerCornerOf(pa)), mb = b.mount(nb).subtract(Vec3.atLowerCornerOf(pa));
        float[] ends = { (float) ma.x, (float) ma.y, (float) ma.z, (float) mb.x, (float) mb.y, (float) mb.z };
        return new Span(na, pb, nb, wire, length, ends, Span.owner(pa, pb) ? new SpanState() : null);
    }

    static void link(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, Wire wire, int length) {
        Span sa = span(a, na, b, nb, wire, length);
        a.addSpan(sa);
        b.addSpan(sa.mirrored(a.getBlockPos(), Span.owner(b.getBlockPos(), a.getBlockPos()) ? new SpanState() : null));
    }

    public static boolean cutter(ItemStack stack) {
        return stack.canPerformAction(GTItemAbilities.WIRE_CUTTER_CONNECT);
    }

    /** Pylon core of a pylon or pylon part at {@code pos}; null otherwise. */
    @Nullable
    public static BlockPos core(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof PowerlineBlock) return pos;
        if (!(state.getBlock() instanceof PylonPartBlock)) return null;
        BlockPos core = PylonPartBlock.core(state, pos);
        return level.getBlockState(core).getBlock() instanceof PowerlineBlock ? core : null;
    }

    /** Nearest wire hit by {@code eye + t*look}, {@code 0 <= t <= reach}; sag polyline; either side. */
    @Nullable
    public static Aim aim(Level level, Vec3 eye, Vec3 look, double reach) {
        Vec3 end = eye.add(look.scale(reach));
        Aim best = null;
        for (WireSpanIndex.Entry e : WireSpanIndex.of(level).near(new AABB(eye, end).inflate(1))) {
            Span s = e.span();
            double radius = s.radius() + AIM_SLACK;
            int n = Math.max(4, Math.min(64, s.length / 2));
            Vec3 prev = s.point(e.holder(), 0);
            for (int i = 1; i <= n; i++) {
                Vec3 next = s.point(e.holder(), (float) i / n);
                double[] c = Segments.closest(eye, end, prev, next);
                double distance = c[0] * reach;
                if (c[2] <= radius && (best == null || distance < best.distance)) {
                    best = new Aim(e.holder(), s, prev.lerp(next, c[1]), distance);
                }
                prev = next;
            }
        }
        return best;
    }

    /** Probe action arg naming strand {@code s} held by {@code holder}. */
    static int key(BlockPos holder, Span s) {
        return Long.hashCode((holder.asLong() * 31 + s.other.asLong()) * 31 + s.node * 8L + s.otherNode);
    }

    /** Server: owner-held strand {@code key} near {@code cell}, aimed at the cell centre; null if none. */
    @Nullable
    static Aim atCell(Level level, BlockPos cell, int key) {
        Vec3 c = Vec3.atCenterOf(cell);
        for (WireSpanIndex.Entry e : WireSpanIndex.of(level).near(new AABB(cell))) {
            if (key(e.holder(), e.span()) != key) continue;
            Span s = e.span();
            int n = Math.max(4, Math.min(64, s.length / 2));
            for (int i = 0; i < n; i++) {
                double d = Segments.closest(c, c, s.point(e.holder(), (float) i / n), s.point(e.holder(), (float) (i + 1) / n))[2];
                if (d <= 1.0) return new Aim(e.holder(), s, c, 0);
            }
        }
        return null;
    }

    /** Server; cutter on an aimed wire: that strand only. */
    public static void cutSpan(Level level, Aim aim, Player player) {
        SpanEnds.lease(level, aim.holder);
        PylonBlockEntity p = PylonBlockEntity.loaded(level, aim.holder);
        Span s = aim.span;
        if (p == null || p.removeSpan(s.node, s.other, s.otherNode) == null) return;
        PylonBlockEntity.atEnd(level, s.other, far -> far.removeSpan(s.otherNode, aim.holder, s.node));
        if (!player.isCreative()) {
            int count = s.length;
            while (count > 0) {
                ItemStack stack = new ItemStack(s.wire.item());
                int n = Math.min(count, stack.getMaxStackSize());
                stack.setCount(n);
                count -= n;
                Containers.dropItemStack(level, aim.point.x, aim.point.y, aim.point.z, stack);
            }
        }
        tell(player, Component.translatable("wfcore.powerline.cut_span", s.length));
    }

    public static int count(Container inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    public static void consume(Container inv, Item item, int amount) {
        for (int i = 0; i < inv.getContainerSize() && amount > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item)) continue;
            int take = Math.min(amount, s.getCount());
            s.shrink(take);
            amount -= take;
        }
        inv.setChanged();
    }

    private static void tell(Player player, Component message) {
        player.displayClientMessage(message, true);
    }
}
