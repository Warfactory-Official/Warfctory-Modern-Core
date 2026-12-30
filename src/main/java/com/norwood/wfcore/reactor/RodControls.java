package com.norwood.wfcore.reactor;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import org.jetbrains.annotations.Nullable;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.sound.WFSounds;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

/** Rods moved by hand through the top of a {@link RodHost}. */
public final class RodControls {

    public static final ResourceLocation ROD = WFCore.id("reactor_rod"), LID = WFCore.id("reactor_lid");
    private static final String KEY = "wfcore.reactor.rod.";
    /** Share of the pitch. */
    private static final double RADIUS = 0.46;
    private static final double ARM = 5, HEAD = 0.15;
    private static final int CALM = 0xFFE9A94F, DIM = 0xFFB8AEA3;
    private static final int BITS = 5, HALF = 1 << BITS - 1, MASK = (1 << BITS) - 1;
    private static final Set<ReactorMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private RodControls() {}

    static void registerCommon() {
        ProbeActions.registerBlock(ROD, (player, level, pos, state, arg) -> {
            ReactorMachine machine = machine(player, level, pos, arg, ReactorMachine.class);
            int slot = arg >>> 3 * BITS;
            return machine instanceof RodHost host && channel(host, slot, pos) && host.rodsOpen(slot) && handle(machine, host, player, slot);
        });
        ProbeActions.registerBlock(LID, (player, level, pos, state, arg) -> {
            ReactorMachine machine = machine(player, level, pos, arg, ReactorMachine.class);
            int slot = arg >>> 3 * BITS;
            if (!(machine instanceof RodHost host) || !host.hasLids() || !channel(host, slot, pos)) return false;
            host.turnLid(slot);
            return true;
        });
    }

    private static boolean channel(RodHost host, int slot, BlockPos pos) {
        return host.rodChannels().stream().anyMatch(channel -> channel.slot() == slot && under(channel).equals(pos));
    }

    /** {@code arg}: controller from {@code block}; the bits from 15 on are free. */
    public static int arg(BlockEntity machine, BlockPos block) {
        BlockPos from = machine.getBlockPos().subtract(block);
        return from.getX() + HALF | from.getY() + HALF << BITS | from.getZ() + HALF << 2 * BITS;
    }

    /** What a probe acts on for {@code slot}. */
    public static int arg(ReactorMachine machine, RodHost.Channel channel) {
        return arg(machine, under(channel)) | channel.slot() << 3 * BITS;
    }

