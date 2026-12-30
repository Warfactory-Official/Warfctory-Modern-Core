package com.norwood.wfcore.reactor.research;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.reactor.RodControls;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeInventory;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

/** Plates and capsules of the research reactor, moved by probe. */
public final class ResearchReactorControls {

    public static final ResourceLocation PLATE = WFCore.id("research_plate"), CAPSULE = WFCore.id("research_capsule");
    private static final String KEY = "wfcore.reactor.research.probe.";
    private static final int TAKE = 1 << 15, SLOT_SHIFT = 16;
    private static final double ARM = 5, PLATE_Y = 1.55, PLATE_RADIUS = 0.4, CAPSULE_RADIUS = 0.22;
    private static final int CALM = 0xFFE9A94F, BLUE = 0xFF66C8FF, DIM = 0xFFB8AEA3, DONE = 0xFF7BEA7B, BAD = 0xFFFF5555;
    private static final Set<ResearchReactorMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private ResearchReactorControls() {}

    public static void registerCommon() {
        ProbeActions.registerBlock(PLATE, (player, level, pos, state, arg) -> {
            ResearchReactorMachine reactor = RodControls.machine(player, level, pos, arg, ResearchReactorMachine.class);
            if (reactor == null || !reactor.getBlockPos().above().equals(pos) || !reactor.rodsIn()) return false;
            boolean take = (arg & TAKE) != 0;
            return handle(reactor, player, reactor.fuelSlots(), reactor.nextPlate(take), take);
        });
        ProbeActions.registerBlock(CAPSULE, (player, level, pos, state, arg) -> {
            ResearchReactorMachine reactor = RodControls.machine(player, level, pos, arg, ResearchReactorMachine.class);
            if (reactor == null || !reactor.getBlockPos().equals(pos)) return false;
            return handle(reactor, player, reactor.targetSlots(), arg >> SLOT_SHIFT & 3, (arg & TAKE) != 0);
        });
    }

    static int plateArg(ResearchReactorMachine reactor, boolean take) {
        return RodControls.arg(reactor, reactor.getBlockPos().above()) | (take ? TAKE : 0);
    }

    static int capsuleArg(ResearchReactorMachine reactor, int capsule, boolean take) {
        return RodControls.arg(reactor, reactor.getBlockPos()) | capsule << SLOT_SHIFT | (take ? TAKE : 0);
    }

    private static boolean handle(ResearchReactorMachine reactor, ServerPlayer player, NotifiableItemStackHandler slots, int slot, boolean take) {
        if (slot < 0 || slots.getStackInSlot(slot).isEmpty() == take) return false;
        if (take) {
            ItemStack out = ResearchReactorMachine.product(slots.getStackInSlot(slot));
            slots.setStackInSlot(slot, ItemStack.EMPTY);
            player.getInventory().placeItemBackInInventory(out);
        } else {
            ItemStack held = ProbeInventory.find(player, stack -> slots.isItemValid(slot, stack));
            if (held.isEmpty()) return false;
            slots.setStackInSlot(slot, held.copyWithCount(1));
            held.consume(1, player);
        }
        reactor.getLevel().playSound(null, reactor.getBlockPos(), take ? WFSounds.ROD_REMOVE.get() : WFSounds.ROD_INSERT.get(), SoundSource.BLOCKS, 0.7F, 1.3F);
        return true;
    }

    /** Every client tick. */
    static void keep(ResearchReactorMachine reactor) {
        SEEN.add(reactor);
    }

    /** Reactors of the client's level. */
    public static Set<ResearchReactorMachine> seen() {
        SEEN.removeIf(ResearchReactorMachine::isRemoved);
        return SEEN;
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(PLATE, ResearchReactorControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        Vec3 eye = ctx.player().getEyePosition(ctx.partialTick());
        for (ResearchReactorMachine reactor : seen()) {
            if (reactor.getLevel() != ctx.level() || !reactor.core().closerThan(eye, ARM + 1)) continue;
            String key = "research_reactor:" + reactor.getBlockPos().asLong();
            out.add(new ProbeNode(key, reactor.getBlockPos().getBottomCenter().add(0, PLATE_Y, 0), info -> plates(info, reactor, ctx))
                    .target(reactor.getBlockPos().above()).radius(PLATE_RADIUS).reach(ARM).colour(CALM));
            for (int i = 0; i < ResearchReactorMachine.CAPSULES; i++) {
                int capsule = i;
                Vec3 at = reactor.capsulePoint(i);
                out.add(new ProbeNode(key + ":" + i, at, info -> capsule(info, reactor, capsule, ctx)).normal(at.subtract(reactor.core()))
                        .target(reactor.getBlockPos()).radius(CAPSULE_RADIUS).reach(ARM).colour(BLUE));
            }
        }
    }

    private static Component name(int item) {
        return BuiltInRegistries.ITEM.byId(item).getDescription();
    }

    private static void plates(ProbeInfo info, ResearchReactorMachine reactor, ProbeContext ctx) {
        int in = 0;
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) if (reactor.slotItem(i) != 0) in++;
        info.title(Component.translatable(KEY + "plates"));
        info.text(Component.translatable(KEY + "count", in, ResearchReactorSim.PLATES), DIM);
        Component stop = reactor.rodsIn() ? null : Component.translatable(KEY + "rods");
        if (reactor.shownPlate(false) >= 0) put(info, PLATE, plateArg(reactor, false), reactor.fuelSlots(), stop, ctx);
        int next = reactor.shownPlate(true);
        if (next < 0) return;
        ProbeAction out = ProbeAction.of(PLATE, plateArg(reactor, true), Component.translatable(KEY + "take", name(reactor.slotItem(next))));
        info.action(stop == null ? out : out.unavailable(stop));
    }

    private static void capsule(ProbeInfo info, ResearchReactorMachine reactor, int capsule, ProbeContext ctx) {
        int item = reactor.slotItem(ResearchReactorSim.PLATES + capsule), dose = reactor.slotWear(ResearchReactorSim.PLATES + capsule);
        info.title(Component.translatable(KEY + "capsule"));
        if (item == 0) {
            info.text(Component.translatable(KEY + "empty"), DIM);
            put(info, CAPSULE, capsuleArg(reactor, capsule, false), reactor.targetSlots(), null, ctx);
            return;
        }
        boolean waste = item == BuiltInRegistries.ITEM.getId(ResearchReactorContent.WASTE.get());
        info.text(name(item), DIM);
        info.text(Component.translatable(KEY + (waste ? "spoiled" : dose >= 100 ? "done" : "dose"), dose), waste ? BAD : dose >= 100 ? DONE : DIM);
        info.action(ProbeAction.of(CAPSULE, capsuleArg(reactor, capsule, true), Component.translatable(KEY + "take_out")));
    }

    private static void put(ProbeInfo info, ResourceLocation action, int arg, NotifiableItemStackHandler slots, Component stop, ProbeContext ctx) {
        ItemStack next = ProbeInventory.find(ctx.player(), stack -> slots.isItemValid(0, stack));
        ProbeAction in = ProbeAction.of(action, arg, next.isEmpty() ? Component.translatable(KEY + "put") : Component.translatable(KEY + "put_which", next.getHoverName()));
        info.action(stop != null ? in.unavailable(stop) : next.isEmpty() ? in.unavailable(Component.translatable(KEY + "none")) : in);
    }
}
