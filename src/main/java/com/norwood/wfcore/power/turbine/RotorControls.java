package com.norwood.wfcore.power.turbine;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.RodControls;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeInventory;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

/** Rotors changed by hand on a turbine at rest. */
public final class RotorControls {

    public static final ResourceLocation ROTOR = WFCore.id("turbine_rotor");
    private static final String KEY = "wfcore.power.rotor.probe.";
    private static final int SLOT_SHIFT = 15, SLOT_MASK = 3, TAKE = 1 << 17;
    private static final double ARM = 5.5;
    private static final int CALM = 0xFFE9A94F, DIM = 0xFFB8AEA3, BAD = 0xFFFF5555;
    private static final Set<ReactorMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private RotorControls() {}

    public static void registerCommon() {
        ProbeActions.registerBlock(ROTOR, (player, level, pos, state, arg) -> {
            ReactorMachine machine = RodControls.machine(player, level, pos, arg, ReactorMachine.class);
            int slot = arg >> SLOT_SHIFT & SLOT_MASK;
            return machine instanceof RotorHost host && slot < host.rack().size() && through(host, slot, pos) &&
                    host.rotorsFree() && handle(machine, host, player, slot, (arg & TAKE) != 0);
        });
    }

    private static boolean through(RotorHost host, int slot, BlockPos pos) {
        return Vec3.atCenterOf(pos).closerThan(host.rotorAt(slot), host.rack().small ? 2.5 : 4);
    }

    /** Block {@code viewer} reaches the rotor through: the casing in the way, else its own cell. */
    public static BlockPos block(Entity viewer, Vec3 eye, RotorHost host, int slot) {
        return viewer.level().clip(new ClipContext(eye, host.rotorAt(slot), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer)).getBlockPos();
    }

    /** What a probe on {@code block} acts on for {@code slot}: take the rotor out, or put one in. */
    public static int arg(ReactorMachine machine, BlockPos block, int slot, boolean take) {
        return RodControls.arg(machine, block) | slot << SLOT_SHIFT | (take ? TAKE : 0);
    }

    private static boolean handle(ReactorMachine machine, RotorHost host, ServerPlayer player, int slot, boolean take) {
        RotorRack rack = host.rack();
        ItemStack old = rack.slots.getStackInSlot(slot), in = ItemStack.EMPTY;
        if (take && old.isEmpty()) return false;
        if (!take) {
            ItemStack held = ProbeInventory.find(player, rack::fits);
            if (held.isEmpty()) return false;
            in = held.copyWithCount(1);
            held.consume(1, player);
        }
        rack.slots.setStackInSlot(slot, in);
        if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old);
        host.rotorsChanged();
        machine.getLevel().playSound(null, BlockPos.containing(host.rotorAt(slot)), take ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
                SoundSource.BLOCKS, 0.9F, 0.8F);
        return true;
    }

    /** Every client tick of a formed turbine. */
    public static void keep(ReactorMachine machine) {
        SEEN.add(machine);
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(ROTOR, RotorControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        SEEN.removeIf(machine -> machine.isRemoved() || !machine.isFormed() || machine.getLevel() != ctx.level());
        Vec3 eye = ctx.player().getEyePosition(ctx.partialTick()), way = ctx.player().getViewVector(ctx.partialTick());
        for (ReactorMachine machine : SEEN) {
            RotorHost host = (RotorHost) machine;
            double radius = host.rack().small ? 0.6 : 1.1, least = radius;
            int nearest = -1;
            for (int slot = 0; slot < host.rack().size(); slot++) {
                Vec3 to = host.rotorAt(slot).subtract(eye);
                double along = to.dot(way), off = to.subtract(way.scale(along)).length();
                if (along <= 0 || to.length() > ARM || off >= least) continue;
                least = off;
                nearest = slot;
            }
            if (nearest < 0) continue;
            int slot = nearest;
            BlockPos block = block(ctx.player(), eye, host, slot);
            if (!through(host, slot, block)) continue;
            out.add(new ProbeNode("turbine_rotor:" + machine.getBlockPos().asLong() + ":" + slot, host.rotorAt(slot),
                    info -> panel(info, machine, host, block, slot, ctx)).target(block).radius(radius).reach(ARM).colour(CALM));
        }
    }

    private static void panel(ProbeInfo info, ReactorMachine machine, RotorHost host, BlockPos block, int slot, ProbeContext ctx) {
        int[] data = host.rotorData();
        TurbineRotors.Metal fitted = RotorRack.metal(data, slot);
        info.title(host.rotorName(slot));
        if (fitted == null) {
            info.text(Component.translatable(KEY + "empty"), DIM);
        } else {
            int worn = RotorRack.worn(data, slot);
            info.text(Component.translatable(KEY + "fitted", fitted.material().getLocalizedName(), worn),
                    worn >= TurbineRotors.WORN_WARNING.get() * 100 ? BAD : DIM);
        }
        ItemStack next = ProbeInventory.find(ctx.player(), host.rack()::fits);
        ProbeAction in = ProbeAction.of(ROTOR, arg(machine, block, slot, false), next.isEmpty() ?
                Component.translatable(KEY + (fitted == null ? "fit" : "swap")) :
                Component.translatable(KEY + (fitted == null ? "fit_which" : "swap_which"), next.getHoverName()));
        Component stop = host.rotorsFree() ? null : Component.translatable(KEY + "turning");
        info.action(stop != null ? in.unavailable(stop) : next.isEmpty() ?
                in.unavailable(Component.translatable(KEY + (host.rack().small ? "no_small" : "no_large"))) : in);
        if (fitted == null) return;
        ProbeAction out = ProbeAction.of(ROTOR, arg(machine, block, slot, true), Component.translatable(KEY + "take"));
        info.action(stop != null ? out.unavailable(stop) : out);
    }
}
