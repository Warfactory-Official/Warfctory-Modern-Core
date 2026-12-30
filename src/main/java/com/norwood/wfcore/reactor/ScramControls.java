package com.norwood.wfcore.reactor;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

/** The probe on the button of a {@link ScramHost}. */
public final class ScramControls {

    public static final ResourceLocation SCRAM = WFCore.id("reactor_scram");
    private static final String KEY = "wfcore.reactor.scram";
    private static final double RADIUS = 0.5;
    private static final int RED = 0xFFFF5555, DIM = 0xFFB8AEA3;
    private static final Set<MetaMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private ScramControls() {}

    static void registerCommon() {
        ProbeActions.registerBlock(SCRAM, (player, level, pos, state, arg) -> {
            MetaMachine machine = RodControls.machine(player, level, pos, arg, MetaMachine.class);
            if (!(machine instanceof ScramHost host) || !host.scramBlock().equals(pos)) return false;
            host.hitScram();
            return true;
        });
    }

    /** Every client tick of a reactor that stands. */
    public static <T extends MetaMachine & ScramHost> void keep(T machine) {
        SEEN.add(machine);
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(SCRAM, ScramControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        SEEN.removeIf(machine -> !RodControls.stands(machine) || machine.getLevel() != ctx.level());
        for (MetaMachine machine : SEEN) {
            ScramHost host = (ScramHost) machine;
            out.add(new ProbeNode("reactor_scram:" + machine.getBlockPos().asLong(), host.scramButton(), info -> panel(info, machine, host))
                    .target(host.scramBlock()).radius(RADIUS).colour(RED));
        }
    }

    private static void panel(ProbeInfo info, MetaMachine machine, ScramHost host) {
        boolean armed = host.isWorkingEnabled();
        info.title(Component.translatable(KEY));
        info.text(Component.translatable(KEY + (armed ? ".armed" : ".pressed")), DIM);
        info.action(ProbeAction.of(SCRAM, RodControls.arg(machine, host.scramBlock()), Component.translatable(KEY + (armed ? ".press" : ".release"))));
    }
}