    /** Null also where {@code player} may not use blocks: probe actions fire no interaction event. */
    @Nullable
    public static <T extends BlockEntity> T machine(ServerPlayer player, Level level, BlockPos pos, int arg, Class<T> type) {
        BlockPos at = pos.offset((arg & MASK) - HALF, (arg >> BITS & MASK) - HALF, (arg >> 2 * BITS & MASK) - HALF);
        if (player.isSpectator() || !level.mayInteract(player, pos) || !level.isLoaded(at) || !type.isInstance(level.getBlockEntity(at))) return null;
        T machine = type.cast(level.getBlockEntity(at));
        if (!stands(machine)) return null;
        // at the controller, wflib tries to stow a carried rod in it
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit).isCanceled() ? null : machine;
    }

    /** False for a multiblock that is not formed. */
    static boolean stands(BlockEntity machine) {
        return !machine.isRemoved() && (!(machine instanceof MultiblockControllerMachine controller) || controller.isFormed());
    }

    /** Block under the mouth of {@code channel}. */
    public static BlockPos under(RodHost.Channel channel) {
        return BlockPos.containing(channel.top()).below();
    }

    /** Takes the rod of {@code slot} out into the player's hands, or puts one of theirs in. */
    private static boolean handle(ReactorMachine machine, RodHost host, ServerPlayer player, int slot) {
        if (host.rodIn(slot).isEmpty()) {
            ItemStack rod = RodHands.held(player, host::burns);
            if (rod.isEmpty()) return false;
            host.seatRod(slot, RodHands.take(player, rod));
        } else {
            if (!RodHands.free(player)) return false;
            RodHands.give(player, host.pullRod(slot));
        }
        host.showRods();
        machine.setChanged();
        Vec3 at = host.rodCentre();
        machine.getLevel().playSound(null, at.x, at.y, at.z, host.rodIn(slot).isEmpty() ? WFSounds.ROD_REMOVE.get() : WFSounds.ROD_INSERT.get(),
                SoundSource.BLOCKS, 1, 1);
        return true;
    }

    /** Every client tick of a formed reactor. */
    public static void keep(ReactorMachine machine) {
        SEEN.add(machine);
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(ROD, RodControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        SEEN.removeIf(machine -> machine.isRemoved() || !machine.isFormed() || machine.getLevel() != ctx.level());
        for (ReactorMachine machine : SEEN) {
            RodHost host = (RodHost) machine;
            RodHost.Channel channel = pointed(host, ctx);
            if (channel == null || !host.hasLids() && !host.rodsOpen(channel.slot())) continue;
            out.add(new ProbeNode("reactor_rod:" + machine.getBlockPos().asLong() + ":" + channel.slot(), channel.top().add(0, HEAD, 0),
                    info -> rod(info, machine, host, channel, ctx)).target(under(channel)).radius(RADIUS * host.rodPitch()).reach(ARM).colour(CALM));
        }
    }

    /** The channel under the crosshair. */
    @Nullable
    private static RodHost.Channel pointed(RodHost host, ProbeContext ctx) {
        Vec3 eye = ctx.player().getEyePosition(ctx.partialTick()), way = ctx.player().getViewVector(ctx.partialTick());
        double deep = eye.y - host.rodCentre().y - HEAD;
        if (way.y > -0.1 || deep <= 0) return null;
        Vec3 at = eye.add(way.scale(-deep / way.y));
        if (!eye.closerThan(at, ARM)) return null;
        RodHost.Channel nearest = null;
        double least = RADIUS * host.rodPitch();
        for (RodHost.Channel channel : host.rodChannels()) {
            double off = Math.hypot(channel.top().x - at.x, channel.top().z - at.z);
            if (off >= least) continue;
            least = off;
            nearest = channel;
        }
        return nearest;
    }

    private static void rod(ProbeInfo info, ReactorMachine machine, RodHost host, RodHost.Channel channel, ProbeContext ctx) {
        int arg = arg(machine, channel);
        ItemStack rod = new ItemStack(host.shownRod(channel.slot()));
        boolean open = host.rodsOpen(channel.slot());
        if (rod.isEmpty()) {
            info.title(Component.translatable("wfcore.screen.zirnox.channel_empty"));
            if (!open) {
                lid(info, host, channel, arg);
                return;
            }
            ItemStack next = RodHands.held(ctx.player(), host::burns);
            info.action(next.isEmpty() ? ProbeAction.of(ROD, arg, Component.translatable(KEY + "in")).unavailable(Component.translatable(KEY + "none")) :
                    ProbeAction.of(ROD, arg, Component.translatable(KEY + "in_which", next.getHoverName())));
            lid(info, host, channel, arg);
            return;
        }
        byte share = host.shownShare(channel.slot());
        info.title(rod.getHoverName());
        info.text(share == RodHost.SPENT ? Component.translatable("wfcore.screen.zirnox.channel_spent") :
                Component.translatable("wfcore.screen.zirnox.channel_left", Math.round(100 * RodHost.left(share))), DIM);
        if (open) {
            ProbeAction out = ProbeAction.of(ROD, arg, Component.translatable(KEY + "out"));
            info.action(RodHands.free(ctx.player()) ? out : out.unavailable(Component.translatable(KEY + "hands")));
        }
        lid(info, host, channel, arg);
    }

    private static void lid(ProbeInfo info, RodHost host, RodHost.Channel channel, int arg) {
        if (host.hasLids()) info.action(ProbeAction.of(LID, arg, Component.translatable(KEY + (host.lidOpening(channel.slot()) ? "lid_close" : "lid_open"))));
    }
}
