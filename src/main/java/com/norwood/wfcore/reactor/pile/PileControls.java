package com.norwood.wfcore.reactor.pile;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.RodControls;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

/** Rods of a pile move at its loaders only. */
public final class PileControls {

    public static final ResourceLocation LOADER = WFCore.id("pile_loader");
    private static final String KEY = "wfcore.reactor.pile.probe.";
    private static final int EMPTY = 1 << 15;
    private static final double ARM = 5, RADIUS = 0.42, OUT = 0.1;
    private static final int CALM = 0xFFE9A94F, DIM = 0xFFB8AEA3, BAD = 0xFFFF5555;
    private static final Set<PileMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private PileControls() {}

    public static void registerCommon() {
        ProbeActions.registerBlock(LOADER, (player, level, pos, state, arg) -> {
            PileMachine pile = RodControls.machine(player, level, pos, arg, PileMachine.class);
            if (pile == null) return false;
            int channel = pile.channelOf(pos);
            return channel >= 0 && ((arg & EMPTY) != 0 ? pile.empty(channel) : pile.push(channel));
        });
    }

    public static int arg(PileMachine pile, int channel, boolean empty) {
        return RodControls.arg(pile, pile.loaderCell(channel)) | (empty ? EMPTY : 0);
    }

    /** Every client tick of a formed pile. */
    static void keep(PileMachine pile) {
        SEEN.add(pile);
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(LOADER, PileControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        SEEN.removeIf(pile -> pile.isRemoved() || !pile.isFormed() || pile.getLevel() != ctx.level());
        Vec3 eye = ctx.player().getEyePosition(ctx.partialTick());
        for (PileMachine pile : SEEN) {
            for (int c = 0; c < pile.shape().channels(); c++) {
                int channel = c;
                Vec3 at = pile.loaderCell(c).getCenter().relative(pile.getFrontFacing(), OUT);
                if (!at.closerThan(eye, ARM)) continue;
                out.add(new ProbeNode("pile_loader:" + pile.getBlockPos().asLong() + ":" + c, at, info -> panel(info, pile, channel))
                        .target(pile.loaderCell(c)).radius(RADIUS).reach(ARM).colour(CALM));
            }
        }
    }

    private static void panel(ProbeInfo info, PileMachine pile, int channel) {
        int depth = pile.shape().deep, rods = 0;
        for (int i = 0; i < depth; i++) if (pile.slotItem(channel * depth + i) != 0) rods++;
        int last = (channel + 1) * depth - 1, item = pile.slotItem(last), heat = pile.getChannelHeat(channel);
        info.title(Component.translatable(KEY + "title", PileDesk.name(pile.shape(), channel)));
        info.text(Component.translatable(KEY + "state", rods, depth, heat), heat >= PileDesk.HOT ? BAD : DIM);
        info.text(item == 0 ? Component.translatable(KEY + "next_none") :
                Component.translatable(KEY + "next", BuiltInRegistries.ITEM.byId(item).getDescription(), pile.slotWear(last)), DIM);
        info.action(ProbeAction.of(LOADER, arg(pile, channel, false), Component.translatable(KEY + "push")));
        ProbeAction empty = ProbeAction.of(LOADER, arg(pile, channel, true), Component.translatable(KEY + "empty"));
        info.action(rods > 0 ? empty : empty.unavailable(Component.translatable(KEY + "is_empty")));
    }
}
