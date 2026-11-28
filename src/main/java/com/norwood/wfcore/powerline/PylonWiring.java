package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.data.item.GTItemAbilities;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Right-click two pylon nodes (look-aimed) with a GT wire/cable: consumes {@code ceil(distance)} of it. */
public final class PylonWiring {

    private static final long PENDING_TICKS = 1200;
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private record Pending(ResourceKey<Level> dimension, BlockPos core, int node, Item wire, long expires) {}

    private PylonWiring() {}

    @Nullable
    public static CableBlock cable(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof CableBlock cable ? cable : null;
    }

    static ItemInteractionResult use(ItemStack stack, Level level, BlockPos core, Player player) {
        CableBlock wire = cable(stack);
        boolean cutter = wire == null && stack.canPerformAction(GTItemAbilities.WIRE_CUTTER_CONNECT);
        if (wire == null && !cutter) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(level.getBlockEntity(core) instanceof PylonBlockEntity pylon)) return ItemInteractionResult.FAIL;
        int node = pylon.aimedNode(player.getEyePosition(), player.getLookAngle());

        if (cutter) {
            pylon.suppressDrops = player.isCreative();
            int cut = pylon.disconnectNode(node);
            pylon.suppressDrops = false;
            tell(player, Component.translatable("wfcore.powerline.cut", cut, node + 1));
            return ItemInteractionResult.SUCCESS;
        }

        long now = level.getGameTime();
        Pending start = PENDING.remove(player.getUUID());
        if (start == null || start.expires < now || start.dimension != level.dimension()) {
            PENDING.put(player.getUUID(),
                    new Pending(level.dimension(), core, node, stack.getItem(), now + PENDING_TICKS));
            tell(player, Component.translatable("wfcore.powerline.start", stack.getHoverName(), node + 1));
        } else if (start.core.equals(core)) {
            tell(player, Component.translatable("wfcore.powerline.cancel"));
        } else if (start.wire != stack.getItem()) {
            PENDING.put(player.getUUID(), start);
            tell(player, Component.translatable("wfcore.powerline.wire_mismatch"));
        } else {
            PylonBlockEntity from = PylonBlockEntity.loaded(level, start.core);
            if (from == null) tell(player, Component.translatable("wfcore.powerline.start_gone"));
            else if (!connect(from, start.node, pylon, node, wire, player)) PENDING.put(player.getUUID(), start);
        }
        return ItemInteractionResult.SUCCESS;
    }

    private static boolean connect(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, CableBlock wire,
                                   Player player) {
        if (a.span(na, b.getBlockPos(), nb) != null) {
            tell(player, Component.translatable("wfcore.powerline.already"));
            return false;
        }
        if (!runAccepts(a, na, wire, player) || !runAccepts(b, nb, wire, player)) return false;
        double distance = a.mounts()[na].distanceTo(b.mounts()[nb]);
        int max = Math.min(a.kind().maxLength, b.kind().maxLength);
        if (distance > max) {
            tell(player, Component.translatable("wfcore.powerline.too_far", (int) Math.ceil(distance), max));
            return false;
        }
        int length = Math.max(1, (int) Math.ceil(distance));
        Item item = wire.asItem();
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

    /** One run per node: every span on it shares one wire. */
    private static boolean runAccepts(PylonBlockEntity p, int node, CableBlock wire, Player player) {
        CableBlock run = p.nodeWire(node);
        if (run == null || run == wire) return true;
        tell(player, Component.translatable("wfcore.powerline.node_wire", node + 1, new ItemStack(run).getHoverName()));
        return false;
    }

    static void link(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, CableBlock wire, int length) {
        BlockPos pa = a.getBlockPos(), pb = b.getBlockPos();
        Vec3 ma = a.mounts()[na].subtract(Vec3.atLowerCornerOf(pa)), mb = b.mounts()[nb].subtract(Vec3.atLowerCornerOf(pa));
        float[] ends = { (float) ma.x, (float) ma.y, (float) ma.z, (float) mb.x, (float) mb.y, (float) mb.z };
        Span sa = new Span(na, pb, nb, wire, length, ends, Span.owner(pa, pb) ? new SpanState() : null);
        a.addSpan(sa);
        b.addSpan(sa.mirrored(pa, Span.owner(pb, pa) ? new SpanState() : null));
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
