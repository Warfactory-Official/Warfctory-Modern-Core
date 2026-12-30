package com.norwood.wfcore.power.engine;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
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

/** Cylinder sets changed by hand at the heads of a stopped engine. */
public final class EngineControls {

    public static final ResourceLocation CYLINDER = WFCore.id("engine_cylinder");
    private static final String KEY = "wfcore.power.engine.probe.";
    private static final int SLOT_SHIFT = 15, SLOT_MASK = 15, TAKE = 1 << 19;
    private static final double ARM = 5, RADIUS = 0.5;
    private static final int CALM = 0xFFE9A94F, DIM = 0xFFB8AEA3, BAD = 0xFFFF5555;
    private static final Set<EngineMachine> SEEN = Collections.newSetFromMap(new WeakHashMap<>());

    private EngineControls() {}

    public static void registerCommon() {
        ProbeActions.registerBlock(CYLINDER, (player, level, pos, state, arg) -> {
            EngineMachine engine = RodControls.machine(player, level, pos, arg, EngineMachine.class);
            int slot = arg >> SLOT_SHIFT & SLOT_MASK;
            return engine != null && slot < engine.cylinders() && engine.headBlock(slot).equals(pos) && engine.stopped() &&
                    handle(engine, player, slot, (arg & TAKE) != 0);
        });
    }

    /** What a probe acts on for {@code slot}: take the set out, or put in what the slot needs. */
    public static int arg(EngineMachine engine, int slot, boolean take) {
        return RodControls.arg(engine, engine.headBlock(slot)) | slot << SLOT_SHIFT | (take ? TAKE : 0);
    }

    private static boolean isSet(ItemStack stack) {
        return EngineCylinderItem.limits(stack) != null;
    }

    private static boolean isCasing(EngineMachine engine, ItemStack stack) {
        return stack.is(engine.size().casing.asItem());
    }

    private static boolean handle(EngineMachine engine, ServerPlayer player, int slot, boolean take) {
        boolean blown = (engine.blownSlots() & 1 << slot) != 0;
        if (take && (blown || engine.cylinderSlots().getStackInSlot(slot).isEmpty())) return false;
        ItemStack in = ItemStack.EMPTY;
        if (!take) {
            ItemStack held = ProbeInventory.find(player, stack -> blown ? isCasing(engine, stack) : isSet(stack));
            if (held.isEmpty()) return false;
            in = held.copyWithCount(1);
            held.consume(1, player);
        }
        if (blown) {
            engine.patch(slot);
        } else {
            ItemStack out = engine.swap(slot, in);
            if (!out.isEmpty()) player.getInventory().placeItemBackInInventory(out);
        }
        engine.getLevel().playSound(null, engine.headBlock(slot), take ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
                SoundSource.BLOCKS, 0.7F, 1.2F);
        return true;
    }

    /** Every client tick of a formed engine. */
    static void keep(EngineMachine engine) {
        SEEN.add(engine);
    }

    public static void registerClient() {
        ProbeProviders.addWorldNodes(CYLINDER, EngineControls::nodes, ProbeProviders.CAPABILITY_PRIORITY);
    }

    private static void nodes(List<ProbeNode> out, ProbeContext ctx) {
        SEEN.removeIf(engine -> engine.isRemoved() || !engine.isFormed() || engine.getLevel() != ctx.level());
        Vec3 eye = ctx.player().getEyePosition(ctx.partialTick()), way = ctx.player().getViewVector(ctx.partialTick());
        for (EngineMachine engine : SEEN) {
            int nearest = -1;
            double least = RADIUS;
            for (int slot = 0; slot < engine.cylinders(); slot++) {
                Vec3 to = engine.head(slot).subtract(eye);
                double along = to.dot(way), off = to.subtract(way.scale(along)).length();
                if (along <= 0 || to.length() > ARM || off >= least || engine.outward(slot).dot(to) > 0) continue;
                least = off;
                nearest = slot;
            }
            if (nearest < 0) continue;
            int slot = nearest;
            out.add(new ProbeNode("engine_cylinder:" + engine.getBlockPos().asLong() + ":" + slot, engine.head(slot),
                    info -> panel(info, engine, slot, ctx)).target(engine.headBlock(slot)).radius(RADIUS).reach(ARM).colour(CALM));
        }
    }

    private static void panel(ProbeInfo info, EngineMachine engine, int slot, ProbeContext ctx) {
        EngineReadout readout = engine.readout();
        EngineContent.Limits fitted = readout.limits(slot);
        boolean blown = readout.wear(slot) == -2;
        info.title(Component.translatable(KEY + "cylinder", slot + 1));
        if (blown) {
            info.text(Component.translatable(KEY + "blown"), BAD);
        } else if (fitted == null) {
            info.text(Component.translatable(KEY + "empty"), DIM);
        } else {
            info.text(Component.translatable(KEY + "fitted", fitted.material().getLocalizedName(), readout.wear(slot)), DIM);
        }
        ItemStack next = ProbeInventory.find(ctx.player(), stack -> blown ? isCasing(engine, stack) : isSet(stack));
        ProbeAction in = ProbeAction.of(CYLINDER, arg(engine, slot, false), next.isEmpty() ?
                Component.translatable(KEY + (blown ? "patch" : fitted == null ? "fit" : "swap")) :
                Component.translatable(KEY + (blown ? "patch_which" : fitted == null ? "fit_which" : "swap_which"), next.getHoverName()));
        Component stop = readout.stopped() ? null : Component.translatable(KEY + "running");
        info.action(stop != null ? in.unavailable(stop) : next.isEmpty() ? in.unavailable(Component.translatable(KEY + (blown ? "no_casing" : "no_set"))) : in);
        if (blown || fitted == null) return;
        ProbeAction out = ProbeAction.of(CYLINDER, arg(engine, slot, true), Component.translatable(KEY + "take"));
        info.action(stop != null ? out.unavailable(stop) : out);
    }
}
