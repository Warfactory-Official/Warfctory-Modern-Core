package com.norwood.wfcore.lifesupport;

import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.pressuretank.PressureTank;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import com.wf.wflib.backpack.api.BackpackItem;
import com.wf.wflib.backpack.api.BackpackSpec;
import com.wf.wflib.spacesuit.api.SuitPack;

import java.util.List;
import java.util.function.Predicate;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Oxygen + methane tanks: air for the worn space suit, thrust for its wearer. */
public final class LifeSupportPack extends BackpackItem implements SuitPack {

    public static final int OXYGEN_TANKS = 2, METHANE_TANKS = 1, CARGO = 6;
    private static final double EMPTY_KG = 25;
    private static final double BREATH_SECONDS = 7200, THRUST_SECONDS = 180;
    private static final double SPEED = 6, THRUST = 3;

    public static final ResourceLocation MODEL = WFCore.id("model/life_support_pack.glb");

    private static final Predicate<FluidStack> OXYGEN = f -> f.is(GTMaterials.Oxygen.getFluid());
    private static final Predicate<FluidStack> METHANE = f -> f.is(GTMaterials.Methane.getFluid());

    private static final Supply SUPPLY = new Supply(OXYGEN, METHANE,
            OXYGEN_TANKS * PressureTank.CAPACITY / BREATH_SECONDS, METHANE_TANKS * PressureTank.CAPACITY / THRUST_SECONDS,
            OXYGEN_TANKS * PressureTank.CAPACITY, METHANE_TANKS * PressureTank.CAPACITY, SPEED, THRUST);

    private static final BackpackSpec SPEC = new BackpackSpec(OXYGEN_TANKS + METHANE_TANKS + CARGO, EMPTY_KG, 0, 1, List.of(),
            List.of(tanks(OXYGEN_TANKS, OXYGEN, "oxygen"), tanks(METHANE_TANKS, METHANE, "methane")));

    public static ItemEntry<LifeSupportPack> ITEM;

    private LifeSupportPack(Properties properties) {
        super(properties);
    }

    public static void init() {
        ITEM = WF_MACHINES.item("life_support_pack", LifeSupportPack::new)
                .lang("Life Support Pack")
                .model(NonNullBiConsumer.noop())
                .register();
    }

    private static BackpackSpec.Pouch tanks(int count, Predicate<FluidStack> fluid, String name) {
        return new BackpackSpec.Pouch(count, stack -> {
            FluidStack held = PressureTank.contents(stack).copy();
            return stack.is(PressureTank.ITEM.get()) && (held.isEmpty() || fluid.test(held));
        }, false, Component.translatable("wfcore.life_support_pack." + name));
    }

    @Override
    public BackpackSpec spec() {
        return SPEC;
    }

    @Override
    public ResourceLocation model() {
        return MODEL;
    }

    @Override
    public Supply supply() {
        return SUPPLY;
    }
}
