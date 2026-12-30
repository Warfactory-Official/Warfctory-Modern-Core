package com.norwood.wfcore.reactor.zirnox;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

import static com.norwood.wfcore.reactor.RodControls.arg;
import static com.norwood.wfcore.reactor.RodControls.machine;
import static com.norwood.wfcore.reactor.zirnox.ZirnoxContent.VENT;
import static com.norwood.wfcore.reactor.zirnox.ZirnoxContent.WARN;

/** What a hand works on the vessel: release valve and cover. Probe nodes; each action goes to the block behind. */
public final class ZirnoxControls {

    static final ResourceLocation TURN = WFCore.id("zirnox_valve"), COVER = WFCore.id("zirnox_cover");
    private static final String KEY = "wfcore.reactor.zirnox.";
    private static final double RADIUS = 0.75, BUTTON_RADIUS = 0.5, ARM = 5;
    private static final int CALM = 0xFFE9A94F, DANGER = 0xFFFF5555, DIM = 0xFFB8AEA3;
    private static final Set<ZirnoxMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private ZirnoxControls() {}

    static void registerCommon() {
        ProbeActions.registerBlock(TURN, (player, level, pos, state, arg) -> {
            ZirnoxMachine machine = machine(player, level, pos, arg, ZirnoxMachine.class);
            return machine != null && machine.valveBlock().equals(pos) && machine.turnValve();
        });
        ProbeActions.registerBlock(COVER, (player, level, pos, state, arg) -> {
            ZirnoxMachine machine = machine(player, level, pos, arg, ZirnoxMachine.class);
            return machine != null && (machine.coverBlock(1).equals(pos) || machine.coverBlock(-1).equals(pos)) && machine.turnCover();
        });
    }

    /** Every client tick of a formed reactor. */
    static void keep(ZirnoxMachine machine) {
        SEEN.add(machine);
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(TURN, ZirnoxControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        SEEN.removeIf(machine -> machine.isRemoved() || !machine.isFormed() || machine.getLevel() != ctx.level());
        for (ZirnoxMachine machine : SEEN) {
            out.add(new ProbeNode("zirnox_valve:" + machine.getBlockPos().asLong(), machine.valveWheel(),
                    info -> panel(info, machine)).target(machine.valveBlock()).radius(RADIUS)
                    .colour(machine.getStress() >= WARN.get() ? DANGER : CALM));
            for (int half = -1; half <= 1; half += 2) {
                BlockPos under = machine.coverBlock(half);
                out.add(new ProbeNode("zirnox_cover:" + machine.getBlockPos().asLong() + ":" + half, machine.coverHandle(half),
                        info -> cover(info, machine, under)).target(under).radius(BUTTON_RADIUS).reach(ARM).colour(CALM));
            }
        }
    }

    private static void cover(ProbeInfo info, ZirnoxMachine machine, BlockPos under) {
        info.title(Component.translatable(KEY + "cover"));
        info.action(ProbeAction.of(COVER, arg(machine, under), Component.translatable(KEY + (machine.isOpening() ? "cover_close" : "cover_open"))));
    }

    private static void panel(ProbeInfo info, ZirnoxMachine machine) {
        int tone = machine.getStress() >= WARN.get() ? DANGER : CALM;
        info.title(Component.translatable(KEY + "valve"));
        if (machine.getBurstIn() > 0) info.text(Component.translatable(KEY + "bursting", machine.getBurstIn()), DANGER);
        info.text(machine.pressureText());
        info.bar((float) Math.min(1, machine.getPressureShare()), 110, tone);
        info.text(Component.translatable(KEY + "co2", machine.getCo2(), machine.getCo2Target()), DIM);
        ProbeAction turn = ProbeAction.of(TURN, arg(machine, machine.valveBlock()), Component.translatable(KEY + "vent", VENT.asInt()));
        info.action(machine.getCo2() > 0 ? turn : turn.unavailable(Component.translatable(KEY + "valve_empty")));
    }
}
