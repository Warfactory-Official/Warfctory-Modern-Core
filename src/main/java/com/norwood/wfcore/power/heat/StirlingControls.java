package com.norwood.wfcore.power.heat;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.RodControls;
import com.wf.wflib.probe.api.ProbeAction;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.probe.api.ProbeContext;
import com.wf.wflib.probe.api.ProbeInfo;
import com.wf.wflib.probe.api.ProbeInventory;
import com.wf.wflib.probe.api.ProbeNode;
import com.wf.wflib.probe.api.ProbeProviders;

/** Plungers changed by hand at the hot end of a Stirling engine at rest. */
public final class StirlingControls {

    public static final ResourceLocation PLUNGER = WFCore.id("stirling_plunger");
    private static final String KEY = "wfcore.power.stirling.probe.";
    private static final int SIDE_SHIFT = 15, TAKE = 1 << 16, WORN_OUT = 90;
    private static final double ARM = 5, RADIUS = 0.6;
    private static final int CALM = 0xFFE9A94F, DIM = 0xFFB8AEA3, BAD = 0xFFFF5555;
    private static final Set<StirlingMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private StirlingControls() {}

    public static void registerCommon() {
        ProbeActions.registerBlock(PLUNGER, (player, level, pos, state, arg) -> {
            StirlingMachine engine = RodControls.machine(player, level, pos, arg, StirlingMachine.class);
            return engine != null && engine.headBlock(arg >> SIDE_SHIFT & 1).equals(pos) && engine.stopped() && handle(engine, player, (arg & TAKE) != 0);
        });
    }

    /** What a probe acts on at hot end {@code side}: take the plungers out, or put some in. */
    public static int arg(StirlingMachine engine, int side, boolean take) {
        return RodControls.arg(engine, engine.headBlock(side)) | side << SIDE_SHIFT | (take ? TAKE : 0);
    }

    private static boolean fits(ItemStack stack) {
        return StirlingContent.metal(stack) != null;
    }

    private static boolean handle(StirlingMachine engine, ServerPlayer player, boolean take) {
        ItemStack old = engine.plungerSlot().getStackInSlot(0), in = ItemStack.EMPTY;
        if (take && old.isEmpty()) return false;
        if (!take) {
            ItemStack held = ProbeInventory.find(player, StirlingControls::fits);
            if (held.isEmpty()) return false;
            in = held.copyWithCount(1);
            held.consume(1, player);
        }
        engine.plungerSlot().setStackInSlot(0, in);
        if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old);
        engine.plungerChanged();
        engine.getLevel().playSound(null, engine.headBlock(0), take ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7F, 1.2F);
        return true;
    }

    /** Every client tick of a formed engine. */
    static void keep(StirlingMachine engine) {
        SEEN.add(engine);
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(PLUNGER, StirlingControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        SEEN.removeIf(engine -> engine.isRemoved() || !engine.isFormed() || engine.getLevel() != ctx.level());
        Vec3 eye = ctx.player().getEyePosition(ctx.partialTick()), way = ctx.player().getViewVector(ctx.partialTick());
        for (StirlingMachine engine : SEEN) {
            for (int i = 0; i < StirlingMachine.HEADS; i++) {
                int side = i;
                Vec3 at = engine.head(side), to = at.subtract(eye);
                double along = to.dot(way);
                if (along <= 0 || to.length() > ARM || to.subtract(way.scale(along)).length() >= RADIUS) continue;
                out.add(new ProbeNode("stirling_plunger:" + engine.getBlockPos().asLong() + ":" + side, at, info -> panel(info, engine, side, ctx))
                        .target(engine.headBlock(side)).radius(RADIUS).reach(ARM).colour(CALM));
            }
        }
    }

    private static void panel(ProbeInfo info, StirlingMachine engine, int side, ProbeContext ctx) {
        StirlingContent.Metal fitted = engine.metal();
        info.title(Component.translatable(KEY + "title"));
        if (fitted == null) {
            info.text(Component.translatable(KEY + "empty"), DIM);
        } else {
            info.text(Component.translatable(KEY + "fitted", fitted.material().getLocalizedName(), engine.worn()), engine.worn() >= WORN_OUT ? BAD : DIM);
            info.text(Component.translatable(KEY + "heat", engine.readout(StirlingMachine.CELSIUS), engine.readout(StirlingMachine.LIMIT)),
                    engine.readout(StirlingMachine.CELSIUS) > engine.readout(StirlingMachine.LIMIT) ? BAD : DIM);
        }
        ItemStack next = ProbeInventory.find(ctx.player(), StirlingControls::fits);
        ProbeAction in = ProbeAction.of(PLUNGER, arg(engine, side, false), next.isEmpty() ? Component.translatable(KEY + (fitted == null ? "fit" : "swap")) :
                Component.translatable(KEY + (fitted == null ? "fit_which" : "swap_which"), next.getHoverName()));
        Component stop = engine.stopped() ? null : Component.translatable(KEY + "turning");
        info.action(stop != null ? in.unavailable(stop) : next.isEmpty() ? in.unavailable(Component.translatable(KEY + "none")) : in);
        if (fitted == null) return;
        ProbeAction out = ProbeAction.of(PLUNGER, arg(engine, side, true), Component.translatable(KEY + "take"));
        info.action(stop != null ? out.unavailable(stop) : out);
    }
}
